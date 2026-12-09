// El plugin de Android se carga en el classpath raíz (junto al de Kotlin) solo si hay SDK:
// si cada uno quedara en un classloader distinto, kotlin-android no encuentra BaseVariant.
// Sin SDK, :core sigue compilando sin descargar nada de Google.
buildscript {
    val hayAndroidSdk = System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null ||
        file("local.properties").let { it.exists() && it.readText().contains("sdk.dir") }
    if (hayAndroidSdk) {
        val espejo = providers.gradleProperty("trazario.espejo").orNull == "true"
        repositories {
            google {
                content {
                    includeGroupByRegex("com\\.android.*")
                    includeGroupByRegex("com\\.google.*")
                    includeGroupByRegex("androidx.*")
                }
            }
            if (espejo) maven("https://maven-central.storage-download.googleapis.com/maven2")
            mavenCentral()
        }
        dependencies { classpath("com.android.tools.build:gradle:8.7.3") }
    }
}

plugins {
    kotlin("jvm") version "2.2.21" apply false
    kotlin("android") version "2.2.21" apply false
    kotlin("plugin.serialization") version "2.2.21" apply false
}
