package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import java.util.function.BooleanSupplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Bleibt für jemanden stehen und schaut ihn an, etwa im Gespräch. */
public final class AttendAct implements Body.Act {

    private static final int TICKS = 5 * 20;

    private final Stagehand hand;
    private final Player player;
    private final double reach;
    private final BooleanSupplier lasts;

    /** Für jemanden, der vor ihm steht. */
    public AttendAct(Stagehand hand, Player player) {
        int until = Bukkit.getCurrentTick() + TICKS;
        this(hand, player, 5, () -> Bukkit.getCurrentTick() < until);
    }

    /** @param reach geht jemand weiter weg, ist es vorbei */
    public AttendAct(Stagehand hand, Player player, double reach, BooleanSupplier lasts) {
        this.hand = hand;
        this.player = player;
        this.reach = reach;
        this.lasts = lasts;
    }

    @Override
    public Body.Status tick() {
        hand.stand();
        hand.lookAt(player);
        boolean gone = !player.isValid() || player.getWorld() != hand.villager().getWorld()
            || player.getLocation().distance(hand.villager().getLocation()) > reach;
        return gone || !lasts.getAsBoolean() ? Body.Status.DONE : Body.Status.RUNNING;
    }
}
