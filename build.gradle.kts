import java.security.MessageDigest
import java.util.HexFormat

plugins {
    java
    id("xyz.jpenilla.run-paper") version "3.2.0"
}

// Muss zur MINECRAFT_VERSION des Servers in Coolify passen
val mcVersion = "26.3"

// Lädt der Server beim ersten Start selbst, siehe libraries in plugin.yml
val anthropicSdk = "com.anthropic:anthropic-java:3.24.0"

val voicePack = file("ressourcenpaket/Raucherpause.zip")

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
    // Zur Laufzeit bringt der Server Gson mit, die Tests brauchen es selbst
    testImplementation("com.google.code.gson:gson:2.14.0")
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
    // Die Zip liegt im Repo, damit Spieler sie dort laden können. Nur nach geänderten Klängen neu packen und einchecken
    val ressourcenpaket by registering(Zip::class) {
        from("ressourcenpaket/paket")
        archiveFileName.set("Raucherpause.zip")
        destinationDirectory.set(layout.projectDirectory.dir("ressourcenpaket"))
        entryCompression = ZipEntryCompression.STORED
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
        filePermissions { unix("644") }
        dirPermissions { unix("755") }
    }
    test {
        mustRunAfter(ressourcenpaket)
        inputs.files(fileTree("ressourcenpaket/paket"), voicePack, file("ressourcenpaket/aussprache.csv"))
        useJUnitPlatform()
        // Dauerlauf für den Hausgenerator: gradle test -Dhaeuser=1000
        providers.systemProperty("haeuser").orNull?.let { systemProperty("haeuser", it) }
        // Das Regelwerk mit einem echten Stadtplan messen, der nicht ins Repo gehört: gradle test -Dsiedlung.plan=<Ordner>
        providers.systemProperty("siedlung.plan").orNull?.let { systemProperty("siedlung.plan", it) }
    }
    processResources {
        mustRunAfter(ressourcenpaket)
        inputs.file(voicePack)
        filesMatching("rauchen/paket.sha1") {
            val digest = MessageDigest.getInstance("SHA-1").digest(voicePack.readBytes())
            expand("sha1" to HexFormat.of().formatHex(digest))
        }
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
