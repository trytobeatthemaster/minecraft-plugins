package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Schneeballschlacht: zwei Reihen gegeneinander. Wer als Spieler mit einem Schneeball dabeisteht, wird auch beworfen. */
public final class SnowballAct extends GatherAct {

    private static final double LINE = 4.5;
    private static final double SHOULDER = 1.8;
    private static final double PLAYER_REACH = 12;
    private static final double SPEED = 0.65;
    private static final double MISS = 0.7;

    /** Welche Reihe und der wievielte darin, steht zu Beginn fest, auch wenn später jemand geht */
    private int number = -1;
    private Location line;
    private boolean ready;
    private int throwAt;

    SnowballAct(Resident resident, Choice choice, Scene scene) {
        super(resident, choice, scene);
    }

    /** Ist gerade in einer Schlacht dabei. */
    public static boolean plays(Resident resident) {
        return resident.act() instanceof SnowballAct;
    }

    /** Getroffen. Wer mitspielt, lacht darüber. */
    public static void hit(Resident resident) {
        Stagehand hand = resident.hand();
        hand.particles(Particle.ITEM_SNOWBALL, 12);
        hand.sound(Sound.BLOCK_SNOW_BREAK, 0.6f, 1);
        if (plays(resident)) {
            hand.hop();
            hand.sound(Sound.ENTITY_VILLAGER_CELEBRATE, 0.4f, resident.mind().adult() ? 1 : 1.5f);
        }
    }

    @Override
    void perform(int now) {
        Stagehand hand = resident.hand();
        hand.hold(Material.SNOWBALL);
        if (line == null) {
            number = gathering.index(resident.mind().id());
            line = line();
        }
        LivingEntity target = target();
        if (target != null) {
            hand.lookAt(target);
        }
        if (!ready) {
            ready = hand.approach(line, 1, SPEED) != Body.Status.RUNNING;
            throwAt = now + pause();
            return;
        }
        hand.stand();
        if (now >= throwAt && target != null) {
            throwAt = now + pause();
            ThreadLocalRandom random = ThreadLocalRandom.current();
            scene.company().lob(resident, target.getEyeLocation().add(random.nextDouble(-MISS, MISS), random.nextDouble(-MISS, MISS / 2),
                random.nextDouble(-MISS, MISS)));
            if (random.nextInt(3) == 0) {
                // Ausweichen, sonst sieht es aus wie Dosenwerfen
                line = line();
                ready = false;
            }
        }
    }

    private static int pause() {
        return ThreadLocalRandom.current().nextInt(25, 70);
    }

    /** Ein Platz in der eigenen Reihe. */
    private Location line() {
        Location middle = resident.location(gathering.place());
        double along = (number / 2 - 1) * SHOULDER + ThreadLocalRandom.current().nextDouble(-1, 1);
        Location spot = Stage.ground(middle, middle.getX() + (number % 2 == 0 ? -LINE : LINE), middle.getZ() + along, 3);
        return spot == null ? resident.villager().getLocation() : spot;
    }

    private LivingEntity target() {
        List<LivingEntity> targets = new ArrayList<>();
        Location middle = resident.location(gathering.place());
        for (UUID id : gathering.members()) {
            Resident other = scene.residents().apply(id);
            if (other != null && other.villager().isValid()
                && other.villager().getX() < middle.getX() == (number % 2 != 0)) {
                targets.add(other.villager());
            }
        }
        targets.addAll(middle.getWorld().getNearbyEntitiesByType(Player.class, middle, PLAYER_REACH, Sights::holdsSnowball));
        return targets.isEmpty() ? null : targets.get(resident.hand().villager().getTicksLived() / 60 % targets.size());
    }
}
