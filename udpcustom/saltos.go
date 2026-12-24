package main

import (
	"math/rand"
	"net"
	"sync"
	"sync/atomic"
	"time"

	"github.com/apernet/hysteria/core/pktconns/obfs"
	"github.com/apernet/hysteria/core/pktconns/udp"
)

const (
	guardadas   = 16                    // puertas viejas que se siguen leyendo
	pausaMinima = 40 * time.Millisecond // entre dos cambios seguidos

	// --- NUEVO: Estrategia de ataque ---
	// Rotamos mucho más rápido para confundir al firewall del operador.
	// Si el operador deja pasar X paquetes, nosotros cambiamos en Y (donde Y < X).
	tiempoMaximoRotacion = 3 * time.Second
	paquetesMaximosRotacion = 5
)

// saltador es el lado UDP de la conexión. Puede cambiar de puerto, el propio y el del servidor, sin que la sesión se entere:
// el servidor escucha en todo el rango y le responde a la última dirección desde la que recibió algo.
type saltador struct {
	ip     net.IP
	desde  int
	hasta  int
	buenos []int // los que se prueban primero
	ofusca obfs.Obfuscator

	mutex   sync.RWMutex
	actual  *puerta
	viejas  []*puerta
	cerrado bool

	// Hay redes que dejan pasar un poco por cada puerto y luego lo cortan. En esas se cambia antes de llegar a estos límites.
	tiempo   atomic.Int64 // nanosegundos; 0 si no hace falta rotar
	paquetes atomic.Int64

	recibidos chan paquete
	fin       chan struct{}
	memoria   sync.Pool
}

// puerta es un puerto propio hablando con uno del servidor.
type puerta struct {
	net.PacketConn
	destino   *net.UDPAddr
	nacio     time.Time
	usada     atomic.Int64 // primer envío
	ultima    atomic.Int64 // última respuesta
	enviados  atomic.Int64
	recibidos atomic.Int64
	espera    atomic.Int64 // cuándo se envió lo primero que sigue sin respuesta; 0 si no se espera nada
}

type paquete struct {
	datos []byte
	n     int
}

func nuevoSaltador(ip net.IP, desde, hasta int, buenos []int) (*saltador, error) {
	s := &saltador{
		ip: ip, desde: desde, hasta: hasta, ofusca: obfs.NewXPlusObfuscator([]byte(ofuscacion)),
		recibidos: make(chan paquete, 4096), fin: make(chan struct{}),
		memoria: sync.Pool{New: func() any { return make([]byte, 4096) }},
	}
	for _, p := range buenos {
		if p >= desde && p <= hasta {
			s.buenos = append(s.buenos, p)
		}
	}
	return s, s.saltar(nil)
}

func (s *saltador) siguiente() int {
	if len(s.buenos) > 0 {
		p := s.buenos[0]
		s.buenos = s.buenos[1:]
		return p
	}
	desde := s.desde
	if s.hasta >= 2048 && desde < 1024 {
		desde = 1024 // por debajo suele haber otros servicios
	}
	return desde + rand.Intn(s.hasta-desde+1)
}

// saltar deja la puerta de y abre otra. Si ya se había dejado, no hace nada.
func (s *saltador) saltar(de *puerta) error {
	s.mutex.Lock()
	defer s.mutex.Unlock()
	if s.cerrado {
		return net.ErrClosed
	}
	if s.actual != de {
		return nil
	}
	crudo, err := net.ListenUDP("udp", nil)
	if err != nil {
		return err
	}
	_ = crudo.SetReadBuffer(2 << 20)
	_ = crudo.SetWriteBuffer(2 << 20)
	if de != nil {
		s.viejas = append(s.viejas, de)
		if len(s.viejas) > guardadas {
			_ = s.viejas[0].Close()
			s.viejas = s.viejas[1:]
		}
	}
	s.actual = &puerta{PacketConn: udp.NewObfsUDPConn(crudo, s.ofusca), destino: &net.UDPAddr{IP: s.ip, Port: s.siguiente()}, nacio: time.Now()}
	go s.recibir(s.actual)
	return nil
}

