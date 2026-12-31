package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownDraft;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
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
    private static final int ADULTS = 7;
    private static final List<String> LIVED_IN = List.of("haus", "backhaus", "haus", "stube", "haus", "haus");
    private static final List<String[]> RUINS = List.of(new String[] {"lager", ""}, new String[] {"schmiede", ""},
        new String[] {"haus", "mit den blauen Läden"}, new String[] {"kapelle", ""}, new String[] {"haus", "mit dem krummen Dach"},
        new String[] {"werft", ""});

    void found(World world) {
        UUID uuid = new UUID(world.id.getMostSignificantBits(), world.id.getLeastSignificantBits() * 31);
        Settlement place = new Settlement("start", uuid, "Beispielhafen", Nature.HAFEN, 0, 20);
        place.awaken(planned ? DRAFT.plan() : TownPlan.NONE, Set.of("mauer"));
        world.realm.state().chosen = place.id();
        world.add(place);
        int children = 1 + (int) (Dice.roll(uuid, "kinder", 0) * 2);
        for (int i = 0; i < ADULTS + children; i++) {
            place.join(world.folk.create(i < ADULTS), -World.PRELUDE);
        }
        if (planned) {
            DRAFT.found(place, -World.PRELUDE, 0);
        } else {
            scatter(world, place);
        }
        name(world, place);
        stock(place, uuid);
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

    private static void name(World world, Settlement place) {
        // Die alte Uferstraße mit ihren Laternen. Beides zählt nicht als Haus
        for (String work : List.of("weg", "laternen", "weg", "laternen", "weg", "laternen")) {
            place.found(work, 1, 0, 0, -World.PRELUDE);
        }
        List<Citizen> people = List.copyOf(place.citizens());
        int number = 0;
        for (Building building : place.buildings()) {
            if (building.work().equals("haus") && !building.ruin()) {
                building.name = "von " + world.folk.mind(people.get(number++).id()).name();
            }
        }
    }

    private static void stock(Settlement place, UUID uuid) {
        for (Good good : Good.values()) {
            double share = Dice.roll(uuid, "vorrat" + good, 0);
            place.store().add(good, switch (good) {
                case NAHRUNG -> (int) ((4 + 2 * share) * place.heads());
                case HOLZ, STEIN -> 24 + (int) (8 * share);
                case WOLLE -> 3 + (int) (4 * share);
                case METALL -> 6 + (int) (3 * share);
                case WERKZEUG -> 1 + (int) (2 * share);
                case KEKSE -> 4;
                case BROT -> 0;
            });
        }
    }
}
