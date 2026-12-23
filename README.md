<div align="center">

<img src="docs/icono.svg" width="120" alt="Icono de ServerPro">

# ServerPro

**VPN para Android por UDP Custom, SSH y WireGuard, con cuentas gratuitas y en español.**

[![Android](https://github.com/DavidRamirez206/ServerPro/actions/workflows/android.yml/badge.svg)](https://github.com/DavidRamirez206/ServerPro/actions/workflows/android.yml)
[![Versión](https://img.shields.io/github/v/release/DavidRamirez206/ServerPro?label=versi%C3%B3n)](https://github.com/DavidRamirez206/ServerPro/releases/latest)
![Android 8+](https://img.shields.io/badge/Android-8%2B-3DDC84)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF)

[Descargar el APK](https://github.com/DavidRamirez206/ServerPro/releases/latest) · [Configuración](#configuración) · [Arquitectura](#arquitectura)

<img src="docs/inicio.png" width="250" alt="Selección de país"> <img src="docs/creando.png" width="250" alt="Pantalla de espera"> <img src="docs/resultado.png" width="250" alt="Datos de la conexión">

</div>

## Descripción

Los servicios de conexiones gratuitas suelen exigir recorrer varias páginas en inglés y llenas de anuncios.
ServerPro reduce ese proceso a elegir un país, resolver la verificación y tocar **Conectar**.
También se conecta a servidores propios.

## Características

- **Conexión integrada.** VPN por UDP Custom, SSH o WireGuard. El modo automático prueba UDP Custom y SSH, y usa el que funcione en cada red.
- **Todo a la vista.** Gráfica en vivo de bajada y subida, y un registro que explica cada paso de la conexión.
- **Aviso de vencimiento.** Notifica cuando a una cuenta le quedan menos de 12 horas y quita las que ya vencieron.
- **Reconexión sola.** Se recupera de las caídas y de los cambios entre wifi y datos móviles.
- **Selección automática del servidor.** Consulta los días disponibles en cada apertura y elige el que más dura; si hay empate, el más rápido desde el teléfono.
- **Formulario preparado.** Genera usuario y contraseña al azar, traduce la página y deja a la vista solo lo necesario.
- **Datos a mano.** Muestra el vencimiento y cada dato por separado, para copiarlos o usarlos en otra app.
- **Navegación más segura.** Bloquea contenido adulto, dominios de anuncios y ventanas emergentes, y rechaza las cookies no esenciales.
- **Tolerancia a errores.** Cambia las credenciales si el servicio las rechaza, descarta los toques dobles y avisa antes de perder una conexión sin copiar.
- **Amplia compatibilidad.** Funciona desde Android 8, incluido Huawei con EMUI 9 o superior, sin servicios de Google.

## Instalación

1. Descarga el APK desde [Releases](https://github.com/DavidRamirez206/ServerPro/releases/latest).
2. Ábrelo en el teléfono y autoriza la instalación desde esa fuente si Android lo pide.

Cada versión incluye un archivo `.sha256` para comprobar la descarga.

## Privacidad y alcance

- La persona resuelve siempre el captcha en la página original. La app no lo automatiza.
- No hay backend propio. Las credenciales solo se envían al servicio que crea la cuenta y al servidor elegido.
- Los servidores guardados se cifran con una clave del almacén seguro de Android y no entran en las copias de seguridad.
- El registro de conexión no incluye contraseñas ni los sitios visitados.
- El cifrado llega hasta el servidor. SSH avisa si el servidor deja de ser el mismo desde la primera conexión; UDP Custom no permite
  comprobar su identidad, porque cada servidor genera su propio certificado.
- Los servidores pertenecen a un tercero, actualmente vpnjantit.com, que puede ver a qué sitios se conecta cada usuario. No se recomienda usarlos para banca ni datos sensibles.
- ServerPro es un proyecto independiente, sin afiliación con ese servicio.

## Desarrollo

Requisitos: Linux x86-64, JDK 21 y el SDK de Android con el NDK 28.2.13676358. Go 1.20 se descarga solo al compilar;
en otros sistemas hay que instalarlo e indicar su ruta en la variable `GO`.

```bash
git clone --recurse-submodules https://github.com/DavidRamirez206/ServerPro.git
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
| `SITE1_SSH_PORT`, `SITE1_UDPGW_PORT` | Puertos de SSH y de badvpn-udpgw para conectarse desde la app | No |
| `SITE1_TIMEZONE` | Zona horaria de la fecha de vencimiento | No |
| `EXTRA_BLOCKED_DOMAINS` | Dominios adicionales para bloquear | No |

Las variables de entorno del sistema tienen prioridad sobre el archivo. `.env.example` sirve de plantilla para otro servicio.

## Arquitectura

```
app/src/main/
├── java/com/serverpro/app/
│   ├── Modelo.kt         Estado y flujo de la app
│   ├── Principal.kt      Inicio, menú, gráfica y registros
│   ├── Conexiones.kt     Estado de la conexión y servidores guardados
│   ├── Pantallas.kt      Creación de cuentas y resultado
│   ├── PaginaWeb.kt      WebView: carga, preparación y lectura de la página
│   ├── Bloqueador.kt     Decide qué dominios no se cargan
│   ├── Dias.kt           Duración de cada servidor y elección del mejor
│   ├── Formateador.kt    Extracción de datos y formato del string
│   ├── Estrellita.kt     Animaciones
│   └── vpn/
│       ├── Vpn.kt          Punto único para conectar y desconectar
│       ├── ServicioVpn.kt  Servicio de Android, reintentos y modo automático
│       ├── Enlace.kt       Conexión por SSH o por UDP Custom
│       ├── Tunel.kt        Sesión SSH y comprobación del servidor
│       ├── ProxySocks.kt   Une el tráfico del teléfono con el túnel
│       ├── Udp.kt          DNS y UDP dentro de SSH
│       └── Servidor.kt     Datos de cada servidor y almacén cifrado
├── jni/hev-socks5-tunnel   Convierte los paquetes de la VPN en conexiones
└── assets/                 Scripts de la página, traducciones y lista de dominios
udpcustom/                  Cliente de UDP Custom, en Go
```

El tráfico sigue este camino:

```
apps → interfaz VPN de Android → hev-socks5-tunnel → proxy local → SSH o UDP Custom → servidor → internet
```

WireGuard usa su librería oficial, que se encarga de todo el recorrido.

### Cliente de UDP Custom

UDP Custom está basado en Hysteria 1, con un saludo distinto: envía el usuario y la contraseña en campos separados.
`udpcustom/` adapta el cliente original a ese cambio. Usa Go 1.20 porque la versión de quic-go que necesita no admite otra más nueva.

La carpeta `mock/` contiene un servidor local con páginas de prueba, y `scripts/actualizar-bloqueo.sh` renueva la lista de dominios.

## Publicación

GitHub Actions ejecuta las pruebas y el análisis en cada cambio. Al llegar a `main`, lee los
[commits convencionales](https://www.conventionalcommits.org/es/v1.0.0/) desde la última versión y, si alguno lo pide,
compila, firma y publica el APK:

| Commit | Versión | Ejemplo |
|---|---|---|
| `feat!:` o `BREAKING CHANGE:` | Mayor | 1.1.0 → 2.0.0 |
| `feat:` | Menor | 1.1.0 → 1.2.0 |
| `fix:` o `perf:` | Parche | 1.1.0 → 1.1.1 |
| Cualquier otro | No publica | |

Requiere los secretos `KEYSTORE_BASE64` (almacén PKCS12 con el alias `serverpro`) y `KEYSTORE_PASSWORD`.
Todas las versiones deben firmarse con la misma clave para que puedan actualizarse.

## Créditos

Desarrollado por **Ismael Barrionuevo**.

Estrellita, la monita aulladora roja que acompaña la espera, está dibujada y animada en Kotlin.
Componentes de terceros:

- [Hysteria](https://github.com/apernet/hysteria) y [hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel), con licencia MIT.
- [WireGuard para Android](https://git.zx2c4.com/wireguard-android/about/) y [sshj](https://github.com/hierynomus/sshj), con licencia Apache 2.0.
- [Bouncy Castle](https://www.bouncycastle.org), con licencia propia de tipo MIT.
- Lista de dominios de [StevenBlack/hosts](https://github.com/StevenBlack/hosts), con licencia MIT.
