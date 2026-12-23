import java.net.URI
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// ---------- Configuración desde .env ----------
// Una variable de entorno del sistema con el mismo nombre tiene prioridad sobre el archivo.

val valoresEnv: Map<String, String> =
    (providers.fileContents(rootProject.layout.projectDirectory.file(".env")).asText.orNull ?: "")
        .lines()
        .filter { it.isNotBlank() && !it.trimStart().startsWith("#") && "=" in it }
        .associate { it.substringBefore("=").trim() to it.substringAfter("=").trim() }

fun opcional(nombre: String): String =
    providers.environmentVariable(nombre).orNull ?: valoresEnv[nombre].orEmpty()

fun requerida(nombre: String): String = opcional(nombre).ifBlank {
    throw GradleException("Falta $nombre. Copia .env.example como .env y complétalo.")
}

fun literalJava(valor: String): String = buildString {
    append('"')
    valor.forEach { c ->
        when {
            c == '\\' || c == '"' -> append('\\').append(c)
            c.code in 32..126 -> append(c)
            else -> append("\\u%04x".format(c.code))
        }
    }
    append('"')
}

val resultTemplate = requerida("RESULT_TEMPLATE")
val datosDeSitio = listOf("URL", "SUB_URLS", "REGEX", "USER_SELECTOR", "PASSWORD_SELECTOR")

val valoresSitio: Map<String, String> =
    datosDeSitio.associate { "SITE1_$it" to requerida("SITE1_$it") } +
        listOf(
            "SITE1_ALLOWED_DOMAINS", "SITE1_REJECT_COOKIES_SELECTOR",
            "SITE1_LIST_PATHS", "SITE1_DAYS_REGEX", "SITE1_TIMEZONE",
            "SITE1_SSH_PORT", "SITE1_UDPGW_PORT",
        ).associateWith { opcional(it) }

// Los errores del .env se detectan aquí y no cuando la app ya está instalada.
val gruposPlantilla = Regex("""\{([a-zA-Z][a-zA-Z0-9]*)\}""").findAll(resultTemplate).map { it.groupValues[1] }.toList()
if (gruposPlantilla.isEmpty()) throw GradleException("RESULT_TEMPLATE no tiene ningún {dato}")

fun validarSitio(sitio: String) {
    val url = valoresSitio.getValue("${sitio}_URL")
    val uri = runCatching { URI(url) }.getOrNull()
    if (uri?.host == null || !(uri.scheme == "https" || (uri.scheme == "http" && uri.host == "localhost"))) {
        throw GradleException("${sitio}_URL debe ser una dirección https completa, por ejemplo https://ejemplo.com (valor actual: $url)")
    }
    val subUrls = valoresSitio.getValue("${sitio}_SUB_URLS").split(";").filter { it.isNotBlank() }
    if (subUrls.isEmpty()) throw GradleException("${sitio}_SUB_URLS no tiene ninguna página")
    subUrls.forEach {
        val partes = it.split("|")
        if (partes.size !in 2..3 || partes.any(String::isBlank) || "://" in partes[1]) {
            throw GradleException("${sitio}_SUB_URLS: \"$it\" debe tener la forma País|/ruta o País|/ruta|servidor:puerto")
        }
        if (partes.size == 3 && !Regex("""[\w.-]+:\d{1,5}""").matches(partes[2].trim())) {
            throw GradleException("${sitio}_SUB_URLS: \"${partes[2]}\" debe tener la forma servidor:puerto")
        }
    }
    val patron = try {
        Pattern.compile(valoresSitio.getValue("${sitio}_REGEX"))
    } catch (e: PatternSyntaxException) {
        throw GradleException("${sitio}_REGEX no es una expresión válida: ${e.message}")
    }
    (gruposPlantilla + listOf("user", "password") - patron.namedGroups().keys).forEach {
        throw GradleException("${sitio}_REGEX no tiene el grupo (?<$it>...), que la app necesita")
    }
}
validarSitio("SITE1")
listOf("SITE1_SSH_PORT", "SITE1_UDPGW_PORT").forEach {
    val puerto = valoresSitio.getValue(it)
    if (puerto.isNotEmpty() && puerto.toIntOrNull() !in 1..65535) throw GradleException("$it debe ser un puerto (valor actual: $puerto)")
}
valoresSitio.getValue("SITE1_DAYS_REGEX").takeIf { it.isNotEmpty() }?.let {
    val grupos = runCatching { Pattern.compile(it).namedGroups().keys }.getOrDefault(emptySet())
    if (!grupos.containsAll(listOf("server", "days"))) {
        throw GradleException("SITE1_DAYS_REGEX debe ser válida y tener los grupos (?<server>...) y (?<days>...)")
    }
}

