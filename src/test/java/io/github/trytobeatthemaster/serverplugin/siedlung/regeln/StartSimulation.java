package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;

/** Lässt den Startort in vielen Welten 30 Abende wachsen. Aufruf: {@code <Welten> [Ordner oder -] [Nummer] [Welt mit Chronik]}. */
public final class StartSimulation {

    private StartSimulation() {
    }

    record Setting(String title, Player player, Start start) {
    }

    static final List<Setting> SETTINGS = List.of(
        new Setting("allein, ohne Vorhaben, Spieler abwesend", Player.ABWESEND, new Start(true, false)),
        new Setting("allein, mit Vorhaben, Spieler abwesend", Player.ABWESEND, new Start(true, true)),
        new Setting("allein, ohne Vorhaben, Spieler helfen", Player.GROSSZUEGIG, new Start(true, false)),
        new Setting("allein, mit Vorhaben, Spieler helfen", Player.GROSSZUEGIG, new Start(true, true)),
        new Setting("allein, ohne Vorhaben, Spieler stören", Player.STOEREND, new Start(true, false)),
        new Setting("allein, mit Vorhaben, Spieler stören", Player.STOEREND, new Start(true, true)),
        new Setting("mit vier Nachbarn, ohne Vorhaben, Spieler abwesend", Player.ABWESEND, new Start(false, false)),
        new Setting("mit vier Nachbarn, mit Vorhaben, Spieler gelegentlich", Player.GELEGENTLICH, new Start(false, true)));

    static StartReport many(Setting setting, int worlds, Path folder) {
        StartReport report = new StartReport();
        IntStream.range(0, worlds).parallel().forEach(seed -> {
            World world = new World(80_000 + seed, setting.player(), setting.start());
            StartGauge gauge = new StartGauge(world);
            Journal journal = new Journal(world, setting.title());
            for (int day = 0; day < StartGauge.EVENINGS * Numbers.EVENING; day++) {
                List<Change> changes = world.step(Nudges.NONE);
                gauge.day(changes);
                journal.day(changes);
            }
            report.add(gauge);
            if (folder != null && seed < 6) {
                SettlementSimulation.write(folder.resolve("start-" + SETTINGS.indexOf(setting) + "-" + seed + ".md"), journal.text());
            }
        });
        return report;
    }

    public static void main(String[] args) {
        int worlds = args.length > 0 ? Integer.parseInt(args[0]) : 40;
        Path folder = args.length > 1 && !args[1].equals("-") ? Path.of(args[1]) : null;
        for (int i = 0; i < SETTINGS.size(); i++) {
            if (args.length < 3 || Integer.parseInt(args[2]) == i) {
                System.out.println(many(SETTINGS.get(i), worlds, folder).table(SETTINGS.get(i).title()));
            }
        }
    }
}
