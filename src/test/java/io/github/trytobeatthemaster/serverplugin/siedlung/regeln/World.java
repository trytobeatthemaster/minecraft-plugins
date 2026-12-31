package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Townsfolk;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Eine erfundene Welt mit drei bis sechs Orten. Gleicher Startwert, gleiche Welt. */
final class World implements Outside {

    static final int PRELUDE = 30;
    private static final Map<Nature, List<String>> NAMES = Map.of(
        Nature.HAFEN, List.of("Ankerwiek", "Kringelhafen"), Nature.BERG, List.of("Hohenklopf", "Rußbach"),
        Nature.WALD, List.of("Tannzapf", "Lichterholz"), Nature.BURG, List.of("Zinnfurt", "Krähenstein"),
        Nature.MARKT, List.of("Krümelau", "Dreiwegen"));

    final long seed;
    final UUID id;
    final Townsfolk folk;
    final Realm realm;
    final Player player;
    private final Map<String, Terrain> terrains = new LinkedHashMap<>();
    /** Dorftage seit Beginn, der Alltag vorher zählt nicht */
    int day;
    double visits = 0.4;
    /** null nach Würfeln, sonst fest */
    Boolean near;

    World(long seed, Player player) {
        this(seed, player, null);
    }

    /** @param start null für eine Welt ohne Startort */
    World(long seed, Player player, Start start) {
        this(seed, player, new State(), new Townsfolk.Memoir(), 0, Catalog.standard());
        if (start == null) {
            found();
        } else {
            start.found(this);
        }
        for (int before = 0; before < PRELUDE; before++) {
            folk.live(before, people(), false);
        }
    }

    World(long seed, Player player, State state, Townsfolk.Memoir memoir, int day, Catalog catalog) {
        this.seed = seed;
        this.player = player;
        this.day = day;
        id = new UUID(seed * 0x9E3779B97F4A7C15L, seed + 77);
        folk = new Townsfolk(id, memoir);
        realm = new Realm(state, catalog);
        for (Settlement place : state.places()) {
            terrains.put(place.id(), place.growth() == Growth.STARTORT ? awakened(place) : terrain(place.nature(), place.uuid()));
        }
    }

    private static Terrain awakened(Settlement place) {
        return place.plan().version() > 0 ? MapTerrain.PLANNED
            : new FakeTerrain(place.nature(), place.uuid().getLeastSignificantBits(), true);
    }

    /** Hier wohnt ab jetzt ein Spieler. */
    void claim(Settlement place, Terrain terrain) {
        terrains.put(place.id(), terrain);
    }

    /** Der Startort. Mit Entwurf steht er auf dem echten Gelände. */
    void add(Settlement place) {
        terrains.put(place.id(), awakened(place));
        realm.state().add(place);
    }

    /** Ein gewöhnlicher Nachbarort. */
    void neighbor(Nature nature, int number) {
        UUID uuid = new UUID(id.getMostSignificantBits() + number, id.getLeastSignificantBits() * 31 + number);
        Settlement place = new Settlement("ort" + number, uuid, NAMES.get(nature).getFirst(), nature, 0, 18 + number * 7 % 9);
        terrains.put(place.id(), terrain(nature, uuid));
        settle(place, nature);
        realm.state().add(place);
    }

    private FakeTerrain terrain(Nature nature, UUID place) {
        return new FakeTerrain(nature, place.getLeastSignificantBits(), Dice.roll(place, "schnee", 0)
            < (nature == Nature.BERG || nature == Nature.WALD ? 0.8 : 0.3));
    }

    private double roll(String purpose, long moment) {
        return Dice.roll(id, purpose, moment);
    }

    // --------------------------------------------------------------- Gründung

