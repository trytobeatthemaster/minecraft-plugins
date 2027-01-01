package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Route;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import java.util.function.Supplier;
import org.bukkit.Location;

/** Ein Bewohner baut mit: geht zum Bauplatz, meldet sich dort an und bleibt, bis der Bau fertig ist oder er etwas anderes vorhat. */
final class BuildAct implements Body.Act {

    private static final double AT_GATE = 3;
    /** Ab hier gehen alle nach Hause, sonst stünden sie die ganze Nacht auf der Baustelle */
    private static final long EVENING = 12_000;
    /** So weit neben dem Bauplatz gilt er noch als da. */
    private static final double BESIDE = 6;

    /** Wie es um die Baustelle steht. */
    record Place(Yard yard, Location gate, boolean finished) {
    }

    private final Supplier<Place> place;
    private final Stagehand stagehand;
    private final Route route;
    private ResidentHand hand;
    private boolean arrived;

    BuildAct(Supplier<Place> place, Stagehand stagehand) {
        this.place = place;
        this.stagehand = stagehand;
        route = new Route(stagehand);
    }

    @Override
    public Body.Status tick() {
        Place now = place.get();
        if (now == null) {
            return Body.Status.failed(Reason.TARGET_GONE);
        }
        if (now.finished || isEvening(stagehand.villager().getWorld().getTime())) {
            return Body.Status.DONE;
        }
        Yard yard = now.yard;
        if (hand != null && hand.yard() != yard) {
            leave();
        }
        if (arrived && yard != null && yard.tract().distance(stagehand.villager().getLocation()) > BESIDE) {
            arrived = false;
        }
        if (!arrived) {
            leave();
            stagehand.hold(null);
            return switch (route.walk(now.gate, AT_GATE, Stagehand.STROLL)) {
                case RUNNING -> Body.Status.RUNNING;
                case THERE -> {
                    arrived = true;
                    yield Body.Status.RUNNING;
                }
                case STUCK, UNREACHABLE -> Body.Status.failed(Reason.UNREACHABLE);
            };
        }
        if (yard == null) {
            // Material fehlt noch oder es wird gerade vermessen
            stagehand.hold(null);
            stagehand.stand();
            return Body.Status.RUNNING;
        }
        if (hand == null) {
            hand = new ResidentHand(yard, stagehand);
        }
        hand.step();
        yard.join(hand);
        return Body.Status.RUNNING;
    }

    private static boolean isEvening(long time) {
        return time >= EVENING;
    }

    private void leave() {
        if (hand != null) {
            hand.yard().leave(hand);
            hand.letGo();
            hand = null;
        }
    }

    @Override
    public void stop() {
        leave();
    }
}
