package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.siedlung.Town;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** Wo die Unterlagen eines Orts liegen. */
record Archive(Path folder) {

    static Archive of(Town town) {
        return new Archive(town.folder().resolve("bau"));
    }

    Path deed(int building) {
        return folder.resolve(building + ".json");
    }

    /** Die Landschaft vor dem ersten Spatenstich, bleibt für immer. */
    Path before(int building) {
        return folder.resolve(building + ".gz");
    }

    Path drawing(int building, int stand) {
        return folder.resolve(building + "-" + stand + ".gz");
    }

    /** Eine Ruine, wie sie nach dem Herrichten aussieht. */
    Path whole(int building) {
        return folder.resolve(building + "-heil.gz");
    }

    List<Path> deeds() throws IOException {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(file -> file.getFileName().toString().matches("[0-9]{1,9}\\.json")).sorted().toList();
        }
    }
}
