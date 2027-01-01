package io.github.trytobeatthemaster.serverplugin.siedlung;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.util.List;
import java.util.jar.JarFile;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.zip.ZipEntry;

/**
 * Lädt im Hintergrund alles, was ein Ort zum Rechnen und Bauen braucht. Sonst kämen hunderte Klassen auf einmal in dem Tick, in dem der
 * erste Ort entsteht oder der erste Tag gerechnet wird, und der Server stockte spürbar.
 */
final class Warmup {

    private static final String END = ".class";
    /** Kommt ohne Bukkit aus, darf also auch schon fertig eingerichtet werden */
    private static final List<String> PURE = List.of("regeln/", "entwurf/");

    private Warmup() {
    }

    static void start(Ledger ledger, Logger logger) {
        Thread thread = new Thread(() -> {
            try {
                load();
                ledger.warm();
            } catch (IOException | URISyntaxException | ReflectiveOperationException | LinkageError | RuntimeException e) {
                // Dann lädt eben alles, sobald es gebraucht wird
                logger.log(Level.FINE, "Orte nicht vorgewärmt", e);
            }
        }, "Siedlungen vorwärmen");
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.setDaemon(true);
        thread.start();
    }

    private static void load() throws IOException, URISyntaxException, ReflectiveOperationException {
        String home = Warmup.class.getPackageName().replace('.', '/') + "/";
        File file = new File(Warmup.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (JarFile jar = new JarFile(file)) {
            for (String name : jar.stream().map(ZipEntry::getName).filter(name -> name.startsWith(home) && name.endsWith(END)).toList()) {
                boolean pure = PURE.stream().anyMatch(part -> name.startsWith(home + part));
                Class.forName(name.substring(0, name.length() - END.length()).replace('/', '.'), pure, Warmup.class.getClassLoader());
            }
        }
    }
}
