package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Director;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.memory.MemoryKey;

/**
 * Wer gerade mit einem Spieler unterwegs ist. Kommt Handel, Schlaf oder Gefahr dazwischen, geht es danach weiter. Ein
 * Neuladen überstehen Begleitungen nicht, eine Bitte dazu bleibt aber offen.
 */
final class Company {

    /** So weit traut sich niemand von zu Hause weg. */
    private static final double FAR_FROM_HOME = 96;
    private static final double LOST = 24;
    private static final double SIDE = 3;
    private static final double GUIDE_LIMIT = 10;
    private static final double ARRIVED = 6;
    private static final int WAIT_TICKS = 60 * 20;
    private static final int ARRIVAL_TICKS = 5 * 20;
    private static final int CHATTER_TICKS = 50 * 20;
    static final int BEDTIME = 11_500;

    /** Eine Begleitung. */
    private final class Trip implements Body.Act {
        final Resident resident;
        final UUID player;
        /** Wohin, null für einfach mitkommen */
        final Supplier<Location> goal;
        /** Er kennt den Weg und geht vor. Sonst läuft er hinterher, bis das Ziel nah ist */
        final boolean leads;
        final Runnable arrived;
        final Location home;
        long waitSince = -1;
        long idleSince = -1;
        long thereSince = -1;
        long nextLine = Kit.tick() + CHATTER_TICKS;

        Trip(Resident resident, UUID player, Supplier<Location> goal, boolean leads, Runnable arrived) {
            this.resident = resident;
            this.player = player;
            this.goal = goal;
            this.leads = leads;
            this.arrived = arrived;
            Location bed = resident.villager().getMemory(MemoryKey.HOME);
            home = bed != null && bed.getWorld() == resident.villager().getWorld() ? bed : resident.villager().getLocation();
        }

        @Override
        public Body.Status tick() {
            Stagehand hand = resident.hand();
            long now = Kit.tick();
            Player guest = kit.playing(player);
            double distance = guest == null ? Double.POSITIVE_INFINITY : Kit.distance(resident, guest);
            if (distance > LOST) {
                hand.stand();
                hand.look(null);
                if (waitSince < 0) {
                    waitSince = now;
                    kit.loud(resident, "begleiten.warten", null);
                }
                return now - waitSince > WAIT_TICKS ? end("begleiten.heim") : Body.Status.RUNNING;
            }
            waitSince = -1;
            hand.lookAt(guest);
            if (resident.villager().getWorld().getTime() >= BEDTIME) {
                return end("begleiten.spät");
            }
            Location target = goal == null ? null : goal.get();
            if (goal == null && Director.flatDistance(resident.villager().getLocation(), home) > FAR_FROM_HOME) {
                return end("begleiten.weit");
            }
            if (target != null && target.getWorld() == resident.villager().getWorld()
                && target.distance(resident.villager().getLocation()) <= ARRIVED && distance <= ARRIVED + 2) {
                hand.stand();
                thereSince = thereSince < 0 ? now : thereSince;
                if (now - thereSince >= (leads ? ARRIVAL_TICKS : 20)) {
                    arrived.run();
                    return Body.Status.DONE;
                }
                return Body.Status.RUNNING;
            }
            thereSince = -1;
            if (now >= nextLine) {
                nextLine = now + CHATTER_TICKS;
                kit.murmur(resident, "begleiten.unterwegs", guest);
            }
            if (leads && target != null) {
                if (distance > GUIDE_LIMIT) {
                    hand.stand();
                } else {
                    walk(hand, target, 2);
                }
            } else {
                walk(hand, guest.getLocation(), SIDE);
            }
            return Body.Status.RUNNING;
        }

        /** Wer springt oder klettert, ist kurz nicht erreichbar. Dann wartet er und versucht es gleich noch einmal. */
        private void walk(Stagehand hand, Location to, double near) {
            boolean behind = to.distance(resident.villager().getLocation()) > 2 * SIDE && !leads;
            switch (hand.walk(to, near, behind ? Stagehand.HURRY : Stagehand.STROLL)) {
                case STUCK, UNREACHABLE -> hand.stand();
                default -> { }
            }
        }

        private Body.Status end(String line) {
            kit.loud(resident, line, kit.playing(player));
            return Body.Status.DONE;
        }
    }

    private final Kit kit;
    private final Map<UUID, Trip> trips = new LinkedHashMap<>();

    Company(Kit kit) {
        this.kit = kit;
    }

    /** Kommt einfach mit. */
    boolean follow(Resident resident, Player player) {
        return start(new Trip(resident, player.getUniqueId(), null, false, () -> { }));
    }

    /** Geht vor zu einem Ziel und wartet auf den Spieler. */
    boolean guide(Resident resident, Player player, Location goal, Runnable arrived) {
        return start(new Trip(resident, player.getUniqueId(), () -> goal, true, arrived));
    }

    /** Läuft hinterher, bis er bei jemandem ist. */
    boolean bring(Resident resident, Player player, Supplier<Location> to, Runnable arrived) {
        return start(new Trip(resident, player.getUniqueId(), to, false, arrived));
    }

    private boolean start(Trip trip) {
        UUID id = trip.resident.mind().id();
        // Vorher eintragen, sonst hält das Ende der alten Begleitung die neue für unterbrochen
        trips.put(id, trip);
        if (!take(trip)) {
            trips.remove(id, trip);
            return false;
        }
        return true;
    }

    private boolean take(Trip trip) {
        return kit.residents().take(trip.resident, Priority.BEGLEITUNG, trip, reason -> {
            if (reason == null) {
                trips.remove(trip.resident.mind().id(), trip);
            } else {
                trip.idleSince = Kit.tick();
            }
        });
    }

    Optional<UUID> guest(Resident resident) {
        return Optional.ofNullable(trips.get(resident.mind().id())).map(trip -> trip.player);
    }

    void stop(Resident resident) {
        Trip trip = trips.remove(resident.mind().id());
        if (trip != null) {
            kit.residents().dismiss(resident, trip, Reason.CANCELLED);
        }
    }

    /** Jede Sekunde: Wer unterbrochen wurde, macht weiter, sobald es geht. */
    void tick() {
        for (Trip trip : List.copyOf(trips.values())) {
            if (!trip.resident.alive()) {
                trips.values().remove(trip);
            } else if (trip.idleSince >= 0) {
                if (Kit.tick() - trip.idleSince > WAIT_TICKS) {
                    trips.values().remove(trip);
                } else if (take(trip)) {
                    trip.idleSince = -1;
                }
            }
        }
    }
}
