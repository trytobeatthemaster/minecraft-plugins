package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.IronGolem;

/** Drei Hammerschläge, danach hat der Golem so viel mehr Leben wie durch einen Eisenbarren. */
final class MendAct implements Body.Act {

    private static final int BLOWS = 3;
    private static final int BLOW_TICKS = 24;
    private static final double HEALING = 25;

    private final Resident resident;
    private final Choice choice;
    private final Scene scene;
    private final Stagehand hand;
    private final IronGolem golem;
    private int blows;
    private int nextBlow = -1;

    MendAct(Resident resident, Choice choice, Scene scene) {
        this.resident = resident;
        this.choice = choice;
        this.scene = scene;
        hand = resident.hand();
        golem = Sights.crackedGolem(resident.villager()).orElse(null);
    }

    @Override
    public Body.Status tick() {
        if (golem == null || !golem.isValid() || golem.getTarget() != null) {
            return Body.Status.failed(Reason.TARGET_GONE);
        }
        hand.hold(Material.IRON_INGOT);
        hand.lookAt(golem);
        // Er wandert weiter, also immer wieder hinterher
        Body.Status way = hand.approach(golem.getLocation(), 3, Stagehand.STROLL);
        if (way != null) {
            return way;
        }
        int now = Bukkit.getCurrentTick();
        if (nextBlow < 0) {
            nextBlow = now + BLOW_TICKS;
            scene.voice().line(resident.mind(), choice.deed()).ifPresent(line -> hand.say(resident.mind().name(), line));
        } else if (now >= nextBlow) {
            nextBlow = now + BLOW_TICKS;
            hand.pose(Pose.NICKEN);
            hand.sound(Sound.ENTITY_IRON_GOLEM_REPAIR, 0.5f, 0.9f + blows * 0.1f);
            hand.particles(Particle.CRIT, 8, golem.getLocation().add(0, 1.4, 0));
            if (++blows == BLOWS) {
                golem.setHealth(Math.min(golem.getAttribute(Attribute.MAX_HEALTH).getValue(), golem.getHealth() + HEALING));
                hand.particles(Particle.HAPPY_VILLAGER, 8, golem.getLocation().add(0, 1.8, 0));
                return Body.Status.DONE;
            }
        }
        return Body.Status.RUNNING;
    }
}
