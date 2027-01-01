package io.github.trytobeatthemaster.serverplugin.welten;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldCopyTest {

    @TempDir
    Path folder;

    @Test
    void copiesTheMapButNotTheIdentityOfTheWorld() throws Exception {
        Path source = map();
        // Rest eines abgebrochenen Versuchs
        Files.createDirectories(folder.resolve("temp/region"));
        Files.writeString(folder.resolve("temp/region/alt.mca"), "alt");
        WorldCopy.copy(source, folder.resolve("temp"), folder.resolve("ziel"), () -> false);
        assertArrayEquals(new byte[] {1, 2, 3}, Files.readAllBytes(folder.resolve("ziel/region/r.0.0.mca")));
        assertFalse(Files.exists(folder.resolve("ziel/region/alt.mca")));
        assertFalse(Files.exists(folder.resolve("ziel/data")));
        assertFalse(Files.exists(folder.resolve("temp")));
    }

    @Test
    void cancelledCopyNeverLooksFinished() throws Exception {
        Path source = map();
        assertThrows(CancellationException.class,
            () -> WorldCopy.copy(source, folder.resolve("temp"), folder.resolve("ziel"), () -> true));
        assertFalse(Files.exists(folder.resolve("ziel")));
    }

    @Test
    void saysHowMuchSpaceIsMissing() throws Exception {
        assertNull(WorldCopy.shortage(3, folder));
        assertTrue(WorldCopy.shortage(1L << 60, folder).contains("davon 1024 als Reserve"));
    }

    private Path map() throws Exception {
        Path source = folder.resolve("quelle");
        Files.createDirectories(source.resolve("region"));
        Files.createDirectories(source.resolve("data"));
        Files.write(source.resolve("region/r.0.0.mca"), new byte[] {1, 2, 3});
        Files.writeString(source.resolve("data/uid"), "id");
        return source;
    }
}
