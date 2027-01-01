package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Beziehungen zu Spielern und Bewohnern von -100 bis 100. Hat mit dem Ruf aus Vanilla nichts zu tun. */
public final class Bonds {

    private static final int MAX_PLAYERS = 20;
    private static final int MAX_RESIDENTS = 24;
    private static final int LONELY_DAYS = 5;

    /** Eine Beziehung, nur hier veränderbar. */
    public static final class Bond {
        private double value;
        private boolean player;
        private boolean family;
        /** War einmal befreundet, dann bleibt man bekannt */
        private boolean friend;
        private int contactDay;
        private int metDay = -1;
        /** Dorftag, an dem dieser Spieler zuletzt eine Kleinigkeit bekam */
        private int presentDay = -1;
        private boolean keepsake;
        private int limitDay = -1;
        private double[] today = new double[0];

        public double value() {
            return value;
        }

        public boolean player() {
            return player;
        }

        public boolean family() {
            return family;
        }
    }

    private Map<UUID, Bond> map = new HashMap<>();
    private int passedDay = -1;

    public double value(UUID id) {
        Bond bond = map.get(id);
        return bond == null ? 0 : bond.value;
    }

    public Standing standing(UUID id) {
        return Standing.of(value(id));
    }

    /** Ist ihm schon einmal begegnet oder hat von ihm gehört. */
    public boolean knows(UUID id) {
        return map.containsKey(id);
    }

    public boolean family(UUID id) {
        Bond bond = map.get(id);
        return bond != null && bond.family;
    }

    public Map<UUID, Bond> all() {
        return Map.copyOf(map);
    }

    /** Heute schon gegrüßt oder gesprochen. */
    public boolean metToday(UUID id, int day) {
        Bond bond = map.get(id);
        return bond != null && bond.metDay == day;
    }

    /** Hat an diesem Tag schon mit einem Bewohner geredet. */
    boolean metResident(int day) {
        return map.values().stream().anyMatch(bond -> !bond.player && bond.metDay == day);
    }

    void met(UUID id, int day) {
        Bond bond = bond(id, false);
        bond.metDay = day;
        bond.contactDay = day;
    }

    void greeted(UUID player, int day) {
        Bond bond = bond(player, true);
        bond.metDay = day;
        bond.contactDay = day;
    }

    /** Dorftag der letzten Kleinigkeit für diesen Spieler, -1 noch nie. */
    public int presentDay(UUID player) {
        Bond bond = map.get(player);
        return bond == null ? -1 : bond.presentDay;
    }

    /** Hat das einmalige Andenken schon bekommen. */
    public boolean hasKeepsake(UUID player) {
        Bond bond = map.get(player);
        return bond != null && bond.keepsake;
    }

    void presented(UUID player, int day, boolean keepsake) {
        Bond bond = bond(player, true);
        bond.presentDay = day;
        bond.keepsake |= keepsake;
    }

    void relate(UUID id, double value) {
        Bond bond = bond(id, false);
        bond.family = true;
        bond.friend = true;
        bond.value = Math.max(bond.value, value);
    }

    /** Kennt ihn schon so lange, dass es keinen Anlass mehr braucht. */
    void acquaint(UUID id, double value, int day) {
        Bond bond = bond(id, false);
        bond.friend |= value >= Standing.BEFREUNDET.from();
        bond.value = Math.clamp(value, -100, 100);
        bond.contactDay = day;
    }

    /** Hält die Tagesgrenze des Grundes ein. false, wenn sie schon erreicht war. */
    boolean change(UUID id, boolean player, double change, BondReason reason, int day) {
        Bond bond = bond(id, player);
        if (bond.limitDay != day || bond.today.length != BondReason.values().length) {
            bond.limitDay = day;
            bond.today = new double[BondReason.values().length];
        }
        double left = reason.perDay() - bond.today[reason.ordinal()];
        double applied = Math.clamp(change, -left, left);
        bond.today[reason.ordinal()] += Math.abs(applied);
        bond.value = Math.clamp(bond.value + applied, -100, 100);
        bond.friend |= bond.value >= Standing.BEFREUNDET.from();
        bond.contactDay = day;
        return applied != 0 || change == 0;
    }

    /** Einmal je Spieltag: Böses verzeiht man, ohne Kontakt lebt man sich langsam auseinander. */
    void pass(int day) {
        int days = passedDay < 0 ? 0 : day - passedDay;
        passedDay = day;
        if (days <= 0) {
            return;
        }
        for (Bond bond : map.values()) {
            if (bond.value < 0) {
                bond.value = Math.min(0, bond.value + 2 * days);
            } else if (bond.value > Standing.BEKANNT.from() && !bond.family && day - bond.contactDay > LONELY_DAYS) {
                double floor = bond.friend ? Standing.BEKANNT.from() : 0;
                bond.value = Math.max(floor, bond.value - Math.min(days, day - bond.contactDay - LONELY_DAYS));
            }
        }
    }

    private Bond bond(UUID id, boolean player) {
        Bond bond = map.get(id);
        if (bond == null) {
            if (map.values().stream().filter(other -> other.player == player).count() >= (player ? MAX_PLAYERS : MAX_RESIDENTS)) {
                map.entrySet().stream().filter(entry -> entry.getValue().player == player && !entry.getValue().family)
                    .min(Comparator.comparingDouble(entry -> Math.abs(entry.getValue().value)))
                    .map(Map.Entry::getKey).ifPresent(map::remove);
            }
            bond = new Bond();
            bond.player = player;
            map.put(id, bond);
        }
        return bond;
    }

    void repair() {
        map = map == null ? new HashMap<>() : new HashMap<>(map);
        map.values().removeIf(Objects::isNull);
        map.values().stream().filter(bond -> bond.today == null).forEach(bond -> bond.today = new double[0]);
    }
}
