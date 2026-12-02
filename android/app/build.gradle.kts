import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Versión de la app. En CI llega del tag (v0.4.0-beta.2 -> -PappVersion=0.4.0-beta.2);
// en local, sin la propiedad, se usa una beta 0.0.0 para no chocar con ninguna release.
val appVersion: String = (findProperty("appVersion") as String?) ?: "0.0.0-beta.1"

/**
 * Deriva el versionCode de la versión semántica, de forma determinista:
 *   major·10⁶ + minor·10⁴ + patch·10² + etapa   (beta.N -> N, estable -> 99)
 * Así una estable siempre supera a sus betas (Android solo instala versionCode mayores)
 * y el mismo tag produce el mismo versionCode en local y en CI.
 *   0.0.1-beta.1 -> 101 · 0.4.0-beta.2 -> 40002 · 0.4.0 -> 40099
 */
fun versionCodeFor(version: String): Int {
    val match = Regex("""^(\d+)\.(\d+)\.(\d+)(?:-beta\.(\d+))?$""").matchEntire(version)
        ?: error("Versión no válida: '$version'. Formato esperado: X.Y.Z o X.Y.Z-beta.N")
    val (majorText, minorText, patchText, betaText) = match.destructured
    val major = majorText.toInt()
    val minor = minorText.toInt()
    val patch = patchText.toInt()
    // Sin sufijo -beta.N es una estable: etapa 99, por encima de cualquier beta.
    val stage = if (betaText.isEmpty()) 99 else betaText.toInt()
    require(minor < 100 && patch < 100) { "minor y patch deben ser < 100: '$version'" }
    require(stage in 1..99) { "La beta debe estar entre 1 y 98: '$version'" }
    require(betaText.isEmpty() || stage <= 98) { "La beta debe estar entre 1 y 98: '$version'" }
    return major * 1_000_000 + minor * 10_000 + patch * 100 + stage
}

// La firma de release solo existe en CI: el workflow decodifica el keystore de los
// secretos de GitHub en un archivo temporal y pasa su ruta por variable de entorno.
// El keystore nunca está en el repositorio (spec §10).
val releaseKeystorePath: String? = System.getenv("ANDROID_KEYSTORE_PATH")

android {
    namespace = "io.github.hhhhaaarry.reelblocker"
    compileSdk = 36

    defaultConfig {
        // Permanente: cambiarlo crea otra app distinta y obliga a reinstalar.
        applicationId = "io.github.hhhhaaarry.reelblocker"
        minSdk = 29
        targetSdk = 36
        versionCode = versionCodeFor(appVersion)
        // Igual que el tag sin la "v": Obtainium compara ambos para detectar versiones.
        versionName = appVersion
    }

    signingConfigs {
        if (releaseKeystorePath != null) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                // Keystore PKCS12: la contraseña de la clave es la del almacén.
                keyPassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Sin keystore (build local) el APK de release sale sin firmar; el workflow
            // verifica la firma antes de publicar, así que nunca se publica uno sin firmar.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}