    private void found() {
        List<Nature> natures = new ArrayList<>(Nature.ALL);
        natures.sort(Comparator.comparingDouble(nature -> roll("lage" + nature.id(), 0)));
        int count = 3 + (int) (seed % 4);
        if (count == 6) {
            natures.add(natures.get((int) (roll("sechster", 0) * 5)));
        }
        Map<Nature, Integer> used = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            Nature nature = natures.get(i);
            int twin = used.merge(nature, 1, Integer::sum) - 1;
            String name = NAMES.get(nature).get(twin);
            UUID uuid = new UUID(id.getMostSignificantBits() + i, id.getLeastSignificantBits() * 31 + i);
            Settlement place = new Settlement("ort" + i, uuid, name, nature, 0, 18 + i * 7 % 9);
            terrains.put(place.id(), terrain(nature, uuid));
            settle(place, nature);
            realm.state().add(place);
        }
    }

    private void settle(Settlement place, Nature nature) {
        UUID uuid = place.uuid();
        int adults = 7 + (int) (Dice.roll(uuid, "erwachsene", 0) * 4);
        int children = 1 + (int) (Dice.roll(uuid, "kinder", 0) * 3);
        List<UUID> people = new ArrayList<>();
        for (int i = 0; i < adults + children; i++) {
            people.add(folk.create(i < adults));
        }
        people.forEach(person -> place.join(person, -PRELUDE));
        List<String> buildings = new ArrayList<>();
        for (int beds = 0; beds < adults + children; beds += 3) {
            buildings.add("haus");
        }
        buildings.addAll(switch (nature.id()) {
            case "hafen" -> List.of("steg", "steg", "feldhof", "holzplatz");
            case "berg" -> List.of("feldhof", "feldhof", "steinbruch", "stollen", "holzplatz");
            case "wald" -> List.of("feldhof", "feldhof", "holzplatz", "holzplatz", "schaeferei");
            case "burg" -> List.of("feldhof", "feldhof", "steinbruch", "schaeferei");
            default -> List.of("feldhof", "feldhof", "holzplatz", "schaeferei");
        });
        // Vorhandene Dörfer sind nie gleich: Mal steht schon ein Brunnen da, mal eine Schmiede
        for (String extra : List.of("brunnen", "schmiede", "backhaus", "lager", "laternen", "weg", "laternen")) {
            if (Dice.roll(uuid, "vorhanden" + extra, buildings.size()) < 0.3) {
                buildings.add(extra);
            }
        }
        for (int i = 0; i < buildings.size(); i++) {
            raise(place, buildings.get(i), i);
        }
        for (Good good : Good.values()) {
            double share = Dice.roll(uuid, "vorrat" + good, 0);
            int amount = switch (good) {
                case NAHRUNG -> (int) ((2 + 2 * share) * (adults + children));
                case HOLZ, STEIN -> 4 + (int) (12 * share);
                case WOLLE -> 1 + (int) (7 * share);
                case METALL -> (int) (5 * share);
                case WERKZEUG -> (int) (4 * share);
                case KEKSE -> (int) (8 * share);
                case BROT -> 0;
            };
            place.store().add(good, amount);
        }
    }

    private void raise(Settlement place, String work, int number) {
        // Zweite Stege und Felder sind ein Ausbau des ersten
        for (Building building : place.buildings()) {
            if (building.work().equals(work) && !work.equals("haus") && !work.equals("laternen")) {
                building.raise();
                return;
            }
        }
        Plot plot = spot(place, number, 13);
        Building building = place.found(work, 1, plot.x(), plot.z(), -PRELUDE);
        if (work.equals("haus") && plot.score() > 0) {
            building.name = "von " + folk.mind(place.citizens().stream().toList().get(number % place.heads()).id()).name();
        }
    }

    /** Ein freier Platz nah an der Glocke. */
    Plot spot(Settlement place, int number, int apart) {
        Terrain terrain = terrains.get(place.id());
        for (int i = 0; i < 200; i++) {
            double angle = 2 * Math.PI * Dice.roll(place.uuid(), "winkel" + number, i);
            double far = 12 + i / 4.0 + 10 * Dice.roll(place.uuid(), "abstand" + number, i);
            int x = (int) (Math.cos(angle) * far);
            int z = (int) (Math.sin(angle) * far);
            boolean free = place.buildings().stream().allMatch(building -> building.distance(x, z) > apart)
                && place.underway().stream().allMatch(begun -> begun.motion().plot() == null
                    || Math.hypot(begun.motion().plot().x() - x,
                        begun.motion().plot().z() - z) > apart);
            if (free && terrain.ground(x, z) != Terrain.Ground.WASSER && !terrain.closed(x, z)) {
                return new Plot(x, z, 1);
            }
        }
        return new Plot(14 + number, -14 - number, 0);
    }

    // --------------------------------------------------------------------- Tag

    List<List<UUID>> people() {
        return realm.state().places().stream().map(place -> place.citizens().stream().map(Citizen::id).toList()).toList();
    }

    List<Change> step(Nudges nudges) {
        folk.live(PRELUDE + day, people(), Season.at(day) == Season.FROST);
        for (Settlement place : realm.state().places()) {
            births(place);
        }
        player.act(this);
        List<Change> changes = realm.day(day, this, nudges);
        day++;
        return changes;
    }

    private void births(Settlement place) {
        long children = place.citizens().stream().filter(citizen -> !folk.mind(citizen.id()).adult()).count();
        int beds = place.buildings().stream().mapToInt(building -> realm.gives(place, building).beds()).sum();
        if (children < 3 && beds > place.heads() && Dice.roll(place.uuid(), "geburt", day) < 0.02) {
            UUID child = folk.born(place.citizens().stream().map(Citizen::id).toList(), day);
            if (child != null) {
                place.join(child, day);
            }
        }
    }

    /** Wer stirbt oder verschwindet, fehlt beim Abgleich. */
    void lose(Settlement place, UUID who) {
        List<UUID> living = new ArrayList<>(place.citizens().stream().map(Citizen::id).toList());
        folk.die(who, living);
        living.remove(who);
        realm.reconcile(place.id(), living, place.buildings().stream().map(Building::number).toList(), day);
    }

    @Override
    public boolean open() {
        return near != null || roll("offen", day) < 0.93;
    }

    @Override
    public boolean visited(String place) {
        return near != null ? near : Dice.roll(realm.find(place).uuid(), "besuch", day) < visits;
    }

    @Override
    public Set<String> players() {
        return Set.of("Tom", "Mia");
    }

    @Override
    public Terrain terrain(String place) {
        return terrains.get(place);
    }

    @Override
    public Folk folk() {
        return folk;
    }
}
