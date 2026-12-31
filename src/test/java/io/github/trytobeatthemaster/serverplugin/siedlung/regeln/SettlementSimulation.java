package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/**
 * Lässt viele Welten zehn Wochen laufen, misst mit und schreibt Chroniken.
 *
 * <p>Aufruf: {@code <Welten> <Ordner>}. Der Ordner bekommt je Lauf eine lesbare Chronik und die Tabelle messwerte.md.
 */
public final class SettlementSimulation {

    private SettlementSimulation() {
    }

    /** @param mode null heißt ohne KI */
    record Setting(String title, Player player, PretendMaster.Mode mode) {
    }

    static final List<Setting> SETTINGS = List.of(
        new Setting("ohne KI, Spieler abwesend", Player.ABWESEND, null),
        new Setting("ohne KI, Spieler gelegentlich", Player.GELEGENTLICH, null),
        new Setting("ohne KI, Spieler großzügig", Player.GROSSZUEGIG, null),
        new Setting("ohne KI, Spieler störend", Player.STOEREND, null),
        new Setting("Spielleitung vernünftig", Player.ABWESEND, PretendMaster.Mode.VERNUENFTIG),
        new Setting("Spielleitung fällt mitten im Lauf aus", Player.ABWESEND, PretendMaster.Mode.AUSFALL),
        new Setting("Spielleitung redet nur Unsinn", Player.ABWESEND, PretendMaster.Mode.UNSINN));

    /** Ein Lauf mit allem, was dabei herauskam. */
    record Run(World world, Gauge gauge, PretendMaster master, String journal) {
    }

    static Run run(long seed, Setting setting, int days) {
        World world = new World(seed, setting.player());
        PretendMaster master = setting.mode() == null ? null : new PretendMaster(world, setting.mode());
        Gauge gauge = new Gauge(world);
        Journal journal = new Journal(world, setting.title());
        for (int day = 0; day < days; day++) {
            List<Change> changes = world.step(master == null ? Nudges.NONE : master);
            if (master != null) {
                master.saw(changes);
            }
            gauge.day(changes);
            journal.day(changes);
        }
        gauge.end();
        return new Run(world, gauge, master, journal.text());
    }

    static Report many(Setting setting, int worlds, Path folder) {
        Report report = new Report();
        IntStream.range(0, worlds).parallel().forEach(seed -> {
            Run run = run(seed, setting, Gauge.DAYS);
            report.add(run.gauge(), run.world().realm.state());
            if (folder != null && seed < 12) {
                write(folder.resolve("chronik-" + String.format("%03d", seed) + "-" + plain(setting.title()) + ".md"), run.journal());
            }
        });
        return report;
    }

    private static String plain(String title) {
        return title.toLowerCase(Locale.GERMAN).replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
            .replaceAll("[^a-z]+", "-");
    }

    static void write(Path file, String text) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    public static void main(String[] args) {
        int worlds = args.length > 0 ? Integer.parseInt(args[0]) : 20;
        Path folder = args.length > 1 ? Path.of(args[1]) : null;
        int only = args.length > 2 ? Integer.parseInt(args[2]) : -1;
        List<String> tables = new ArrayList<>();
        for (int i = 0; i < SETTINGS.size(); i++) {
            if (only >= 0 && only != i) {
                continue;
            }
            long start = System.nanoTime();
            Report report = many(SETTINGS.get(i), worlds, folder);
            String table = report.table(SETTINGS.get(i).title());
            tables.add(table);
            System.out.println(table);
            List<String> never = Catalog.standard().all().stream().map(Work::id).filter(id -> !report.works().contains(id)).toList();
            List<String> untold = Strands.ALL.stream().map(Strand::id).filter(id -> !report.strands().contains(id)).toList();
            System.out.printf("Nie gebaut: %s, nie erzählt: %s, %.1f s%n%n", never, untold, (System.nanoTime() - start) / 1e9);
        }
        if (folder != null) {
            write(folder.resolve("messwerte.md"), "# Messwerte der Simulation\n\n" + String.join("\n", tables));
        }
    }
}
