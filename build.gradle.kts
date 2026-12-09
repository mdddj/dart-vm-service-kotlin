import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.5.0"
    kotlin("plugin.serialization") version "2.5.0"
    `java-library`
    `maven-publish`
    signing
}

group = providers.gradleProperty("group").get()
version = providers.gradleProperty("version").get()

description = "Kotlin (coroutines) client for the Dart VM Service Protocol: debug, hot reload, profile and monitor Dart/Flutter apps"

repositories {
    mavenCentral()
}

dependencies {
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    testImplementation(kotlin("test"))
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
    withSourcesJar()
    withJavadocJar()
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
        freeCompilerArgs.add("-Xjdk-release=21")
    }
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}

// The examples live in the main source set under a dedicated package so they can
// reuse the library directly; they are stripped from the published jar.
tasks.jar {
    exclude("io/github/mdddj/dartvmservice/examples/**")
}

val exampleClasses = mapOf(
    "runSmoke" to "io.github.mdddj.dartvmservice.examples.Smoke",
    "runInspect" to "io.github.mdddj.dartvmservice.examples.Inspect",
    "runHot" to "io.github.mdddj.dartvmservice.examples.Hot",
    "runHttpMonitor" to "io.github.mdddj.dartvmservice.examples.HttpMonitor",
    "runFlutter" to "io.github.mdddj.dartvmservice.examples.Flutter",
)

exampleClasses.forEach { (taskName, main) ->
    tasks.register<JavaExec>(taskName) {
        group = "examples"
        description = "Run the $main example (needs a running Dart/Flutter VM service)"
        mainClass = main
        classpath = sourceSets.main.get().runtimeClasspath
        standardInput = System.`in`
    }
}

tasks.register<JavaExec>("runLiveProbe") {
    group = "examples"
    description = "Probe a live VM service; pass -Purl=ws://... or use VM_SERVICE_URL"
    mainClass = "io.github.mdddj.dartvmservice.examples.LiveProbe"
    classpath = sourceSets.main.get().runtimeClasspath
    (project.findProperty("url") as String?)?.let { args(it) }
}

tasks.register<JavaExec>("runDeviceProbe") {
    group = "examples"
    description = "Report the device and run a real hot reload; pass -Purl=ws://..."
    mainClass = "io.github.mdddj.dartvmservice.examples.DeviceProbe"
    classpath = sourceSets.main.get().runtimeClasspath
    (project.findProperty("url") as String?)?.let { args(it) }
}

tasks.register<JavaExec>("runDeviceInfoProbe") {
    group = "examples"
    description = "Evaluate dart:io/dart:ui on the live app to identify the device"
    mainClass = "io.github.mdddj.dartvmservice.examples.DeviceInfoProbe"
    classpath = sourceSets.main.get().runtimeClasspath
    (project.findProperty("url") as String?)?.let { args(it) }
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
            artifactId = "dart-vm-service"
            pom {
                name.set("Dart VM Service SDK")
                description.set(
                    "Kotlin/JVM coroutines client for the Dart VM Service Protocol: " +
                        "debug, hot reload, profile and monitor Dart/Flutter apps.",
                )
                url.set("https://github.com/mdddj/dart-vm-service")
                licenses {
                    license {
                        name.set("MIT")
                        url.set("https://opensource.org/licenses/MIT")
                    }
                    license {
                        name.set("Apache-2.0")
                        url.set("https://www.apache.org/licenses/LICENSE-2.0")
                    }
                }
                developers {
                    developer {
                        id.set("mdddj")
                        name.set("mdddj")
                        url.set("https://github.com/mdddj")
                    }
                }
                scm {
                    connection.set("scm:git:https://github.com/mdddj/dart-vm-service.git")
                    developerConnection.set("scm:git:ssh://git@github.com/mdddj/dart-vm-service.git")
                    url.set("https://github.com/mdddj/dart-vm-service")
                }
            }
        }
    }
    repositories {
        // Central Portal wants a bundle, not a live repository: `publishAllPublicationsToBundle`
        // writes build/central-bundle, which scripts/publish-central.sh signs and uploads.
        maven {
            name = "bundle"
            url = uri(layout.buildDirectory.dir("central-bundle"))
        }
        maven {
            name = "mavenLocal"
            url = uri(layout.buildDirectory.dir("maven-local"))
        }
    }
}

signing {
    // Signing needs a key; scripts/publish-central.sh signs with the gpg CLI instead.
    isRequired = false
    sign(publishing.publications["maven"])
}
