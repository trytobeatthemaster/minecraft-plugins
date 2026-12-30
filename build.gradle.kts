plugins {
    java
    id("xyz.jpenilla.run-paper") version "3.0.2"
}

// Muss zur MINECRAFT_VERSION des Servers in Coolify passen
val mcVersion = "26.3"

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
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks {
    jar {
        // Fester Dateiname, damit die Download-URL des Releases stabil bleibt
        archiveFileName.set("ServerPlugin.jar")
    }
    processResources {
        val props = mapOf("version" to project.version.toString())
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
