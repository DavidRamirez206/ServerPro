package hev.htproxy

/** Puente con hev-socks5-tunnel. El código nativo busca este nombre exacto. */
class TProxyService {
    external fun TProxyStartService(configuracion: String, fd: Int): Boolean
    external fun TProxyStopService(): Boolean
    external fun TProxyIsRunning(): Boolean
    external fun TProxyGetStats(): LongArray

    companion object {
        init { System.loadLibrary("hev-socks5-tunnel") }
    }
}
