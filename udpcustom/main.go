// Cliente de UDP Custom, que por dentro es Hysteria 1 con dos cambios: el saludo separa el usuario de la contraseña, y
// la ofuscación y el ALPN son fijos. Lee la configuración por la entrada estándar y ofrece un proxy SOCKS5 local.
//
// Responde con una línea por la salida estándar:
//
//	LISTO            conectado
//	FALLO <motivo>   no se pudo conectar o se cayó; el proceso termina
//
// También termina cuando se cierra la entrada, así que no queda huérfano si Android cierra la app.
package main

import (
	"bufio"
	"crypto/tls"
	"encoding/json"
	"fmt"
	"io"
	"net"
	"os"
	"strings"
	"time"

	"github.com/apernet/hysteria/core/acl"
	"github.com/apernet/hysteria/core/pktconns"
	"github.com/apernet/hysteria/core/transport"
	"github.com/quic-go/quic-go"

	"serverpro/udpcustom/cs"
	"serverpro/udpcustom/socks5"
)

const (
	ofuscacion = "2023@ePro.Dev.Team" // igual en todos los servidores de UDP Custom: no es un secreto
	alpn       = "h3"
	megabit    = 1_000_000 / 8
)

type configuracion struct {
	Servidor        string `json:"servidor"` // ip:puerto
	Usuario         string `json:"usuario"`
	Contrasena      string `json:"contrasena"`
	Proxy           string `json:"proxy"` // 127.0.0.1:puerto
	ProxyUsuario    string `json:"proxyUsuario"`
	ProxyContrasena string `json:"proxyContrasena"`
	SubidaMbps      uint64 `json:"subidaMbps"`
	BajadaMbps      uint64 `json:"bajadaMbps"`
}

func fallar(motivo string, err error) {
	fmt.Println("FALLO", motivo)
	fmt.Fprintln(os.Stderr, err)
	os.Exit(1)
}

func main() {
	entrada := bufio.NewReader(os.Stdin)
	linea, err := entrada.ReadBytes('\n')
	if err != nil {
		fallar("configuracion", err)
	}
	var c configuracion
	if err := json.Unmarshal(linea, &c); err != nil {
		fallar("configuracion", err)
	}
	go func() {
		_, _ = io.Copy(io.Discard, entrada)
		os.Exit(0)
	}()

	cliente, err := cs.NewClient(
		c.Servidor, []byte(c.Usuario), []byte(c.Contrasena),
		// El certificado lo inventa el propio servidor al arrancar, así que no hay con qué comprobarlo.
		&tls.Config{NextProtos: []string{alpn}, InsecureSkipVerify: true, MinVersion: tls.VersionTLS13},
		&quic.Config{
			InitialStreamReceiveWindow:     4 << 20,
			MaxStreamReceiveWindow:         4 << 20,
			InitialConnectionReceiveWindow: 10 << 20,
			MaxConnectionReceiveWindow:     10 << 20,
			HandshakeIdleTimeout:           8 * time.Second,
			MaxIdleTimeout:                 20 * time.Second,
			KeepAlivePeriod:                8 * time.Second,
			EnableDatagrams:                true,
		},
		pktconns.NewClientUDPConnFunc(ofuscacion, 0),
		c.SubidaMbps*megabit, c.BajadaMbps*megabit, false, false,
		// La reconexión la maneja la app, que sabe cuándo cambia la red.
		func(err error) { fallar("caida", err) },
	)
	if err != nil {
		if strings.Contains(err.Error(), "auth error") {
			fallar("credenciales", err)
		}
		fallar("conexion", err)
	}
	proxy, err := socks5.NewServer(cliente, transport.DefaultClientTransport, c.Proxy,
		func(usuario, contrasena string) bool {
			return usuario == c.ProxyUsuario && contrasena == c.ProxyContrasena
		},
		5*time.Minute, nil, false,
		// No se registra a qué sitios se conecta la persona.
		func(net.Addr, string, acl.Action, string) {}, func(net.Addr, string, error) {},
		func(net.Addr) {}, func(net.Addr, error) {})
	if err != nil {
		fallar("proxy", err)
	}
	go func() {
		for {
			time.Sleep(2 * time.Second)
			if !cliente.Alive() {
				fallar("caida", io.ErrClosedPipe)
			}
		}
	}()
	fmt.Println("LISTO")
	fallar("proxy", proxy.ListenAndServe())
}
