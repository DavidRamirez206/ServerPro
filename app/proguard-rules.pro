# El código nativo busca esta clase y sus métodos por nombre.
-keep class hev.htproxy.TProxyService { *; }

# BouncyCastle y sshj cargan los algoritmos por nombre.
-keep class org.bouncycastle.jcajce.provider.** { *; }
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class net.schmizz.sshj.** { *; }
-keep class com.hierynomus.sshj.** { *; }
-dontwarn org.slf4j.**
-dontwarn org.ietf.jgss.**
-dontwarn javax.security.auth.login.**
-dontwarn sun.security.**
-dontwarn javax.naming.**

# Para entender los errores que se guardan en Registros.
-keepattributes SourceFile,LineNumberTable
