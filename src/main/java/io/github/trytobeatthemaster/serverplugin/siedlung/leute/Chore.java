package io.github.trytobeatthemaster.serverplugin.siedlung.leute;

import io.github.trytobeatthemaster.serverplugin.auftrag.Action;
import io.github.trytobeatthemaster.serverplugin.auftrag.Spot;
import io.github.trytobeatthemaster.serverplugin.auftrag.Step;
import io.github.trytobeatthemaster.serverplugin.auftrag.Target;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Job;
import java.util.ArrayList;
import java.util.List;

/**
 * Was jemand bei seiner Aufgabe sichtbar tut. Den Ertrag hat die Rechnung am Morgen schon verbucht.
 *
 * @param good  Kennung für {@link Action.Collect} und {@link Action.Bring}
 * @param tool  damit arbeitet er
 * @param load  das trägt er
 * @param sound Klang bei der Arbeit
 */
record Chore(String good, String tool, String load, String sound) {

    /** Einmal quer durch ein Städtchen */
    private static final int WALK_SECONDS = 240;

    private static final List<Chore> ALL = List.of(
        new Chore("nahrung", "wooden_hoe", "wheat", "item.hoe.till"),
        new Chore("fisch", "fishing_rod", "cod", "entity.fishing_bobber.splash"),
        new Chore("wolle", "shears", "white_wool", "entity.sheep.shear"),
        new Chore("holz", "stone_axe", "spruce_log", "block.wood.hit"),
        new Chore("stein", "stone_pickaxe", "cobblestone", "block.stone.hit"),
        new Chore("metall", "iron_pickaxe", "raw_iron", "block.stone.hit"),
        new Chore("brot", "bread", "bread", "block.smoker.smoke"),
        new Chore("werkzeug", "iron_ingot", "iron_pickaxe", "block.anvil.use"),
        new Chore("ware", "paper", "bundle", "entity.villager.work_cartographer"),
        new Chore("handwerk", "string", "barrel", "entity.villager.work_leatherworker"));

    static Chore of(String good) {
        return ALL.stream().filter(chore -> chore.good.equals(good)).findFirst().orElse(null);
    }

    static Chore of(Job job) {
        return of(switch (job) {
            case BAUER -> "nahrung";
            case FISCHER -> "fisch";
            case HIRTE -> "wolle";
            case HOLZ -> "holz";
            case STEIN -> "stein";
            case METALL -> "metall";
            case BAECKER -> "brot";
            case SCHMIED -> "werkzeug";
            case HAENDLER -> "ware";
            case HANDWERK -> "handwerk";
        });
    }

    boolean gathers() {
        return switch (good) {
            case "holz", "stein", "metall", "wolle", "nahrung", "fisch" -> true;
            default -> false;
        };
    }

    /** Einmal arbeiten und das Ergebnis ins Lager tragen. */
    List<Step> steps(Spot work, Spot depot) {
        return List.of(Step.of(new Action.Collect(good, 1, new Target.Place("Arbeit", work))),
            new Step(new Action.Bring(good, 1, new Target.Place("Lager", depot)), null, WALK_SECONDS, Step.Otherwise.GIVE_UP));
    }

    /**
     * Auf der Baustelle.
     *
     * @param hands Es gibt Hände, die wirklich Blöcke setzen. Sonst sieht es nur nach Arbeit aus
     */
    static List<Step> building(String site, Spot place, boolean hands, int seconds) {
        if (hands) {
            return List.of(new Step(new Action.Build(site), null, seconds, Step.Otherwise.GIVE_UP));
        }
        List<Step> steps = new ArrayList<>();
        steps.add(new Step(new Action.Go(new Target.Place("Baustelle", place), Action.Pace.NORMAL), null, WALK_SECONDS,
            Step.Otherwise.GIVE_UP));
        steps.add(Step.of(new Action.Show("iron_axe")));
        for (int i = 0; i < 4; i++) {
            steps.add(Step.of(new Action.Gesticulate(Action.Gesture.WORK)));
        }
        return steps;
    }
}
