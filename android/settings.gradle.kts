// Trazario Android. El módulo de Android (:app) se incluye solo si hay SDK de Android;
// :core es Kotlin/JVM puro y se compila y prueba en cualquier computadora.
//
// Repositorios: google() solo para paquetes de Android/Google; lo demás de Maven Central.
// Con -Ptrazario.espejo=true (o en ~/.gradle/gradle.properties) se usa el espejo de Maven Central
// de Google, útil cuando repo.maven.apache.org responde 429 (demasiadas peticiones).
pluginManagement {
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
        gradlePluginPortal()
    }
    // Versiones de los plugins de Android: se resuelven solo si se usa :app (que necesita el SDK).
    plugins {
        id("com.android.application") version "8.7.3"
        id("org.jetbrains.kotlin.android") version "2.2.21"
    }
}
dependencyResolutionManagement {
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
}
rootProject.name = "Trazario"
include(":core")

val hayAndroidSdk = System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null ||
    file("local.properties").let { it.exists() && it.readText().contains("sdk.dir") }
if (hayAndroidSdk) {
    include(":app")
}