func (s *saltador) recibir(p *puerta) {
	for {
		b := s.memoria.Get().([]byte)
		n, _, err := p.ReadFrom(b)
		if err != nil {
			return
		}
		p.espera.Store(0)
		p.ultima.Store(time.Now().UnixNano())
		p.recibidos.Add(1)
		select {
		case s.recibidos <- paquete{b, n}:
		default:
			s.memoria.Put(b)
		}
	}
}

// silencio es cuánto lleva esperando una respuesta. En reposo es cero: sin envíos no se espera nada.
func (p *puerta) silencio() time.Duration {
	if e := p.espera.Load(); e != 0 {
		return time.Duration(time.Now().UnixNano() - e)
	}
	return 0
}

// aguante es cuánto tiempo y cuántos paquetes dejó pasar.
func (p *puerta) aguante() (time.Duration, int64) {
	if p.recibidos.Load() == 0 {
		return 0, 0
	}
	return time.Duration(p.ultima.Load() - p.usada.Load()), p.enviados.Load() + p.recibidos.Load()
}

func (s *saltador) puerta() *puerta {
	s.mutex.RLock()
	defer s.mutex.RUnlock()
	return s.actual
}

// toca dice si conviene cambiar de puerta antes de que la red la corte.
func (s *saltador) toca(p *puerta) bool {
	tiempo := s.tiempo.Load()
	usada := p.usada.Load()

	// Si no hay instrucción de rotación activa (red buena), no tocamos.
	if tiempo == 0 || usada == 0 {
		return false
	}

	edad := time.Now().UnixNano() - usada

	// Evita cambios demasiado rápidos que confundan al sistema operativo local.
	if edad < int64(pausaMinima) {
		return false
	}

	// LÍMITE DE SEGURIDAD: Si pasaron más de 3 segundos, rotamos sí o sí.
	// Esto asegura que nunca estemos quietos en un puerto que el operador pueda haber marcado.
	if edad > int64(tiempoMaximoRotacion) {
		return true
	}

	// Si llegamos al límite de paquetes configurado por 'vigilar', rotamos.
	if p.enviados.Load()+p.recibidos.Load() >= s.paquetes.Load() {
		return true
	}

	return false
}

func (s *saltador) rotar(tiempo time.Duration, paquetes int64) {
	s.tiempo.Store(int64(tiempo))
	s.paquetes.Store(paquetes)
}

func (s *saltador) ReadFrom(b []byte) (int, net.Addr, error) {
	select {
	case p := <-s.recibidos:
		n := copy(b, p.datos[:p.n])
		s.memoria.Put(p.datos)
		return n, s.direccion(), nil
	case <-s.fin:
		return 0, nil, net.ErrClosed
	}
}

func (s *saltador) WriteTo(b []byte, _ net.Addr) (int, error) {
	p := s.puerta()
	if s.toca(p) {
		_ = s.saltar(p)
		p = s.puerta()
	}
	select {
	case <-s.fin:
		return 0, net.ErrClosed
	default:
	}
	ahora := time.Now().UnixNano()
	p.usada.CompareAndSwap(0, ahora)
	p.espera.CompareAndSwap(0, ahora)
	p.enviados.Add(1)
	// Un error, como quedarse un momento sin red, cuenta como paquete perdido: QUIC lo repite y la sesión sigue.
	_, _ = p.WriteTo(b, p.destino)
	return len(b), nil
}

// direccion es fija aunque cambie el puerto, para que QUIC vea siempre al mismo servidor.
func (s *saltador) direccion() net.Addr { return &net.UDPAddr{IP: s.ip, Port: s.desde} }

func (s *saltador) Close() error {
	s.mutex.Lock()
	defer s.mutex.Unlock()
	if s.cerrado {
		return nil
	}
	s.cerrado = true
	close(s.fin)
	for _, p := range s.viejas {
		_ = p.Close()
	}
	return s.actual.Close()
}

func (s *saltador) LocalAddr() net.Addr { return s.puerta().LocalAddr() }

func (s *saltador) SetDeadline(time.Time) error      { return nil }
func (s *saltador) SetReadDeadline(time.Time) error  { return nil }
func (s *saltador) SetWriteDeadline(time.Time) error { return nil }
