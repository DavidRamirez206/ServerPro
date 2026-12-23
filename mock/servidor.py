#!/usr/bin/env python3
"""Dos páginas de prueba en inglés que imitan el flujo real, para probar la app sin usar los sitios.

  http://localhost:8001  captcha de Cloudflare (clave de prueba oficial)
  http://localhost:8002  captcha de Google (clave de prueba oficial)

Incluyen un anuncio, una ventana emergente y un enlace externo para comprobar los bloqueos.
"""
from html import escape
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
from urllib.parse import parse_qs

CAPTCHAS = {
    8001: (
        "cf-turnstile-response",
        '<script src="https://challenges.cloudflare.com/turnstile/v0/api.js" async defer></script>'
        '<div class="cf-turnstile" data-sitekey="3x00000000000000000000FF"></div>',
    ),
    8002: (
        "g-recaptcha-response",
        '<script src="https://www.google.com/recaptcha/api.js" async defer></script>'
        '<div class="g-recaptcha" data-sitekey="6LeIxAcTAAAAAJcZVRqyHh71UMIEGNQ_MXjiZKhI"></div>',
    ),
}

FORMULARIO = """<!doctype html><html lang="en"><meta name="viewport" content="width=device-width">
<title>Free tunnel</title><body><h1>Free SSH tunnel</h1>
<img src="https://ad.doubleclick.net/prueba.png" onload="log('anuncio=CARGADO')" onerror="log('anuncio=bloqueado')">
<p><a href="https://example.org/">External ad link</a></p><p style="height:600px">Long text before the form.</p>
<form method="post">
<p><label>Username: <input name="username"></label></p>
<p><label>Password: <input name="password"></label></p>
%s
<p><button style="background:#06c;color:#fff;padding:12px">Create Username SSH Tunnel</button></p></form>
<script>
function log(t) { fetch('/log', {method: 'POST', body: t}); }
log('idiomas=' + navigator.languages);
document.addEventListener('click', function () {
  log('emergente=' + (window.open('https://example.org/') ? 'ABIERTA' : 'bloqueada'));
}, {once: true});
</script></body></html>"""


class Pagina(BaseHTTPRequestHandler):
    def responder(self, cuerpo, estado=200):
        datos = cuerpo.encode()
        self.send_response(estado)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(datos)))
        self.end_headers()
        self.wfile.write(datos)

    def do_GET(self):
        if not self.path.startswith("/ssh/"):
            return self.responder("Not found", 404)
        self.responder(FORMULARIO % CAPTCHAS[self.server.server_port][1])

    def do_POST(self):
        cuerpo = self.rfile.read(int(self.headers.get("Content-Length", 0))).decode()
        if self.path == "/log":
            print(f"[{self.server.server_port}] {cuerpo}", flush=True)
            return self.responder("")
        campos = {k: escape(v[0]) for k, v in parse_qs(cuerpo).items()}
        if not campos.get(CAPTCHAS[self.server.server_port][0]):
            return self.responder("<h1>Captcha required</h1><a href=''>Back</a>", 400)
        self.responder(
            '<!doctype html><meta name="viewport" content="width=device-width"><h1>Success!</h1>'
            f"<p>Host: mx{self.server.server_port}.ejemplo.com</p><p>Ports: 22, 80, 443</p>"
            f"<p>Username: demo-{campos.get('username', '')}</p><p>Password: {campos.get('password', '')}</p>"
        )


if __name__ == "__main__":
    servidores = [ThreadingHTTPServer(("127.0.0.1", p), Pagina) for p in CAPTCHAS]
    for s in servidores[1:]:
        Thread(target=s.serve_forever, daemon=True).start()
    print("Páginas de prueba en http://localhost:8001 y http://localhost:8002", flush=True)
    servidores[0].serve_forever()
