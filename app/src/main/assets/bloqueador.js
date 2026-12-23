
(function () {
    'use strict';

    // Evitar inicializaciones duplicadas.
    if (window.__bloqueadorRobustoActivo) return;
    window.__bloqueadorRobustoActivo = true;

    const CONFIG = {
        debug: false,
        maxNodosPorLote: 150,
        selectores: [
            // Contenedores publicitarios conocidos
            '.ad-banner',
            '.ads-container',
            '.advertisement',
            '.advertisements',
            '.advertising',
            '.ad-container',
            '.ad-wrapper',
            '.ad-slot',
            '.ad-placement',
            '.sponsored-content',
            '.sponsored-post',
            '.promoted-content',

            // Google Ads
            'ins.adsbygoogle',
            '[id^="google_ads_iframe"]',
            '[id^="div-gpt-ad"]',
            'iframe[id^="google_ads"]',

            // Redes y formatos publicitarios
            '.taboola-container',
            '.OUTBRAIN',
            '.outbrain-container',
            '.trc_related_container',
            '.mgid-container',

            // Elementos publicitarios flotantes
            '.floating-ad',
            '.sticky-ad',
            '.interstitial-ad',
            '.popup-ad',
            '.video-ad-container',

            // Atributos específicos de publicidad
            '[data-ad-slot]',
            '[data-ad-client]',
            '[data-ad-unit]',
            '[data-ad-format]',
            '[data-google-query-id]'
        ],

        patronesUrl: [
            'doubleclick.net',
            'googlesyndication.com',
            'googleadservices.com',
            'adnxs.com',
            'exoclick.com',
            'juicyads.com',
            'trafficjunky.com',
            'popads.net',
            'popcash.net',
            'propellerads.com',
            'adsterra.com',
            'hilltopads.net',
            'clickadu.com',
            'monetag.com',
            'taboola.com',
            'outbrain.com',
            'mgid.com'
        ],

        palabrasPublicidad: [
            'advertisement',
            'sponsored',
            'publicidad',
            'publicitario'
        ]
    };

    const ESTILO_ID = '__bloqueador_estilos__';
    const PROTEGIDOS = [
        '.g-recaptcha',
        '.h-captcha',
        '.cf-turnstile',
        'iframe[src*="recaptcha"]',
        'iframe[src*="hcaptcha"]',
        'iframe[src*="challenges.cloudflare.com"]',
        'input',
        'textarea',
        'select',
        'form'
    ].join(',');

    let observador = null;
    let cola = [];
    let programado = false;

    const estadisticas = {
        elementosOcultos: 0,
        iframesBloqueados: 0,
        videosBloqueados: 0
    };

    function log(...args) {
        if (CONFIG.debug) {
            console.log('[AdBlock]', ...args);
        }
    }

    function contienePatron(valor, patrones) {
        const texto = String(valor || '').toLowerCase();

        return patrones.some(p => texto.includes(p));
    }

    function esUrlPublicitaria(url) {
        if (!url) return false;

        try {
            const u = new URL(url, location.href);

            // No inspeccionar recursos locales o esquemas especiales.
            if (!['http:', 'https:'].includes(u.protocol)) return false;

            const host = u.hostname.toLowerCase();

            return contienePatron(host, CONFIG.patronesUrl);
        } catch (_) {
            return false;
        }
    }

    function estaProtegido(elemento) {
        if (!(elemento instanceof Element)) return true;

        if (
            elemento.matches(PROTEGIDOS) ||
            elemento.closest(PROTEGIDOS)
        ) {
            return true;
        }

        return Boolean(elemento.querySelector(PROTEGIDOS));
    }

    function ocultar(elemento, motivo) {
        if (!(elemento instanceof HTMLElement)) return false;
        if (estaProtegido(elemento)) return false;

        if (elemento.dataset.adblockOculto === '1') {
            return false;
        }

        elemento.dataset.adblockOculto = '1';
        elemento.style.setProperty('display', 'none', 'important');

        estadisticas.elementosOcultos++;
        log('Elemento ocultado:', motivo, elemento);

        return true;
    }

    function aplicarEstilos() {
        if (document.getElementById(ESTILO_ID)) return;

        const style = document.createElement('style');
        style.id = ESTILO_ID;

        style.textContent = `
            ${CONFIG.selectores.join(',')} {
                display: none !important;
                visibility: hidden !important;
                pointer-events: none !important;
            }

            iframe[data-adblock-oculto="1"],
            video[data-adblock-oculto="1"] {
                display: none !important;
            }
        `;

        (document.head || document.documentElement)?.appendChild(style);
    }

    // 1. Elementos que coinciden con selectores conocidos.
    function limpiarSelectores(raiz) {
        if (!(raiz instanceof Element || raiz instanceof Document)) return;

        for (const selector of CONFIG.selectores) {
            try {
                if (raiz instanceof Element && raiz.matches(selector)) {
                    ocultar(raiz, 'selector: ' + selector);
                }

                const elementos = raiz.querySelectorAll(selector);

                elementos.forEach(elemento => {
                    ocultar(elemento, 'selector: ' + selector);
                });
            } catch (error) {
                log('Selector inválido:', selector, error);
            }
        }
    }

    // 2. Iframes publicitarios.
    function limpiarIframes(raiz) {
        const elementos = [];

        if (raiz instanceof Element && raiz.matches('iframe')) {
            elementos.push(raiz);
        }

        if (raiz.querySelectorAll) {
            elementos.push(...raiz.querySelectorAll('iframe'));
        }

        elementos.forEach(iframe => {
            if (estaProtegido(iframe)) return;

            const src = iframe.getAttribute('src') || '';

            if (esUrlPublicitaria(src)) {
                if (ocultar(iframe, 'iframe publicitario')) {
                    estadisticas.iframesBloqueados++;
                }
            }
        });
    }

    // 3. Vídeos cuyo recurso proviene de una red publicitaria conocida.
    // No altera el reproductor ni simula que el anuncio terminó.
    function limpiarVideos(raiz) {
        const elementos = [];

        if (raiz instanceof Element && raiz.matches('video')) {
            elementos.push(raiz);
        }

        if (raiz.querySelectorAll) {
            elementos.push(...raiz.querySelectorAll('video'));
        }

        elementos.forEach(video => {
            const fuentes = [
                video.currentSrc,
                video.getAttribute('src')
            ];

            video.querySelectorAll('source').forEach(source => {
                fuentes.push(source.getAttribute('src'));
            });

            if (fuentes.some(esUrlPublicitaria)) {
                video.dataset.adblockOculto = '1';
                ocultar(video, 'vídeo publicitario identificado');
                estadisticas.videosBloqueados++;
            }
        });
    }

    // 4. Elementos con atributos publicitarios explícitos.
    function limpiarAtributos(raiz) {
        if (!raiz.querySelectorAll) return;

        const elementos = [];

        if (
            raiz instanceof Element &&
            raiz.matches('[data-ad], [data-advertisement], [data-sponsored]')
        ) {
            elementos.push(raiz);
        }

        elementos.push(
            ...raiz.querySelectorAll(
                '[data-ad], [data-advertisement], [data-sponsored]'
            )
        );

        elementos.forEach(elemento => {
            if (estaProtegido(elemento)) return;

            const valor = [
                elemento.getAttribute('data-ad'),
                elemento.getAttribute('data-advertisement'),
                elemento.getAttribute('data-sponsored')
            ].join(' ').toLowerCase();

            if (
                valor === '' ||
                valor === 'true' ||
                valor === '1' ||
                valor === 'advertisement' ||
                valor === 'sponsored'
            ) {
                ocultar(elemento, 'atributo publicitario');
            }
        });
    }

    // 5. Publicidad identificada mediante etiquetas visibles.
    function limpiarEtiquetas(raiz) {
        if (!raiz.querySelectorAll) return;

        const elementos = [];

        if (raiz instanceof Element && raiz.matches('span, label')) {
            elementos.push(raiz);
        }

        elementos.push(...raiz.querySelectorAll('span, label'));

        elementos.forEach(etiqueta => {
            if (estaProtegido(etiqueta)) return;

            const texto = (etiqueta.innerText || '').trim().toLowerCase();

            if (
                texto.length > 0 &&
                texto.length < 35 &&
                CONFIG.palabrasPublicidad.includes(texto)
            ) {
                const contenedor = etiqueta.closest(
                    '[class*="ad-container"], [class*="sponsored"], [data-ad-slot]'
                );

                if (contenedor) {
                    ocultar(contenedor, 'etiqueta publicitaria');
                }
            }
        });
    }

    // Procesar un nodo sin volver a analizar todo el documento.
    function procesar(raiz) {
        if (!raiz || !(raiz instanceof Element || raiz instanceof Document)) {
            return;
        }

        aplicarEstilos();
        limpiarSelectores(raiz);
        limpiarIframes(raiz);
        limpiarVideos(raiz);
        limpiarAtributos(raiz);
        limpiarEtiquetas(raiz);
    }

    // 6. Procesamiento por lotes para evitar trabajo excesivo
    // cuando una página agrega muchos elementos simultáneamente.
    function programarProcesamiento(nodos) {
        cola.push(...nodos);

        if (programado) return;

        programado = true;

        requestAnimationFrame(() => {
            programado = false;

            const lote = cola.splice(0, CONFIG.maxNodosPorLote);

            lote.forEach(procesar);

            if (cola.length > 0) {
                programarProcesamiento([]);
            }
        });
    }

    function iniciarObservador() {
        if (!document.body || observador) return;

        observador = new MutationObserver(mutaciones => {
            const nuevos = [];

            mutaciones.forEach(mutacion => {
                mutacion.addedNodes.forEach(nodo => {
                    if (nodo.nodeType === Node.ELEMENT_NODE) {
                        nuevos.push(nodo);
                    }
                });

                // Detectar cambios en src de iframes y vídeos.
                if (
                    mutacion.type === 'attributes' &&
                    mutacion.target instanceof Element
                ) {
                    nuevos.push(mutacion.target);
                }
            });

            if (nuevos.length) {
                programarProcesamiento(nuevos);
            }
        });

        observador.observe(document.body, {
            childList: true,
            subtree: true,
            attributes: true,
            attributeFilter: ['src', 'data-ad', 'data-sponsored']
        });

        log('Observador iniciado');
    }

    // 7. Inicio.
    function iniciar() {
        aplicarEstilos();
        procesar(document);

        iniciarObservador();

        log('Bloqueador iniciado');
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', iniciar, { once: true });
    } else {
        iniciar();
    }

    // API de diagnóstico.
    window.__adBlocker = {
        version: '2.0',
        estadisticas: () => ({ ...estadisticas }),
        limpiar: () => procesar(document),
        activo: () => Boolean(observador)
    };

})();

