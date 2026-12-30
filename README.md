# minecraft-plugins

Paper-Plugin für den Minecraft-Server. Jeder Push auf `main` baut die Jar und veröffentlicht sie als Release.

## Ablauf

1. Code in `src/main/java/...` ändern und auf `main` pushen
2. GitHub Actions baut `ServerPlugin.jar` und legt ein neues Release an
3. Den Minecraft-Service in Coolify neu starten. Beim Start lädt der Server die neueste Jar von
   `https://github.com/trytobeatthemaster/minecraft-plugins/releases/latest/download/ServerPlugin.jar`

## Lokal entwickeln

Voraussetzung: Gradle 9.1 oder neuer. Das JDK 25 lädt Gradle bei Bedarf selbst herunter.

    gradle build       # baut build/libs/ServerPlugin.jar
    gradle runServer   # startet einen lokalen Paper-Testserver mit dem Plugin

## Versionen

Server und Plugin laufen auf Paper 26.3. Bei einem Versionswechsel drei Stellen anpassen:
`MINECRAFT_VERSION` in Coolify, `mcVersion` in `build.gradle.kts` und `api-version` in `plugin.yml`.
