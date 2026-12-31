package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.TestActors;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import java.util.List;
import java.util.UUID;

/** Vier Arten, wie Freunde spielen. */
enum Player {
    /** baut am eigenen Haus */
    ABWESEND,
    GELEGENTLICH,
    GROSSZUEGIG,
    /** zieht Pflöcke, haut zu, klaut Betten */
    STOEREND;

    private static final Actor TOM = TestActors.named("Tom");
    private static final Actor MIA = TestActors.named("Mia");

    void act(World world) {
        for (Settlement place : world.realm.state().places()) {
            Luck luck = new Luck(place.uuid(), world.day);
            Hands hands = new Hands(world.realm, world.day);
            switch (this) {
                case ABWESEND -> { }
                case GELEGENTLICH -> {
                    if (luck.chance("hilft", 0.12)) {
                        help(hands, world, place, luck, 4);
                    }
                }
                case GROSSZUEGIG -> help(hands, world, place, luck, 12);
                case STOEREND -> annoy(hands, world, place, luck);
            }
        }
    }

    private static void help(Hands hands, World world, Settlement place, Luck luck, int loads) {
        Actor player = luck.chance("wer", 0.5) ? TOM : MIA;
        for (Good good : Cost.GOODS) {
            hands.donate(place.id(), player, good, loads);
        }
        if (luck.chance("name", 0.05)) {
            hands.name(place.id(), player, "Zum warmen Socken");
        }
        hands.build(place.id(), player, loads / 4);
        hands.avert(place.id(), player);
        hands.wish(place.id(), player, luck.pick("wunsch", List.of(Lack.values())));
        for (Feud feud : List.copyOf(place.feuds)) {
            hands.mediate(place.id(), player, feud.one(), feud.other(), world.folk);
        }
        for (Citizen citizen : place.citizens()) {
            hands.comfort(place.id(), player, citizen.id());
        }
        if (!place.agenda.isEmpty()) {
            hands.word(place.id(), player, citizen(place, luck).id(), Standing.BEFREUNDET);
        }
    }

    private static void annoy(Hands hands, World world, Settlement place, Luck luck) {
        hands.pullPegs(place.id(), TOM);
        hands.wish(place.id(), TOM, Lack.LANGEWEILE);
        List<UUID> people = place.citizens().stream().map(Citizen::id).toList();
        if (luck.chance("haut", 0.15) && !people.isEmpty()) {
            world.folk.hit(luck.pick("wen", people), TOM, people);
        }
        if (luck.chance("bett", 0.04) && !place.buildings().isEmpty()) {
            luck.pick("haus", place.buildings()).shutUntil = world.day + 2;
        }
        if (luck.chance("mord", 0.006) && people.size() > 1) {
            world.lose(place, luck.pick("wen", people));
        }
        if (luck.chance("abriss", 0.004)) {
            List<Integer> standing = place.buildings().stream().map(Building::number).toList();
            int gone = luck.pick("abriss", standing);
            world.realm.reconcile(place.id(), place.citizens().stream().map(Citizen::id).toList(),
                standing.stream().filter(number -> number != gone).toList(), world.day);
        }
    }

    private static Citizen citizen(Settlement place, Luck luck) {
        return luck.pick("gutes wort", List.copyOf(place.citizens()));
    }
}
