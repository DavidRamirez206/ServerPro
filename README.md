<div align="center">

<img src="docs/icono.svg" width="120" alt="Icono de ServerPro">

# ServerPro

**Conexiones SSH/UDP gratuitas en Android, en tres pasos y en español.**

[![Android](https://github.com/DavidRamirez206/ServerPro/actions/workflows/android.yml/badge.svg)](https://github.com/DavidRamirez206/ServerPro/actions/workflows/android.yml)
[![Versión](https://img.shields.io/github/v/release/DavidRamirez206/ServerPro?label=versi%C3%B3n)](https://github.com/DavidRamirez206/ServerPro/releases/latest)
![Android 8+](https://img.shields.io/badge/Android-8%2B-3DDC84)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF)

[Descargar el APK](https://github.com/DavidRamirez206/ServerPro/releases/latest) · [Configuración](#configuración) · [Arquitectura](#arquitectura)

<img src="docs/inicio.png" width="250" alt="Selección de país"> <img src="docs/creando.png" width="250" alt="Pantalla de espera"> <img src="docs/resultado.png" width="250" alt="Datos de la conexión">

</div>

## Descripción

Los servicios de conexiones gratuitas suelen exigir recorrer varias páginas en inglés y llenas de anuncios.
ServerPro reduce ese proceso a elegir un país, resolver la verificación y copiar el resultado.

## Características

- **Selección automática del servidor.** Consulta los días disponibles en cada apertura y elige el que más dura; si hay empate, el más rápido desde el teléfono.
- **Formulario preparado.** Genera usuario y contraseña al azar, traduce la página y deja a la vista solo lo necesario.
- **Resultado inmediato.** Entrega el string completo, su vencimiento y cada dato por separado, listos para copiar.
- **Navegación más segura.** Bloquea contenido adulto, dominios de anuncios y ventanas emergentes, y rechaza las cookies no esenciales.
- **Tolerancia a errores.** Cambia las credenciales si el servicio las rechaza, descarta los toques dobles y avisa antes de perder una conexión sin copiar.
- **Amplia compatibilidad.** Funciona desde Android 8, incluido Huawei con EMUI 9 o superior, sin servicios de Google.

## Instalación

1. Descarga el APK desde [Releases](https://github.com/DavidRamirez206/ServerPro/releases/latest).
2. Ábrelo en el teléfono y autoriza la instalación desde esa fuente si Android lo pide.

Cada versión incluye un archivo `.sha256` para comprobar la descarga.

## Privacidad y alcance

- La persona resuelve siempre el captcha en la página original. La app no lo automatiza.
- No hay backend propio. Las credenciales no se guardan en archivos ni se envían a terceros distintos del servicio que crea la cuenta.
- Los servidores pertenecen a un tercero, actualmente vpnjantit.com, que puede ver a qué sitios se conecta cada usuario. No se recomienda usarlos para banca ni datos sensibles.
- ServerPro es un proyecto independiente, sin afiliación con ese servicio.

## Desarrollo

Requisitos: JDK 21 y el SDK de Android.

```bash
git clone https://github.com/DavidRamirez206/ServerPro.git
cd ServerPro
./gradlew testDebugUnitTest lintDebug   # pruebas y análisis
./gradlew installDebug                  # instala en el teléfono conectado por USB
```

La versión de desarrollo y la de Releases tienen firmas distintas: hay que desinstalar una antes de instalar la otra.

## Configuración

Todo lo que depende del servicio está en `.env`, que se lee y se valida al compilar.

> [!NOTE]
> **El `.env` está en el repositorio de forma intencional.** No contiene contraseñas, claves ni ningún otro secreto: solo
> direcciones públicas, selectores y expresiones regulares. Se incluye para que quien clone el proyecto pueda compilarlo de
> inmediato y tenga una referencia real al modificarlo. La clave de firma se guarda en los secretos de GitHub, nunca en el código.

| Variable | Descripción | Obligatoria |
|---|---|:---:|
| `RESULT_TEMPLATE` | Formato del string, por ejemplo `{host}:443@{user}:{password}` | Sí |
| `SITE1_URL` | Dirección principal del servicio | Sí |
| `SITE1_SUB_URLS` | Formularios: `País\|/ruta\|servidor:puerto`, separados por `;`. El servidor es opcional | Sí |
| `SITE1_REGEX` | Expresión que extrae los datos. Requiere los grupos `user` y `password`; admite `expires` | Sí |
| `SITE1_USER_SELECTOR`, `SITE1_PASSWORD_SELECTOR` | Selectores CSS de los campos | Sí |
| `SITE1_ALLOWED_DOMAINS` | Dominios que el servicio necesita aunque estén en la lista de bloqueo | No |
| `SITE1_REJECT_COOKIES_SELECTOR` | Botón para rechazar las cookies no esenciales | No |
| `SITE1_LIST_PATHS`, `SITE1_DAYS_REGEX` | Páginas con los días de cada servidor y cómo leerlos | No |
| `SITE1_TIMEZONE` | Zona horaria de la fecha de vencimiento | No |
| `EXTRA_BLOCKED_DOMAINS` | Dominios adicionales para bloquear | No |

Las variables de entorno del sistema tienen prioridad sobre el archivo. `.env.example` sirve de plantilla para otro servicio.

## Arquitectura

```
app/src/main/
├── java/com/serverpro/app/
│   ├── Modelo.kt         Estado y flujo de la app
│   ├── Pantallas.kt      Interfaz en Jetpack Compose
│   ├── PaginaWeb.kt      WebView: carga, preparación y lectura de la página
│   ├── Bloqueador.kt     Decide qué dominios no se cargan
│   ├── Dias.kt           Duración de cada servidor y elección del mejor
│   ├── Velocidad.kt      Medición de la latencia
│   ├── Formateador.kt    Extracción de datos y formato del string
│   ├── Banderas.kt       Banderas dibujadas en Canvas
│   └── Estrellita.kt     Animación de espera
└── assets/
    ├── pagina.js               Prepara el formulario y traduce
    ├── bloqueador.js           Reglas propias dentro de la página
    ├── traducciones.json       Textos en inglés y su traducción
    └── dominios_bloqueados.txt Lista de dominios
```

La carpeta `mock/` contiene un servidor local con páginas de prueba, y `scripts/actualizar-bloqueo.sh` renueva la lista de dominios.

## Publicación

GitHub Actions ejecuta las pruebas y el análisis en cada cambio. Al subir una etiqueta, también compila, firma y publica el APK:

```bash
git tag v1.0.1
git push origin v1.0.1
```

Requiere los secretos `KEYSTORE_BASE64` (almacén PKCS12 con el alias `serverpro`) y `KEYSTORE_PASSWORD`.
Todas las versiones deben firmarse con la misma clave para que puedan actualizarse.

## Créditos

Desarrollado por **Ismael Barrionuevo**.

Estrellita, la monita aulladora roja que acompaña la espera, está dibujada y animada en Kotlin.
La lista de dominios proviene de [StevenBlack/hosts](https://github.com/StevenBlack/hosts), con licencia MIT.
