package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Wendet sich einem Spieler zu, geht bei Bedarf hin und tut dort genau einmal etwas. */
final class ApproachAct implements Body.Act {

    private static final int WALK_TICKS = 12 * 20;
    private static final double NEAR = 2.8;

    private final Resident resident;
    private final Player player;
    private final boolean walks;
    private final double speed;
    private final Material prop;
    private final int ticks;
    private final Runnable there;
    private final int begun = Bukkit.getCurrentTick();
    private int since = -1;

    /**
     * @param walks geht hin, sonst schaut er nur
     * @param prop  hält er in der Hand, null für nichts
     * @param ticks so lange bleibt er danach zugewandt
     */
    ApproachAct(Resident resident, Player player, boolean walks, double speed, Material prop, int ticks, Runnable there) {
        this.resident = resident;
        this.player = player;
        this.walks = walks;
        this.speed = speed;
        this.prop = prop;
        this.ticks = ticks;
        this.there = there;
    }

    @Override
    public Body.Status tick() {
        int now = Bukkit.getCurrentTick();
        Stagehand hand = resident.hand();
        double distance = player.isValid() ? Kit.distance(resident, player) : Double.POSITIVE_INFINITY;
        if (distance > 2 * Approach.WAVE || since < 0 && now - begun > WALK_TICKS) {
            return Body.Status.failed(Reason.TARGET_GONE);
        }
        hand.hold(prop);
        hand.lookAt(player);
        if (since < 0) {
            if (walks) {
                switch (hand.walk(player.getLocation(), NEAR, speed)) {
                    case RUNNING -> {
                        return Body.Status.RUNNING;
                    }
                    case STUCK, UNREACHABLE -> {
                        return Body.Status.failed(Reason.UNREACHABLE);
                    }
                    case THERE -> { }
                }
            }
            hand.stand();
            since = now;
            there.run();
        }
        return now - since >= ticks ? Body.Status.DONE : Body.Status.RUNNING;
    }
}
