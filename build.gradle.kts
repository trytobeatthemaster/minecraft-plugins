plugins {
    java
    id("xyz.jpenilla.run-paper") version "3.2.0"
}

// Muss zur MINECRAFT_VERSION des Servers in Coolify passen
val mcVersion = "26.3"

// Lädt der Server beim ersten Start selbst, siehe libraries in plugin.yml
val anthropicSdk = "com.anthropic:anthropic-java:3.24.0"

group = "io.github.trytobeatthemaster"
version = (findProperty("pluginVersion") as String?) ?: "dev"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/") {
        name = "papermc"
    }
}

dependencies {
    // Die API liefert der Server zur Laufzeit, deshalb nur compileOnly
    compileOnly("io.papermc.paper:paper-api:$mcVersion.build.+")

    compileOnly(anthropicSdk)

    // Tests brauchen einfache API-Klassen wie Material und Vector
    testImplementation(anthropicSdk)
    testImplementation("io.papermc.paper:paper-api:$mcVersion.build.+")
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks {
    jar {
        // Fester Dateiname, damit die Download-URL des Releases stabil bleibt
        archiveFileName.set("ServerPlugin.jar")
    }
    // Gleicher Inhalt ergibt dieselbe Datei und damit denselben SHA-1, sonst lädt jeder Client nach jedem Release neu
    val ressourcenpaket by registering(Zip::class) {
        from("ressourcenpaket/paket")
        archiveFileName.set("Raucherpause.zip")
        destinationDirectory.set(layout.buildDirectory.dir("ressourcenpaket"))
        entryCompression = ZipEntryCompression.STORED
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
        filePermissions { unix("644") }
        dirPermissions { unix("755") }
    }
    assemble {
        dependsOn(ressourcenpaket)
    }
    test {
        useJUnitPlatform()
    }
    processResources {
        val props = mapOf("version" to project.version.toString(), "anthropicSdk" to anthropicSdk)
        inputs.properties(props)
        filesMatching("plugin.yml") {
            expand(props)
        }
    }
    runServer {
        // Lokaler Testserver: gradle runServer
        minecraftVersion(mcVersion)
    }
}
