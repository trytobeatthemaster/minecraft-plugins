package io.github.trytobeatthemaster.serverplugin.siedlung.leute;

import io.github.trytobeatthemaster.serverplugin.auftrag.Action;
import io.github.trytobeatthemaster.serverplugin.auftrag.Assignment;
import io.github.trytobeatthemaster.serverplugin.auftrag.Crew;
import io.github.trytobeatthemaster.serverplugin.auftrag.Rank;
import io.github.trytobeatthemaster.serverplugin.auftrag.Step;
import io.github.trytobeatthemaster.serverplugin.auftrag.Target;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.Residents;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Spots;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import io.github.trytobeatthemaster.serverplugin.siedlung.Ledger;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.Works;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Building;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Citizen;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Craft;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Realm;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataType;

/**
 * Gibt jedem Bürger einen Villager. Neue kommen mit dem Boot, wenn jemand im Ort ist, sonst sind sie irgendwann einfach da. Niemand
 * taucht vor den Augen eines Spielers auf. Wer nach einem Absturz fehlt, kommt als dieselbe Person noch einmal an.
 */
final class Arrivals {

    private static final List<String> GREETINGS = List.of("Guten Tag! Ist hier noch ein Bett frei?", "Endlich wieder fester Boden.",
        "So, da wären wir. Schön habt ihr es hier.", "Ist das kalt auf dem Wasser! Wo geht es zur Stube?",
        "Man hat mir gesagt, hier wird gebaut. Ich kann anpacken.");
    /** Tagsüber legen Boote an */
    private static final int FIRST_BOAT = 500;
    private static final int LAST_BOAT = 10_500;
    private static final int MOST_AT_ONCE = 3;
    private static final int JETTY_SEARCH = 14;
    /** So lange muss die Gegend geladen sein, bis jemand als vermisst gilt, in Sekunden */
    private static final int MISSING = 30;
    private static final int TOWN_CHUNKS = 4;
    private static final int BOAT_SECONDS = 240;
    /** So viele Sekunden warten Neue darauf, dass niemand hinsieht, danach kommen sie zu Fuß */
    private static final int PATIENCE = 60;
    private static final int EDGE = 32;
    private static final int WAYS_IN = 12;
    private static final double BOAT_WIDTH = 3;
    private static final double MOVED = 8;
    private static final int GREET_SECONDS = 180;

    private record Jetty(Location water, Location land) {
    }

    /** Gerade ausgestiegen. Der Erste sagt etwas */
    private record Fresh(UUID id, boolean speaks) {
    }

    private final Residents residents;
    private final Works works;
    private final Realm realm;
    private final NamespacedKey boatKey;
    private final Logger logger;
    private final Map<UUID, Integer> missing = new HashMap<>();
    /** Je Ort, wie lange schon jemand auf seine Ankunft wartet */
    private final Map<String, Integer> waited = new HashMap<>();
    private final List<Fresh> fresh = new ArrayList<>();
    private final Map<Entity, Integer> boats = new HashMap<>();
    private int lastId;

    Arrivals(Residents residents, Works works, Realm realm, NamespacedKey boatKey, Logger logger) {
        this.residents = residents;
        this.works = works;
        this.realm = realm;
        this.boatKey = boatKey;
        this.logger = logger;
    }

    /** Jede Sekunde. @return es hat sich etwas geändert, das auf die Platte gehört */
    boolean tick(Township town, int dayTime) {
        Location bell = town.bell();
        boolean changed = false;
        List<Citizen> waiting = new ArrayList<>();
        for (Citizen citizen : town.settlement().citizens()) {
            UUID id = citizen.id();
            if (residents.minds().get(id) == null) {
                // Gestorben, der Ort merkt es beim nächsten Rechnen
                continue;
            }
            Resident resident = residents.of(id).orElse(null);
            if (resident != null) {
                missing.remove(id);
                changed |= seen(town.page(), id, resident.villager().getLocation());
                Callings.dress(citizen, resident);
            } else if (!town.page().bodies.containsKey(id)) {
                if (!residents.stands(id)) {
                    waiting.add(citizen);
                }
            } else if (bell != null) {
                changed |= lost(town, id);
            }
        }
        town.page().bodies.keySet().removeIf(id -> town.settlement().citizen(id).isEmpty());
        town.page().sick.removeIf(id -> residents.of(id).isPresent() || town.settlement().citizen(id).isEmpty());
        if (bell != null && !waiting.isEmpty()) {
            changed |= land(town, waiting.subList(0, Math.min(MOST_AT_ONCE, waiting.size())), bell, dayTime);
        }
        greet(bell);
        sail();
        return changed;
    }

    /** Ein paar Schritte sind keine Neuigkeit, sonst schriebe man ständig. */
    private static boolean seen(Ledger.Page page, UUID id, Location here) {
        Point now = Spots.point(here);
        Point last = page.bodies.get(id);
        if (last != null && last.distance(now) < MOVED) {
            return false;
        }
        page.bodies.put(id, now);
        return last == null;
    }

