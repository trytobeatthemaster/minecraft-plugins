package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/** "Da oben!" Wer hinschaut, ist reingefallen. Mehr passiert nicht. */
final class PrankAct implements Body.Act {

    private static final int WAIT_TICKS = 70;
    private static final int LAUGH_TICKS = 50;
    private static final float LOOKING_UP = -30;

    private final Kit kit;
    private final Resident resident;
    private final Player player;
    private final float before;
    private final int begun = Bukkit.getCurrentTick();
    private int laughs = -1;

    PrankAct(Kit kit, Resident resident, Player player) {
        this.kit = kit;
        this.resident = resident;
        this.player = player;
        before = player.getPitch();
        kit.loud(resident, "streich.oben", player);
    }

    @Override
    public Body.Status tick() {
        int now = Bukkit.getCurrentTick();
        resident.hand().stand();
        if (laughs >= 0) {
            resident.hand().pose(Pose.NICKEN);
            resident.hand().lookAt(player);
            return now - laughs >= LAUGH_TICKS ? Body.Status.DONE : Body.Status.RUNNING;
        }
        resident.hand().pose(Pose.HOCH);
        boolean fell = player.isValid() && player.getPitch() < LOOKING_UP && player.getPitch() < before - 10;
        if (fell || now - begun >= WAIT_TICKS) {
            laughs = now;
            kit.loud(resident, fell ? "streich.erwischt" : "streich.nichts", player);
            if (fell) {
                resident.hand().sound(Sound.ENTITY_VILLAGER_CELEBRATE, 0.5f, 1.2f);
                resident.hand().particles(Particle.HAPPY_VILLAGER, 6);
            }
        }
        return Body.Status.RUNNING;
    }
}
