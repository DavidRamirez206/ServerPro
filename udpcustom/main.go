// Cliente de UDP Custom, que por dentro es Hysteria 1 con dos cambios: el saludo separa el usuario de la contraseña, y
// la ofuscación y el ALPN son fijos. Lee la configuración por la entrada estándar y ofrece un proxy SOCKS5 local.
//
// Responde con una línea por la salida estándar:
//
//	LISTO            conectado
//	PUERTO <n>       se usa este puerto del servidor; se repite cada vez que cambia
//	CORTE <n> <ms> <paquetes>  el puerto dejó de responder después de aguantar esto
//	ROTAR <ms> <paquetes>      la red corta los puertos; desde aquí se cambia antes de llegar a estos límites, sin avisar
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
	"sync/atomic"
	"time"

	"github.com/apernet/hysteria/core/acl"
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
	Servidor        string `json:"servidor"` // ip
	Desde           int    `json:"desde"`    // el servidor atiende en todos los puertos de este rango
	Hasta           int    `json:"hasta"`
	Buenos          []int  `json:"buenos"` // los que se prueban primero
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

	ip := net.ParseIP(c.Servidor)
	if ip == nil || c.Desde < 1 || c.Hasta > 65535 || c.Desde > c.Hasta {
		fallar("configuracion", fmt.Errorf("servidor o puertos no válidos"))
	}
	red, err := nuevoSaltador(ip, c.Desde, c.Hasta, c.Buenos)
	if err != nil {
		fallar("conexion", err)
	}
	fmt.Println("PUERTO", red.puerta().destino.Port)
	var listo atomic.Pointer[cs.Client]
	go vigilar(red, &listo)

	cliente, err := cs.NewClient(
		red.direccion().String(), []byte(c.Usuario), []byte(c.Contrasena),
		// El certificado lo inventa el propio servidor al arrancar, así que no hay con qué comprobarlo.
		&tls.Config{NextProtos: []string{alpn}, InsecureSkipVerify: true, MinVersion: tls.VersionTLS13},
		&quic.Config{
			InitialStreamReceiveWindow:     4 << 20,
			MaxStreamReceiveWindow:         4 << 20,
			InitialConnectionReceiveWindow: 10 << 20,
			MaxConnectionReceiveWindow:     10 << 20,
			HandshakeIdleTimeout:           12 * time.Second,
			MaxIdleTimeout:                 20 * time.Second,
			KeepAlivePeriod:                8 * time.Second,
			EnableDatagrams:                true,
		},
		func(string) (net.PacketConn, net.Addr, error) { return red, red.direccion(), nil },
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
	listo.Store(cliente)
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

// vigilar cambia de puerto cuando el servidor deja de responder. En reposo no envía nada, para no gastar batería.
//
// Si los puertos responden un momento y se cortan, no basta con cambiar después: aprende cuánto aguantan y hace que se roten
// antes. Si aun rotando se siguen cortando, se rinde, para que la app pruebe otro protocolo.
// vigilar cambia de puerto cuando el servidor deja de responder...
func vigilar(red *saltador, listo *atomic.Pointer[cs.Client]) {
	var (
		tiempo     time.Duration
		paquetes   int64
		cortes     int
		rota       bool
		ventana    time.Time
		recientes  int
		preguntada *puerta
	)
	for {
		// --- MODIFICACIÓN: Tiempos más rápidos para detectar cortes iniciales ---
		// Redujimos la pausa inicial para reaccionar más rápido a los primeros fallos.
		pausa, dudar, rendirse := 200*time.Millisecond, 800*time.Millisecond, 2000*time.Millisecond

		if cortes > 0 {
			// Cuando ya sabemos que corta, seamos aún más agresivos.
			pausa, dudar, rendirse = 50*time.Millisecond, 200*time.Millisecond, 500*time.Millisecond
		}

		time.Sleep(pausa)
		p, cliente := red.puerta(), listo.Load()
		silencio := p.silencio()

		if silencio < dudar {
			preguntada = nil
			if tiempo == 0 && time.Since(p.nacio) > estable {
				cortes = 0
			}
			continue
		}

		if silencio < rendirse {
			if preguntada != p && cliente != nil {
				cliente.Preguntar()
				preguntada = p
			}
			continue
		}

		duro, pasaron := p.aguante()
		if err := red.saltar(p); err != nil {
			continue
		}

		if tiempo == 0 {
			fmt.Println("CORTE", p.destino.Port, duro.Milliseconds(), pasaron)
			fmt.Println("PUERTO", red.puerta().destino.Port)
		}

        if cliente != nil {
            cliente.Preguntar()
            if pasaron > 0 && duro < estable {
                cortes++
                if tiempo == 0 || duro*7/10 < tiempo {
                    tiempo = maximo(duro*7/10, 150*time.Millisecond)
                }
                if paquetes == 0 || pasaron*6/10 < paquetes {
                    paquetes = maximo(pasaron*6/10, 8)
                }
            }
            switch {
            case cortes < 2:
                tiempo, paquetes = 0, 0
            case !rota:
                rota, ventana = true, time.Now()
                fmt.Println("ROTAR", tiempo.Milliseconds(), paquetes)
                red.rotar(tiempo, paquetes)
            default:
                if time.Since(ventana) > 12*time.Second {
                    ventana, recientes = time.Now(), 0
                }
                if recientes++; recientes > 10 {
                    fallar("cortes", fmt.Errorf("la red corta todos los puertos, aun rotando"))
                }
                red.rotar(tiempo, paquetes)
            }
        }
	}
}

const estable = 15 * time.Second // un puerto que aguanta esto no necesita rotarse

func maximo[T int64 | time.Duration](a, b T) T {
	if a > b {
		return a
	}
	return b
}