    /** Fehlt jemand wirklich oder ist er nur nicht geladen? */
    private boolean lost(Township town, UUID id) {
        if (town.page().sick.contains(id) || residents.stands(id) || !loaded(town, town.page().bodies.get(id))) {
            missing.remove(id);
            return false;
        }
        if (missing.merge(id, 1, Integer::sum) < MISSING) {
            return false;
        }
        missing.remove(id);
        logger.info(name(id) + " fehlt in " + town.town().name() + " und kommt noch einmal an");
        town.page().bodies.remove(id);
        return true;
    }

    private static boolean loaded(Township town, Point last) {
        World world = town.world();
        if (!entities(world, last.x() >> 4, last.z() >> 4)) {
            return false;
        }
        for (int x = -TOWN_CHUNKS; x <= TOWN_CHUNKS; x++) {
            for (int z = -TOWN_CHUNKS; z <= TOWN_CHUNKS; z++) {
                if (!entities(world, (town.town().x() >> 4) + x, (town.town().z() >> 4) + z)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean entities(World world, int x, int z) {
        if (!world.isChunkLoaded(x, z)) {
            return false;
        }
        Chunk chunk = world.getChunkAt(x, z);
        return chunk.isEntitiesLoaded();
    }

    // -------------------------------------------------------------- Ankommen

    private boolean land(Township town, List<Citizen> people, Location bell, int dayTime) {
        List<Player> guests = bell.getWorld().getPlayers().stream().filter(town::visitedBy).toList();
        boolean boat = !guests.isEmpty() && dayTime >= FIRST_BOAT && dayTime < LAST_BOAT;
        // Familien steigen zusammen aus, die von der Gründung waren immer schon da
        boolean settlers = people.stream().allMatch(citizen -> citizen.since() < town.settlement().founded());
        Jetty jetty = boat && !settlers ? jetty(town) : null;
        if (jetty != null) {
            if (Township.watched(jetty.water()) || Township.watched(jetty.land())) {
                // Wer den ganzen Tag am Steg angelt, soll niemanden aufhalten
                return waited.merge(town.id(), 1, Integer::sum) > PATIENCE && walkIn(town, people, bell);
            }
            waited.remove(town.id());
            sail(jetty);
            for (int i = 0; i < people.size(); i++) {
                spawn(town, people.get(i).id(), beside(jetty.land(), i));
                fresh.add(new Fresh(people.get(i).id(), i == 0));
            }
            return true;
        }
        boolean any = false;
        for (Citizen citizen : people) {
            Location place = home(town, citizen, bell);
            if (place != null && !Township.watched(place)) {
                spawn(town, citizen.id(), place);
                any = true;
            }
        }
        if (any) {
            waited.remove(town.id());
            return true;
        }
        return waited.merge(town.id(), 1, Integer::sum) > PATIENCE && walkIn(town, people, bell);
    }

    /** Zu Fuß vom Ortsrand her, dort, wo gerade niemand hinsieht. */
    private boolean walkIn(Township town, List<Citizen> people, Location bell) {
        for (int i = 0; i < WAYS_IN; i++) {
            double angle = 2 * Math.PI * Dice.roll(people.getFirst().id(), "weg", Bukkit.getCurrentTick() + i);
            double far = EDGE + i * 2;
            Location place = town.outdoors(bell.getX() + far * Math.cos(angle), bell.getZ() + far * Math.sin(angle));
            if (place == null || Math.abs(place.getY() - bell.getY()) > 12 || Township.watched(place)) {
                continue;
            }
            for (int one = 0; one < people.size(); one++) {
                spawn(town, people.get(one).id(), beside(place, one));
            }
            waited.remove(town.id());
            return true;
        }
        return false;
    }

    private static Location beside(Location land, int number) {
        Location place = Stage.ground(land, land.getX() + number % 2, land.getZ() + number / 2 + number % 2, 1);
        return place == null ? land : place;
    }

    /** Vor der eigenen Haustür, sonst irgendwo um die Glocke. */
    private Location home(Township town, Citizen citizen, Location bell) {
        Location door = citizen.home() == 0 ? null
            : works.rooms(town.town(), citizen.home()).map(Works.Rooms::door).filter(Location::isChunkLoaded).orElse(null);
        if (door != null) {
            return door;
        }
        double angle = Math.floorMod(citizen.id().hashCode() + missing.size(), 360) * Math.PI / 180;
        for (int i = 0; i < 6; i++) {
            Location place = town.outdoors(bell.getX() + (5 + i) * Math.cos(angle + i), bell.getZ() + (5 + i) * Math.sin(angle + i));
            if (place != null && Math.abs(place.getY() - bell.getY()) < 8) {
                return place;
            }
        }
        return null;
    }

    private void spawn(Township town, UUID id, Location place) {
        Mind mind = residents.minds().get(id);
        if (mind == null) {
            return;
        }
        place.getWorld().spawn(place, Villager.class, villager -> {
            residents.mark(villager, id);
            if (mind.adult()) {
                villager.setAdult();
            } else {
                villager.setBaby();
            }
            villager.setAgeLock(!mind.adult());
            villager.setProfession(Villager.Profession.NONE);
        });
        town.page().bodies.put(id, Spots.point(place));
    }

    // ------------------------------------------------------------------ Boot

    /** Wasser mit einem Ufer oder Steg daneben, null wenn nichts davon geladen ist. */
    private Jetty jetty(Township town) {
        for (Building building : town.settlement().buildings()) {
            Location middle = building.ruin() || realm.catalog().find(building.work()).filter(work -> work.craft() == Craft.STEG).isEmpty()
                ? null : middle(town, building);
            Jetty found = middle == null ? null : near(middle);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static Location middle(Township town, Building building) {
        World world = town.world();
        int x = town.town().worldX(building.x());
        int z = town.town().worldZ(building.z());
        return world.isChunkLoaded(x >> 4, z >> 4) ? world.getHighestBlockAt(x, z).getLocation() : null;
    }

    private static Jetty near(Location middle) {
        for (int ring = 0; ring <= JETTY_SEARCH; ring++) {
            for (int x = -ring; x <= ring; x++) {
                for (int z = -ring; z <= ring; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != ring || !middle.clone().add(x, 0, z).isChunkLoaded()) {
                        continue;
                    }
                    Block water = middle.getWorld().getHighestBlockAt(middle.getBlockX() + x, middle.getBlockZ() + z);
                    if (water.getType() != Material.WATER || !open(water)) {
                        continue;
                    }
                    Location surface = water.getLocation().add(0.5, 0.9, 0.5);
                    for (int[] side : new int[][] {{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
                        Location land = Stage.ground(surface, surface.getX() + side[0], surface.getZ() + side[1], 2);
                        if (land != null) {
                            return new Jetty(surface, land);
                        }
                    }
                }
            }
        }
        return null;
    }

    /** Ein Boot braucht anderthalb Blöcke Wasser. */
    private static boolean open(Block water) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                Block block = water.getRelative(x, 0, z);
                if (block.getType() != Material.WATER || !block.getRelative(0, 1, 0).isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }

    private void sail(Jetty jetty) {
        if (boats.keySet().stream().anyMatch(boat -> boat.isValid() && boat.getWorld().equals(jetty.water().getWorld())
            && boat.getLocation().distance(jetty.water()) < BOAT_WIDTH)) {
            // Am selben Steg liegt schon eins, die Neuen saßen mit darin
            return;
        }
        Boat boat = (Boat) jetty.water().getWorld().spawnEntity(jetty.water(), EntityType.SPRUCE_BOAT);
        boat.setPersistent(false);
        boat.setInvulnerable(true);
        boat.getPersistentDataContainer().set(boatKey, PersistentDataType.BOOLEAN, true);
        boats.put(boat, BOAT_SECONDS);
    }

    /** Das Boot legt ab, sobald niemand hinsieht. */
    private void sail() {
        for (Iterator<Map.Entry<Entity, Integer>> all = boats.entrySet().iterator(); all.hasNext(); ) {
            Map.Entry<Entity, Integer> boat = all.next();
            int left = boat.getValue() - 1;
            if (!boat.getKey().isValid()) {
                all.remove();
            } else if (left <= 0 && !Township.watched(boat.getKey().getLocation())) {
                boat.getKey().remove();
                all.remove();
            } else {
                boat.setValue(left);
            }
        }
    }

    boolean isBoat(Entity entity) {
        return entity.getPersistentDataContainer().has(boatKey);
    }

    // -------------------------------------------------------------- Begrüßen

    private void greet(Location bell) {
        for (Fresh arrival : List.copyOf(fresh)) {
            Resident resident = residents.of(arrival.id()).filter(Resident::alive).orElse(null);
            if (bell == null || resident == null) {
                continue;
            }
            fresh.remove(arrival);
            List<Step> steps = new ArrayList<>();
            if (arrival.speaks()) {
                steps.add(Step.of(new Action.Say(GREETINGS.get(Math.floorMod(arrival.id().hashCode(), GREETINGS.size())), null)));
            }
            steps.add(Step.of(new Action.Go(new Target.Place("Glocke", Duties.spot(bell)), Action.Pace.NORMAL)));
            steps.add(Step.of(new Action.Gesticulate(Action.Gesture.WAVE)));
            residents.performer(resident).accept(new Assignment("ankunft" + ++lastId, "siedlung", "kommt im Ort an", Rank.EVENT, "",
                false, GREET_SECONDS, steps), new Crew(), report -> { });
        }
    }

    // ---------------------------------------------------------------- Zombie

    void turned(Township town, UUID id) {
        if (!town.page().sick.contains(id)) {
            town.page().sick.add(id);
        }
    }

    private String name(UUID id) {
        Mind mind = residents.minds().get(id);
        return mind == null ? id.toString() : mind.name();
    }

    /** Boote bleiben nicht zurück. */
    void close() {
        boats.keySet().forEach(Entity::remove);
        boats.clear();
    }
}
