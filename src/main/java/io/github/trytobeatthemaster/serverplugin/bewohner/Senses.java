package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Landmarks;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Scene;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Sights;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Spots;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deeds;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mood;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Needs;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Section;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Situation;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Where;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Villager;
import org.bukkit.entity.memory.MemoryKey;

/** Augen und Ohren: macht aus der Welt eine {@link Situation}. */
final class Senses {

    private static final double SNOW_TEMPERATURE = 0.15;
    private static final double HURT = 0.6;
    private static final List<Where> LANDMARKS = List.of(Where.FEUER, Where.FELD, Where.UFER, Where.AUSSICHT, Where.WEIHNACHTEN,
        Where.SCHNEE);
    private static final double WORKPLACE = 2.6;
    private static final double EARSHOT = 32;
    private static final int STROLL_MIN = 8;
    private static final int STROLL_MAX = 20;

    private final VillageClock clock;
    private final Landmarks landmarks;
    private final Scene scene;
    /** Server-Tick des letzten Wetterwechsels */
    private long weatherAt;

    Senses(VillageClock clock, Landmarks landmarks, Scene scene) {
        this.clock = clock;
        this.landmarks = landmarks;
        this.scene = scene;
    }

    void weatherChanged(long now) {
        weatherAt = now;
    }

    Situation look(Resident resident, Collection<Resident> others, long now) {
        Villager villager = resident.villager();
        Location spot = villager.getLocation();
        World world = spot.getWorld();
        Point here = Spots.point(spot);
        int time = (int) world.getTime();
        Location job = near(villager, MemoryKey.JOB_SITE);
        boolean employed = job != null && villager.isAdult();
        boolean working = employed && Section.workTime(time);
        List<Situation.Neighbor> neighbors = new ArrayList<>();
        for (Resident other : others) {
            if (other != resident && other.alive()) {
                double distance = other.villager().getLocation().distance(spot);
                if (distance <= EARSHOT) {
                    boolean busy = other.villager().getMemory(MemoryKey.JOB_SITE) != null && Section.workTime(time);
                    neighbors.add(new Situation.Neighbor(other.mind().id(), other.mind().adult(),
                        !other.held && other.sociable(now, busy), poorly(other), Spots.point(other.villager().getLocation()), distance));
                }
            }
        }
        return new Situation(now, clock.time(), time, (int) (world.getFullTime() / VillageClock.DAY), here, world.hasStorm(),
            cold(spot), world.isThundering(), now - weatherAt, Spots.openSky(spot), employed,
            job != null && job.toCenterLocation().distance(spot) <= WORKPLACE, employed && time >= Section.WORK_START && time < Section.WORK_END && soldOut(villager), resident.near,
            spots(resident, here, job, now), neighbors);
    }

    private Map<Where, Point> spots(Resident resident, Point here, Location job, long now) {
        Map<Where, Point> spots = new EnumMap<>(Where.class);
        spots.put(Where.HIER, here);
        Location bed = near(resident.villager(), MemoryKey.HOME);
        if (bed != null && bed.isChunkLoaded() && !Spots.point(bed).equals(resident.homeOf)) {
            resident.homeOf = Spots.point(bed);
            resident.door = Spots.door(bed);
        }
        if (bed != null) {
            spots.put(Where.ZUHAUSE, Spots.point(bed));
        }
        if (bed != null && resident.door != null) {
            spots.put(Where.EIGENE_TUER, resident.door);
            if (scene.ornaments().wanted(resident.village(), resident.door)) {
                spots.put(Where.SCHMUCKPLATZ, resident.door);
            }
        }
        if (job != null) {
            spots.put(Where.ARBEIT, Spots.point(job));
        }
        Location bell = near(resident.villager(), MemoryKey.MEETING_POINT);
        if (bell != null) {
            spots.put(Where.GLOCKE, Spots.point(bell));
        }
        if (resident.mind().favourite() == null) {
            resident.mind().favour(discover(bell != null ? bell : resident.villager().getLocation()));
        }
        if (resident.mind().favourite() != null) {
            spots.put(Where.LIEBLINGSPLATZ, resident.mind().favourite());
        }
        Location middle = bell != null ? bell : resident.villager().getLocation();
        for (Where where : LANDMARKS) {
            if (Deeds.anyAt(where, resident.mind())) {
                put(spots, where, landmarks.nearest(resident.village(), where, resident.villager().getLocation(), middle, now,
                    point -> resident.will().blocked(point, now)));
            }
        }
        Point snow = spots.get(Where.SCHNEE);
        if (snow != null && scene.ornaments().snowmanWanted(resident.village(), resident.villager().getWorld(), snow)) {
            spots.put(Where.SCHNEEMANN, snow);
        }
        beings(resident, spots);
        danger(resident, here, spots, now);
        return spots;
    }

