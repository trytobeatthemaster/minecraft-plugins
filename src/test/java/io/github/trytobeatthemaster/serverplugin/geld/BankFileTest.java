package io.github.trytobeatthemaster.serverplugin.geld;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BankFileTest {

    private final UUID anna = UUID.randomUUID();
    private final Logger logger = Logger.getAnonymousLogger();
    @TempDir
    private Path folder;
    private Path file;

    @BeforeEach
    void setUp() {
        logger.setLevel(Level.OFF);
        file = folder.resolve("neu").resolve("taler.tsv");
    }

    private BankFile open() {
        return new BankFile(file, Clock.systemUTC(), logger);
    }

    @Test
    void closeKeepsTheLastBooking() {
        for (int i = 1; i <= 20; i++) {
            BankFile store = open();
            store.bank().deposit(anna, 1, "Plätzchen");
            store.close();
            assertEquals(Bank.START + i, open().bank().balance(anna));
        }
        assertFalse(Files.exists(file.resolveSibling("taler.tsv.tmp")));
    }

    @Test
    void savesByItselfWithinSeconds() throws Exception {
        BankFile store = open();
        store.bank().deposit(anna, 7, "Plätzchen");
        for (int i = 0; i < 100 && !Files.exists(file); i++) {
            Thread.sleep(50);
        }
        assertEquals(Bank.START + 7, open().bank().balance(anna));
        store.close();
    }

    @Test
    void damagedFileIsCopiedBeforeItIsOverwritten() throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, List.of("konto\t" + anna + "\tAnna\t250", "Unsinn"));
        BankFile store = open();
        assertEquals(250, store.bank().balance(anna));
        store.close();
        try (var files = Files.list(file.getParent())) {
            assertTrue(files.anyMatch(path -> path.getFileName().toString().contains(".defekt-")));
        }
    }

    @Test
    void noAccountsYetIsNotDamage() throws IOException {
        open().close();
        assertEquals(0, Files.size(file));
        open().close();
        // Bis hierher schrieb der Server ohne Konten eine leere Zeile
        Files.writeString(file, "\n");
        open().close();
        try (var files = Files.list(file.getParent())) {
            assertEquals(List.of(file), files.toList());
        }
    }

    @Test
    void unreadableFileIsNeverReplaced() throws IOException {
        Files.createDirectories(file);
        BankFile store = open();
        store.bank().deposit(anna, 7, "Plätzchen");
        store.close();
        assertTrue(Files.isDirectory(file));
    }
}
