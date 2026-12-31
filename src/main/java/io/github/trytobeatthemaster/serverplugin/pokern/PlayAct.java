package io.github.trytobeatthemaster.serverplugin.pokern;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Route;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import java.util.function.Supplier;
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

    private final Stagehand hand;
    private final Villager villager;
    private final Route route;
    private final Location seat;
    private final Location home;
    private boolean arrived;
    private boolean settling;
    private boolean leaving;
    /** Wohin er am Tisch schaut, null in seine Karten */
    private Supplier<Location> gaze;
    private float yaw;
    private float pitch;

    PlayAct(Stagehand hand, Location seat) {
        this.hand = hand;
        this.seat = seat;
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
        route.restart();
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
        if (!arrived || leaving) {
            Stagehand.Walk walk = route.walk(leaving ? home : seat, leaving ? HOME_REACHED : NEAR, Stagehand.STROLL);
            if (walk == Stagehand.Walk.RUNNING) {
                return Body.Status.RUNNING;
            }
            if (walk != Stagehand.Walk.THERE) {
                return Body.Status.failed(Reason.UNREACHABLE);
            }
            if (leaving) {
                return Body.Status.DONE;
            }
            arrived = true;
            settling = true;
            yaw = villager.getYaw();
        }
        hand.stand();
        settle();
        return Body.Status.RUNNING;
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