    /** Wer oder was sich bewegt, gilt nur für diesen Augenblick. */
    private static void beings(Resident resident, Map<Where, Point> spots) {
        Villager villager = resident.villager();
        if (Deeds.anyAt(Where.WEIDE, resident.mind())) {
            put(spots, Where.WEIDE, at(Sights.animal(villager)));
        }
        if (Deeds.anyAt(Where.GOLEM, resident.mind())) {
            put(spots, Where.GOLEM, at(Sights.crackedGolem(villager)));
        }
        if (!resident.mind().adult()) {
            put(spots, Where.BESUCH, at(Sights.visitor(resident)));
            put(spots, Where.KEKS, at(Sights.cookie(resident)));
        }
    }

    private void danger(Resident resident, Point here, Map<Where, Point> spots, long now) {
        if (resident.alarmed(now)) {
            spots.put(Where.GEFAHR, here);
            Resident child = resident.mind().adult() ? scene.company().childInDanger(resident) : null;
            if (child != null) {
                spots.put(Where.KIND_IN_GEFAHR, Spots.point(child.villager().getLocation()));
            }
        } else if (resident.relieved(now)) {
            spots.put(Where.ENTWARNUNG, here);
        }
    }

    private static Point at(Optional<? extends Entity> being) {
        return being.map(entity -> Spots.point(entity.getLocation())).orElse(null);
    }

    private static void put(Map<Where, Point> spots, Where where, Point point) {
        if (point != null) {
            spots.put(where, point);
        }
    }

    private boolean poorly(Resident resident) {
        return Sights.health(resident.villager()) < HURT || resident.mind().mood(clock.time()) == Mood.BEDRUECKT;
    }

    /** Ein Versuch, einen schönen Platz im Freien zu finden, null wenn es diesmal nichts wurde. */
    private static Point discover(Location around) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double angle = random.nextDouble(2 * Math.PI);
        double distance = random.nextDouble(STROLL_MIN, STROLL_MAX);
        Location spot = Stage.ground(around, around.getX() + Math.cos(angle) * distance,
            around.getZ() + Math.sin(angle) * distance, 4);
        return spot != null && Spots.openSky(spot) ? Spots.point(spot) : null;
    }

    /** Der nächste Gegner in Sicht, null wenn keiner da ist. */
    static LivingEntity threat(Villager villager, double radius) {
        Location here = villager.getLocation();
        return villager.getWorld().getNearbyLivingEntities(here, radius, 6, Senses::dangerous)
            .stream().filter(villager::hasLineOfSight)
            .min(Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(here))).orElse(null);
    }

    /** Gehaltene Zombies von Eisenfarmen tun niemandem etwas. */
    private static boolean dangerous(LivingEntity entity) {
        return entity instanceof Enemy && !entity.isDead() && !(entity instanceof Mob mob && (!mob.hasAI() || !mob.isAware()))
            && !(entity.getVehicle() instanceof Boat || entity.getVehicle() instanceof Minecart);
    }

    static boolean enemyAt(Location spot) {
        return !spot.getWorld().getNearbyLivingEntities(spot, 7, 4, Senses::dangerous).isEmpty();
    }

    /** Nur Orte in derselben Welt. */
    static Location near(Villager villager, MemoryKey<Location> key) {
        Location spot = villager.getMemory(key);
        return spot != null && spot.getWorld() == villager.getWorld() ? spot : null;
    }

    /** Dann muss er an den Arbeitsplatz und auffüllen. */
    private static boolean soldOut(Villager villager) {
        return villager.getRecipes().stream().anyMatch(recipe -> recipe.getUses() >= recipe.getMaxUses());
    }

    static boolean cold(Location spot) {
        return spot.getWorld().getTemperature(spot.getBlockX(), spot.getBlockY(), spot.getBlockZ()) < SNOW_TEMPERATURE;
    }

    static Needs.Lodging lodging(Villager villager) {
        if (villager.isSleeping()) {
            return Needs.Lodging.ASLEEP;
        }
        if (Section.dark((int) villager.getWorld().getTime()) && villager.getMemory(MemoryKey.HOME) == null) {
            return Needs.Lodging.DOZING;
        }
        Location spot = villager.getLocation();
        if (!Spots.openSky(spot)) {
            return Needs.Lodging.INDOORS;
        }
        World world = spot.getWorld();
        return world.getTime() > 12_000 || world.hasStorm() && cold(spot) ? Needs.Lodging.COLD : Needs.Lodging.OUTDOORS;
    }
}
