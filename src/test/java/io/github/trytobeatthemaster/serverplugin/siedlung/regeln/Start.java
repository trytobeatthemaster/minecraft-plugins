package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownDraft;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Der Anfang des Startorts: ein halb verlassener Hafen mit zwölf alten Bauten, sechs davon bewohnt, und drei Baustellen (ein Steg
 * und zwei Häuser).
 *
 * @param alone   ohne Nachbarn, so wie in der ersten Etappe der Karte
 * @param planned mit einem Entwurf, seinen Bauplätzen und seinem Gelände
 */
record Start(boolean alone, boolean planned) {

    static final TownDraft DRAFT = TownDraft.read(MapTerrain.resource("stadtentwurf.json"), MapTerrain.resource("zielplan.json"));
    private static final List<String> LIVED_IN = List.of("haus", "backhaus", "haus", "stube", "haus", "haus");
    private static final List<String[]> RUINS = List.of(new String[] {"lager", ""}, new String[] {"schmiede", ""},
        new String[] {"haus", "mit den blauen Läden"}, new String[] {"kapelle", ""}, new String[] {"haus", "mit dem krummen Dach"},
        new String[] {"werft", ""});

    void found(World world) {
        UUID uuid = new UUID(world.id.getMostSignificantBits(), world.id.getLeastSignificantBits() * 31);
        Founding.start(world.realm.state(), "start", uuid, "Beispielhafen", Nature.HAFEN,
            planned ? DRAFT.plan() : TownPlan.NONE, 0, world.folk::create, town -> {
                world.ground(town);
                if (planned) {
                    DRAFT.found(town, -World.PRELUDE, 0);
                } else {
                    scatter(world, town);
                }
            }, person -> world.folk.mind(person).name());
        if (!alone) {
            List<Nature> natures = new ArrayList<>(Nature.ALL);
            natures.remove(Nature.HAFEN);
            for (int i = 0; i < natures.size(); i++) {
                world.neighbor(natures.get(i), i + 1);
            }
        }
    }

    /** Ohne Plan stehen die alten Häuser irgendwo um die Glocke. */
    private static void scatter(World world, Settlement place) {
        int number = 0;
        for (String work : LIVED_IN) {
            Plot plot = world.spot(place, number++, 13);
            place.found(work, 1, plot.x(), plot.z(), -World.PRELUDE);
        }
        for (String[] ruin : RUINS) {
            Plot plot = world.spot(place, number++, ruin[0].equals("werft") ? 19 : 14);
            place.ruin(place.found(ruin[0], 1, plot.x(), plot.z(), -World.PRELUDE), ruin[1]);
        }
        int left = 0;
        for (String site : List.of("steg", "haus", "haus")) {
            left += 6;
            place.begin(site, world.spot(place, number++, 14), "", left, 0);
        }
    }
}
