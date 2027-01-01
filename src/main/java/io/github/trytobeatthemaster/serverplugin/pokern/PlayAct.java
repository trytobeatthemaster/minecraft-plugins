package io.github.trytobeatthemaster.serverplugin.pokern;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Route;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Director;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Villager;
import org.bukkit.util.Vector;

/**
 * Einer am Tisch: geht hin, setzt sich, geht am Ende wieder dorthin, wo er herkam. Sitzen heißt hier, auf dem tieferen Platz zu
 * stehen. In ein Fahrzeug darf er nie, dann wäre er kein Bewohner mehr.
 */
final class PlayAct implements Body.Act {

    private static final double NEAR = 0.6;
    private static final double SEATED = 0.2;
    private static final double SLIPPED = 0.35;
    private static final double PUSH = 0.1;
    /** So viel höher steht nur, wer auf den Rand geschoben wurde */
    private static final double RIM = 0.2;
    /** Weiter dreht er den Kopf nicht, sonst wendet er sich mit dem ganzen Körper von seinen Karten ab */
    private static final float NECK = 65;
    private static final float INTO_CARDS = 40;
    private static final float FASTEST = 12;
    private static final double HOME_REACHED = 3;
    private static final double LEG_REACHED = 1.5;
    private static final double STOREY = 2;
    /** So oft darf er unterwegs hängen bleiben */
    private static final int MOST_MISSES = 8;
    /** Länger braucht niemand für ein Stück im Haus */
    private static final int LEG_TICKS = 12 * 20;

    private final Stagehand hand;
    private final Villager villager;
    private final Route route;
    private final Location seat;
    private final Location home;
    private final Predicate<Location> inRoom;
    private final WayIn way;
    /** Zwischenziele, zuletzt der Platz oder der Heimweg. null: Er muss erst überlegen */
    private Deque<Location> legs;
    /** Auf dem Stück, das die Suche nach dem Weg nicht kennt */
    private boolean outside;
    private int legSince;
    private int misses;
    private boolean arrived;
    private boolean settling;
    private boolean leaving;
    /** Wohin er am Tisch schaut, null in seine Karten */
    private Supplier<Location> gaze;
    private float yaw;
    private float pitch;

    /**
     * @param inRoom Ist man dort im Zimmer?
     * @param way    fertig gesucht, bevor er losgeht
     */
    PlayAct(Stagehand hand, Location seat, Predicate<Location> inRoom, WayIn way) {
        this.hand = hand;
        this.seat = seat;
        this.inRoom = inRoom;
        this.way = way;
        villager = hand.villager();
        route = new Route(hand);
        home = villager.getLocation();
    }

    boolean seated() {
        return arrived && !leaving;
    }

    /** Steht auf und geht heim. Die Handlung endet von selbst, wenn er dort ist. */
    void leave() {
        leaving = true;
        legs = null;
        misses = 0;
    }

    /** null: Er schaut in seine Karten. */
    void face(Supplier<Location> gaze) {
        this.gaze = gaze;
    }

    /**
     * In jedem Tick, solange er sitzt. Den Kopf drehen wir selbst: Steht ein Spieler daneben, schaut ihn sonst das Gehirn die ganze
     * Zeit an. Was hier steht, geht hinaus, bevor es wieder an der Reihe ist.
     */
    void turn() {
        float side = 0;
        float down = INTO_CARDS;
        if (gaze != null) {
            Location look = villager.getEyeLocation().setDirection(gaze.get().subtract(villager.getEyeLocation()).toVector());
            side = Math.clamp(Location.normalizeYaw(look.getYaw() - seat.getYaw()), -NECK, NECK);
            down = look.getPitch();
        }
        yaw = Location.normalizeYaw(yaw + step(Location.normalizeYaw(seat.getYaw() + side - yaw)));
        pitch += step(down - pitch);
        villager.setRotation(yaw, pitch);
    }

    private static float step(float way) {
        return Math.clamp(way * 0.3f, -FASTEST, FASTEST);
    }

    @Override
    public Body.Status tick() {
        if (leaving || !arrived) {
            Body.Status status = go();
            if (status != Body.Status.DONE || leaving) {
                return status;
            }
            arrived = true;
            settling = true;
            yaw = villager.getYaw();
        }
        hand.stand();
        settle();
        return Body.Status.RUNNING;
    }

    /** Von einem Zwischenziel zum nächsten. Kommt er irgendwo nicht weiter, sucht er von dort aus neu. */
    private Body.Status go() {
        Location here = villager.getLocation();
        if (legs == null) {
            plan(here);
        }
        while (legs.size() > 1 && Director.flatDistance(here, legs.peek()) < LEG_REACHED && level(here, legs.peek())) {
            // Ohne stehen zu bleiben
            next();
        }
        boolean last = legs.size() == 1;
        Location goal = legs.peek();
        double near = !last ? LEG_REACHED : leaving ? HOME_REACHED : NEAR;
        // In der Tür oder ein Stockwerk darüber ist er noch nicht nah
        boolean close = level(here, goal) && (!last || leaving || inRoom.test(here));
        // Draußen ist es weit und voller Umwege, im Haus kostet jeder davon nur Zeit
        Stagehand.Walk walk = outside ? route.walk(goal, near, Stagehand.STROLL) : hand.walk(goal, close ? near : 0, Stagehand.STROLL);
        boolean slow = !outside && Bukkit.getCurrentTick() - legSince > LEG_TICKS;
        if (walk == Stagehand.Walk.RUNNING && !slow) {
            return Body.Status.RUNNING;
        }
        if (walk != Stagehand.Walk.THERE || !close) {
            legs = null;
            // Danach beginnt auch die Wegsuche von vorn
            hand.stand();
            return ++misses < MOST_MISSES ? Body.Status.RUNNING : Body.Status.failed(Reason.UNREACHABLE);
        }
        next();
        return last ? Body.Status.DONE : Body.Status.RUNNING;
    }

    private static boolean level(Location here, Location goal) {
        return Math.abs(here.getY() - goal.getY()) < STOREY;
    }

    private void next() {
        legs.poll();
        outside = leaving && legs.size() == 1 && !way.knows(home);
        legSince = Bukkit.getCurrentTick();
        route.restart();
    }

    private void plan(Location here) {
        legs = new ArrayDeque<>();
        if (leaving) {
            // Derselbe Weg zurück. Was schon hinter ihm liegt, fällt weg
            List<Location> back = way.from(home).reversed();
            int nearest = IntStream.range(0, back.size()).boxed().min(Comparator.comparingDouble(i -> back.get(i).distanceSquared(here))).orElse(0);
            legs.addAll(back.subList(nearest, back.size()));
            legs.add(home);
            outside = legs.size() == 1 && !way.knows(home);
        } else {
            legs.addAll(way.from(here));
            legs.add(seat);
            outside = !way.knows(here);
        }
        legSince = Bukkit.getCurrentTick();
        route.restart();
    }

    /** Die Wegsuche hält bis zu einem Schritt vorher an, und später schubst ihn vielleicht jemand. */
    private void settle() {
        Vector way = seat.toVector().subtract(villager.getLocation().toVector()).setY(0);
        settling = way.length() > (settling ? SEATED : SLIPPED) || villager.getY() > seat.getY() + RIM;
        if (settling) {
            villager.setVelocity(way.normalize().multiply(PUSH).setY(villager.getVelocity().getY()));
        }
    }
}
