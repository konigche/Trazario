// App Android de Trazario: interfaz con Views propias (sin AndroidX), núcleo en :core.
import java.util.Properties

plugins {
    id("com.android.application")
    kotlin("android")
}

// Firma estable para instalar actualizaciones encima sin perder las libretas.
// Se busca en -Ptrazario.firma=/ruta/firma.properties, en $TRAZARIO_FIRMA o en /mnt/project-files/firma/firma.properties.
// firma.properties: archivo=trazario.jks, clave=..., alias=trazario, claveAlias=...
val firmaProps: File? = listOfNotNull(
    providers.gradleProperty("trazario.firma").orNull, System.getenv("TRAZARIO_FIRMA"), "/mnt/project-files/firma/firma.properties",
).map { file(it) }.firstOrNull { it.isFile }

android {
    namespace = "trazario.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.trazario"
        minSdk = 26
        targetSdk = 35
        versionCode = 29
        versionName = "2.12.2"
    }

    flavorDimensions += "equipo"
    productFlavors {
        // Viwoods: la tinta rápida (API oculta ENoteSetting) exige targetSdk 30. Se instala desde el APK.
        create("viwoods") {
            dimension = "equipo"; targetSdk = 30
            // icono plano (sin capas adaptables): el lanzador de la Viwoods ponía las capas sobre fondo negro
            manifestPlaceholders["icono"] = "@mipmap/ic_launcher_viwoods"
        }
        // Cualquier tableta o celular.
        create("general") { dimension = "equipo"; applicationIdSuffix = ".general"; manifestPlaceholders["icono"] = "@mipmap/ic_launcher" }
    }

    signingConfigs {
        if (firmaProps != null) create("trazario") {
            val p = Properties().apply { firmaProps.inputStream().use { load(it) } }
            storeFile = File(firmaProps.parentFile, p.getProperty("archivo"))
            storePassword = p.getProperty("clave"); keyAlias = p.getProperty("alias"); keyPassword = p.getProperty("claveAlias")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("trazario") ?: signingConfigs.getByName("debug")
        }
        debug { signingConfigs.findByName("trazario")?.let { signingConfig = it } }
    }

    buildFeatures { buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    lint { abortOnError = false; checkReleaseBuilds = false }
    packaging { resources.excludes += setOf("META-INF/*.kotlin_module", "kotlin/**", "DebugProbesKt.bin") }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core"))
}
