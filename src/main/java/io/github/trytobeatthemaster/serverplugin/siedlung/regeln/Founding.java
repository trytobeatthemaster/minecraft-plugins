package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/** Der Anfang des Startorts: wer schon da wohnt, was im Lager liegt und wem welches Haus gehört. */
public final class Founding {

    /** So lange wohnen die Ersten schon dort */
    public static final int SETTLED = 30;
    private static final int ADULTS = 7;
    private static final int FEAST_DAY = 20;
    /** Die Hälfte kennt sich nur vom Sehen */
    private static final double STRANGERS = 0.55;
    private static final double CLOSEST = 30;

    private Founding() {
    }

    /**
     * @param people    macht eine Person, true für Erwachsene
     * @param buildings stellt hin, was am Anfang dasteht
     */
    public static Settlement start(State state, String id, UUID uuid, String name, Nature nature, TownPlan plan, int day,
                                   Function<Boolean, UUID> people, Consumer<Settlement> buildings, Function<UUID, String> names) {
        Settlement place = new Settlement(id, uuid, name, nature, day, FEAST_DAY);
        // Eine Stadtmauer passt nicht um diesen Ort
        place.awaken(plan, Set.of("mauer"));
        state.chosen = id;
        state.add(place);
        int children = 1 + (int) (Dice.roll(uuid, "kinder", 0) * 2);
        for (int i = 0; i < ADULTS + children; i++) {
            place.join(people.apply(i < ADULTS), day - SETTLED);
        }
        buildings.accept(place);
        // Die alte Uferstraße mit ihren Laternen. Beides zählt nicht als Haus
        for (String work : List.of("weg", "laternen", "weg", "laternen", "weg", "laternen")) {
            place.found(work, 1, 0, 0, day - SETTLED);
        }
        List<Citizen> owners = List.copyOf(place.citizens());
        int number = 0;
        for (Building building : place.buildings()) {
            if (building.work().equals("haus") && !building.ruin()) {
                building.name = "von " + names.apply(owners.get(number++ % owners.size()).id());
            }
        }
        stock(place, uuid);
        return place;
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

    /** So nah stehen sich zwei, die schon länger im selben Ort wohnen, ähnlich wie nach dreißig gerechneten Tagen. */
    public static double closeness(UUID one, UUID other) {
        double roll = Dice.roll(one, "bekannt" + other, 0);
        return roll < STRANGERS ? 0 : CLOSEST * Math.pow((roll - STRANGERS) / (1 - STRANGERS), 2);
    }
}
