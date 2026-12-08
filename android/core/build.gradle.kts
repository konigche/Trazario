// Núcleo de Trazario: lógica pura portada 1:1 desde web/src/app.js. Sin Android.
plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    testImplementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    systemProperty("trazario.testdata", rootProject.projectDir.resolve("../testdata").absolutePath)
    systemProperty("trazario.tools", rootProject.projectDir.resolve("../tools").absolutePath)
    // Prueba diferencial: ./gradlew :core:test -Ptrazario.fuzz=/ruta/fuzz.json (de node tools/gen_vectores.mjs --fuzz N)
    providers.gradleProperty("trazario.fuzz").orNull?.let { systemProperty("trazario.fuzz", it); outputs.upToDateWhen { false } }
    maxHeapSize = "8g"
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
