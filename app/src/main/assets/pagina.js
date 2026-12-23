// Se ejecuta dentro de la página del servicio. Escrito en ES5 para los WebView antiguos.
// Rellena el formulario, rechaza las cookies opcionales y traduce los textos. El captcha no se toca.
(function (cfg) {
    var app = window.__serverPro;
    if (!app) {
        app = window.__serverPro = { originales: [], ocultos: [], desplazado: false, cambio: true, parar: function () {} };
        var CAPTCHA = '.h-captcha, .g-recaptcha, .cf-turnstile, script, style, textarea';

        var traducir = function (texto) {
            var limpio = texto.replace(/\s+/g, ' ').trim();
            if (!limpio) return null;
            if (limpio.length < 160 && /\buser(name)?\b.{0,60}\b(already|exists?|taken)\b/i.test(limpio)) return 'Ese usuario ya existe. Ya pusimos otro.';
            var nuevo = cfg.textos.hasOwnProperty(limpio) ? cfg.textos[limpio] : limpio
                .replace(/^(\d+) Days$/, '$1 días')
                .replace(/^(\d+) Devices$/, '$1 dispositivos');
            if (nuevo === limpio) return null;
            return texto.match(/^\s*/)[0] + nuevo + texto.match(/\s*$/)[0];
        };

        app.traducirTodo = function (raiz) {
            if (raiz.nodeType === 3) raiz = raiz.parentElement;
            if (!raiz || raiz.nodeType !== 1 || raiz.closest(CAPTCHA)) return;
            var nodos = document.createTreeWalker(raiz, NodeFilter.SHOW_TEXT, null, false), nodo;
            while ((nodo = nodos.nextNode())) {
                var nuevo = nodo.parentElement && nodo.parentElement.closest(CAPTCHA) ? null : traducir(nodo.nodeValue);
                if (nuevo !== null) {
                    app.originales.push([nodo, nodo.nodeValue, nuevo]);
                    nodo.nodeValue = nuevo;
                }
            }
            Array.prototype.forEach.call(raiz.querySelectorAll('input[placeholder]'), function (campo) {
                var nuevo = traducir(campo.placeholder);
                if (nuevo !== null) campo.placeholder = nuevo;
            });
        };

        app.mostrarOcultos = function (mostrar) {
            app.ocultos.forEach(function (e) {
                if (mostrar) e.style.removeProperty('display');
                else e.style.setProperty('display', 'none', 'important');
            });
        };

        // La regex del .env espera el texto original, así que se restaura mientras se lee.
        // Devuelve '' si nada ha cambiado desde la última lectura, para no trabajar de más.
        app.leer = function (formulario) {
            if (!app.cambio) return '';
            var y = window.scrollY;
            app.mostrarOcultos(true);
            app.originales.forEach(function (o) { if (o[0].nodeValue === o[2]) o[0].nodeValue = o[1]; });
            // Los valores en casillas de solo lectura no salen en innerText: se escriben un instante en su sitio.
            // Las del formulario se excluyen: tienen los datos pedidos, no los de una cuenta ya creada.
            var copias = [];
            Array.prototype.forEach.call(document.querySelectorAll('input[readonly], textarea[readonly]'), function (c) {
                if (c.type === 'hidden' || !c.getClientRects().length || c.matches(formulario)) return;
                var copia = document.createElement('div');
                copia.textContent = c.value;
                c.parentNode.insertBefore(copia, c);
                copias.push(copia);
            });
            var texto = document.body ? document.body.innerText : '';
            copias.forEach(function (copia) { copia.parentNode.removeChild(copia); });
            app.originales.forEach(function (o) { if (o[0].nodeValue === o[1]) o[0].nodeValue = o[2]; });
            app.mostrarOcultos(false);
            if (window.scrollY !== y) window.scrollTo(0, y);
            app.observador && app.observador.takeRecords(); // lo que acabamos de mover no cuenta como cambio
            app.cambio = false;
            return texto;
        };
    }

    // Solo rellena campos vacíos, para no borrar lo que la persona haya escrito, o los que el sitio
    // devuelve con los datos que acaba de rechazar.
    function poner(selector, valor, rechazado) {
        var campo = document.querySelector(selector);
        if (campo && (!campo.value || (rechazado && campo.value.indexOf(rechazado) === 0))) {
            campo.value = valor;
            campo.dispatchEvent(new Event('input', { bubbles: true }));
            campo.dispatchEvent(new Event('change', { bubbles: true }));
        }
        return campo;
    }

    // Los anuncios que van cargando empujan la página: se vuelve a centrar lo que hay que tocar
    // hasta que la persona toque la pantalla, y como mucho durante 20 segundos.
    function mantenerCentrado(elemento) {
        // Con desplazamiento animado, cada recentrado reiniciaría la animación y nunca llegaría.
        document.documentElement.style.setProperty('scroll-behavior', 'auto', 'important');
        document.body.style.setProperty('scroll-behavior', 'auto', 'important');
        var centrar = function () {
            var r = elemento.getBoundingClientRect();
            if (Math.abs((r.top + r.bottom) / 2 - window.innerHeight / 2) > 20) elemento.scrollIntoView({ block: 'center' });
        };
        var reloj = setInterval(centrar, 300);
        app.parar = function () { clearInterval(reloj); }; // la app lo llama al primer toque, también dentro del captcha
        setTimeout(app.parar, 10000);
        centrar();
    }

    // Toca la X de la barra flotante de Google cuando ya lleva un momento a la vista.
    // Solo la X: tocar cualquier otra parte contaría como un clic falso en el anuncio.
    function cerrarBarraFlotante() {
        var vista = 0, intentos = 0;
        setInterval(function () {
            var x = document.querySelectorAll('#google-anno-sa #gda [role="button"]');
            if (x.length !== 1 || !x[0].getClientRects().length) { vista = 0; intentos = 0; return; }
            if (++vista < 3 || intentos >= 3) return;
            intentos++;
            x[0].dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, view: window }));
        }, 700);
    }

    // Deja a la vista lo necesario para crear la cuenta: avisos, captcha y botón. Se ocultan los menús,
    // explicaciones y campos ya rellenados del sitio; los anuncios y las ventanas del sitio no se tocan.
    function simplificar(campo) {
        var captcha = document.querySelector('.h-captcha, .g-recaptcha, .cf-turnstile');
        if (!campo || !captcha || app.ocultos.length) return;
        var AJENO = 'ins, iframe, .ad-slot, .fc-message-root';
        var formulario = campo;
        while (formulario !== document.body && !formulario.contains(captcha)) formulario = formulario.parentElement;
        if (formulario === document.body) return;
        var zona = formulario.parentElement === document.body ? formulario : formulario.parentElement;

        var ocultarAlrededor = function (padre) {
            // Los textos sueltos no se pueden ocultar solos: se envuelven en un elemento.
            Array.prototype.slice.call(padre.childNodes).forEach(function (n) {
                if (n.nodeType !== 3 || !n.nodeValue.trim()) return;
                var span = document.createElement('span');
                padre.insertBefore(span, n);
                span.appendChild(n);
            });
            Array.prototype.forEach.call(padre.children, function (e) {
                if (e === zona || /^(SCRIPT|STYLE|LINK)$/.test(e.tagName) || e.matches(AJENO)) return;
                if (e.contains(zona) || e.querySelector(AJENO)) return ocultarAlrededor(e);
                if (getComputedStyle(e).position !== 'fixed') app.ocultos.push(e);
            });
        };
        ocultarAlrededor(document.body);

        var campos = [campo, document.querySelector(cfg.selContrasena)];
        campos.forEach(function (c, i) {
            var otro = campos[1 - i];
            if (!c || !c.value || !formulario.contains(c)) return;
            while (c.parentElement !== formulario && !c.parentElement.contains(captcha) && !(otro && c.parentElement.contains(otro))) c = c.parentElement;
            app.ocultos.push(c);
        });
        app.mostrarOcultos(false);

        // El bloque con el captcha y el botón ocupa toda la pantalla, con su contenido en el centro.
        var estilo = function (e, reglas) {
            for (var regla in reglas) e.style.setProperty(regla, reglas[regla], 'important');
        };
        for (var e = zona.parentElement; e && e !== document.documentElement; e = e.parentElement) {
            estilo(e, { display: 'block', width: 'auto', 'max-width': '100%', 'min-height': '0', margin: '0', padding: '0', float: 'none' });
        }
        estilo(zona, {
            display: 'flex', 'flex-direction': 'column', 'justify-content': 'center', 'box-sizing': 'border-box',
            width: 'auto', 'max-width': '100%', 'min-height': '100vh', margin: '0', float: 'none', 'text-align': 'center',
            'scroll-snap-align': 'center'
        });
        // Si la persona desplaza un poco la página, vuelve sola al centro.
        estilo(document.documentElement, { 'scroll-snap-type': 'y proximity', 'scroll-padding': '0' });
        app.zona = zona;
    }

    function preparar() {
        var rechazar = cfg.rechazarCookies && document.querySelector(cfg.rechazarCookies);
        if (rechazar && rechazar.getClientRects().length) rechazar.click();

        var campo = poner(cfg.selUsuario, cfg.usuario, cfg.usuarioRechazado);
        poner(cfg.selContrasena, cfg.contrasena, cfg.contrasenaRechazada);
        simplificar(campo);
        app.cambio = true;
        if (campo && cfg.desplazar && !app.desplazado) {
            app.desplazado = true;
            mantenerCentrado(app.zona || document.querySelector('.h-captcha, .g-recaptcha, .cf-turnstile') || campo);
        }
        if (!app.observador) {
            cerrarBarraFlotante();
            app.traducirTodo(document.body);
            app.observador = new MutationObserver(function (cambios) {
                app.cambio = true;
                cambios.forEach(function (c) { Array.prototype.forEach.call(c.addedNodes, app.traducirTodo); });
            });
            app.observador.observe(document.body, { childList: true, subtree: true });
        }
        return !!campo;
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', preparar);
        return false;
    }
    return preparar();
})