android {
    namespace = "com.serverpro.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.serverpro.app"
        minSdk = 26 // primera versión con grupos con nombre en java.util.regex
        targetSdk = 36
        // En GitHub salen de la etiqueta (v1.2.3) y del número de ejecución; ver .github/workflows/android.yml
        ndk.abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        externalNativeBuild.ndkBuild {
            targets += "hev-socks5-tunnel"
            arguments += "APP_CFLAGS=-O3"
        }

        versionCode = opcional("VERSION_CODE").toIntOrNull() ?: 1
        versionName = opcional("VERSION_NAME").ifEmpty { "1.0.0" }

        buildConfigField("String", "RESULT_TEMPLATE", literalJava(resultTemplate))
        valoresSitio.forEach { (nombre, valor) -> buildConfigField("String", nombre, literalJava(valor)) }
        buildConfigField("String", "EXTRA_BLOCKED_DOMAINS", literalJava(opcional("EXTRA_BLOCKED_DOMAINS")))
    }

    // La clave no está en el repositorio: sin estas variables, el APK de release sale sin firmar.
    val almacen = opcional("KEYSTORE_FILE")
    if (almacen.isNotEmpty()) {
        signingConfigs.create("release") {
            storeFile = file(almacen)
            storePassword = requerida("KEYSTORE_PASSWORD")
            keyAlias = "serverpro"
            keyPassword = requerida("KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    ndkVersion = "28.2.13676358"
    externalNativeBuild.ndkBuild.path = file("src/main/jni/hev-socks5-tunnel/Android.mk")
    sourceSets["main"].jniLibs.srcDir(layout.buildDirectory.dir("udpcustom"))
    // El cliente de UDP Custom es un programa: Android tiene que extraerlo para poder ejecutarlo.
    packaging.jniLibs.useLegacyPackaging = true
    packaging.resources.merges += setOf("META-INF/LICENSE.md", "META-INF/NOTICE.md")
    packaging.resources.excludes += listOf("META-INF/versions/**", "META-INF/*.kotlin_module", "org/bouncycastle/pqc/**")

    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true // lo pide WireGuard
    }
}

val compilarUdpCustom = tasks.register<Exec>("compilarUdpCustom") {
    val script = rootProject.file("scripts/compilar-udpcustom.sh")
    val salida = layout.buildDirectory.dir("udpcustom")
    val ndk = androidComponents.sdkComponents.ndkDirectory
    inputs.files(script, rootProject.fileTree("udpcustom"))
    outputs.dir(salida)
    executable = script.path
    argumentProviders.add(CommandLineArgumentProvider { listOf(ndk.get().asFile.path, salida.get().asFile.path) })
}
tasks.named("preBuild") { dependsOn(compilarUdpCustom) }

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("com.wireguard.android:tunnel:1.0.20260102")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation("com.hierynomus:sshj:0.50.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    // sshj la necesita para las claves PEM con contraseña, pero no la declara.
    implementation("org.bouncycastle:bcpkix-jdk18on:1.87")
    testImplementation("junit:junit:4.13.2")
}
