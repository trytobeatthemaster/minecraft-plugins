package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;

/** Schneemann bauen: Alle rollen und klopfen, der Gastgeber setzt Kugel auf Kugel. Zum Schluss wird gestaunt. */
final class SnowmanAct extends GatherAct {

    /** Bauch, Brust, Kopf, Gesicht mit Hut, danach noch einmal so lange bestaunen */
    private static final int STEPS = 4;
    private static final int PAT_TICKS = 14;

    private int built;
    private int patAt;

    SnowmanAct(Resident resident, Choice choice, Scene scene) {
        super(resident, choice, scene);
    }

    @Override
    void perform(int now) {
        Stagehand hand = resident.hand();
        int step = (int) (now - gathering.turnAt()) / (gathering.deed().ticks() / (STEPS + 1));
        Location snowman = resident.location(gathering.place()).add(0, 0.5 + 0.4 * Math.min(step, STEPS - 1), 0);
        hand.look(() -> snowman);
        if (resident.mind().id().equals(gathering.host())) {
            // Erst fertig rollen, dann steht die Kugel
            for (; built < step && built < STEPS; built++) {
                scene.ornaments().snowman(resident.villager().getWorld(), resident.village(), gathering.place(), built);
                hand.sound(Sound.BLOCK_SNOW_PLACE, 0.8f, 0.8f + built * 0.1f);
            }
        }
        if (step >= STEPS) {
            hand.hold(null);
            hand.pose(Pose.NICKEN);
            if (now >= patAt) {
                patAt = Integer.MAX_VALUE;
                hand.sound(Sound.ENTITY_VILLAGER_CELEBRATE, 0.4f, resident.mind().adult() ? 1 : 1.5f);
                hand.hop();
            }
            return;
        }
        performance.tick();
        hand.pose(Pose.WISCHEN);
        if (now >= patAt) {
            patAt = now + PAT_TICKS;
            hand.particles(Particle.ITEM_SNOWBALL, 4, snowman);
            hand.sound(Sound.BLOCK_SNOW_HIT, 0.4f, 1);
        }
    }
}
