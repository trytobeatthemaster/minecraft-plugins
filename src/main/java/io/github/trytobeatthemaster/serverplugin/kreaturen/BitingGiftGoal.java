package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.Comparator;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.util.Vector;

/** Beißpaket: liegt da wie ein Geschenk, wackelt ab und zu und springt los, wenn jemand ohne zu schleichen nah kommt. */
final class BitingGiftGoal extends CreatureGoal<Slime> {

    private enum Mood { SLEEPING, AWAKE, TIRED }

    private static final double WAKE_DISTANCE = 3;
    private static final double CHASE_DISTANCE = 14;
    private static final int AWAKE_TICKS = 20 * 20;
    private static final int TIRED_TICKS = 8 * 20;
    private static final int WOBBLE_PAUSE = 5 * 20;
    private static final int HOP_PAUSE = 16;
    private static final int BITE_PAUSE = 40;
    /** So oft beißt es höchstens, bevor es eine Pause braucht. */
    private static final int MAX_BITES = 4;

    private final Stage stage;
    private final PresentLook look;
    private final Appetite appetite = new Appetite();
    private Mood mood = Mood.SLEEPING;
    private int moodUntil;
    private int nextMove;
    private int nextBite;
    private int bites;

    BitingGiftGoal(Stage stage, Slime slime) {
        super(stage.plugin, slime, Slime.class, "beisspaket");
        this.stage = stage;
        // Der Schleim ist rund einen Block hoch, die Anzeige sitzt oben auf ihm
        look = new PresentLook(stage, slime.getLocation(), 0.9f, (float) -slime.getHeight());
        look.ride(slime);
        nextMove = Stage.now() + Creatures.random(WOBBLE_PAUSE);
    }

    @Override
    public boolean shouldActivate() {
        return true;
    }

    @Override
    public void tick() {
        int now = Stage.now();
        switch (mood) {
            case SLEEPING -> {
                if (!victims(WAKE_DISTANCE, true).isEmpty()) {
                    wake();
                } else if (now >= nextMove) {
                    look.tilt(Creatures.random(2) == 0 ? 9 : -9, 3);
                    nextMove = now + WOBBLE_PAUSE;
                } else if (nextMove - now <= WOBBLE_PAUSE - 4) {
                    look.tilt(0, 4);
                }
            }
            case AWAKE -> {
                if (now >= moodUntil || bites >= MAX_BITES) {
                    mood = Mood.TIRED;
                    moodUntil = now + TIRED_TICKS;
                    look.tilt(24, 10);
                    Stage.sound(mob.getLocation(), Sound.ENTITY_FOX_SLEEP, 0.6f, 0.7f);
                } else if (now >= nextMove && mob.isOnGround()) {
                    victims(CHASE_DISTANCE, false).stream().min(Comparator.comparingDouble(
                        player -> player.getLocation().distanceSquared(mob.getLocation()))).ifPresent(this::hop);
                    nextMove = now + HOP_PAUSE;
                }
            }
            case TIRED -> {
                if (now >= moodUntil) {
                    mood = Mood.SLEEPING;
                    look.tilt(0, 10);
                    nextMove = now + WOBBLE_PAUSE;
                }
            }
        }
    }

    private List<Player> victims(double range, boolean loudOnly) {
        return stage.playersNear(mob.getLocation(), range).stream()
            .filter(stage::vulnerable).filter(player -> !loudOnly || !player.isSneaking())
            .filter(player -> appetite.wants(player.getUniqueId(), Stage.now())).toList();
    }

    private void hop(Player player) {
        Location target = player.getLocation();
        Vector way = target.toVector().subtract(mob.getLocation().toVector()).setY(0);
        double distance = Math.max(0.1, way.length());
        mob.setVelocity(way.multiply(Math.min(0.55, 0.12 + distance * 0.09) / distance).setY(0.42));
        look.tilt(Creatures.random(2) == 0 ? 14 : -14, 5);
        Stage.sound(mob.getLocation(), Sound.ENTITY_FOX_AGGRO, 0.5f, 1.4f);
    }

    /** Auch ein Schlag weckt es, und wer zuschlägt, wird wieder gebissen. */
    void struck(Entity attacker) {
        if (attacker instanceof Player player) {
            appetite.provoke(player.getUniqueId(), Stage.now());
        }
        wake();
    }

    private void wake() {
        if (mood == Mood.AWAKE) {
            return;
        }
        mood = Mood.AWAKE;
        bites = 0;
        moodUntil = Stage.now() + AWAKE_TICKS;
        nextMove = Stage.now() + 6;
        Stage.sound(mob.getLocation(), Sound.ENTITY_FOX_SCREECH, 0.5f, 1.6f);
        Stage.particles(mob.getLocation().add(0, 1, 0), Particle.CRIT, 10, 0.3);
    }

    /** Beißt nur, wenn es wach ist, nicht beim bloßen Danebenstehen. */
    boolean bites(Player player) {
        return mood == Mood.AWAKE && Stage.now() >= nextBite && appetite.wants(player.getUniqueId(), Stage.now());
    }

    /** Nach jedem Biss federt es zurück und muss kurz verschnaufen. Sonst wäre man in Sekunden besiegt. */
    void bitten(Player player) {
        bites++;
        appetite.bite(player.getUniqueId(), Stage.now());
        nextBite = Stage.now() + BITE_PAUSE;
        nextMove = Stage.now() + BITE_PAUSE / 2;
        Vector back = mob.getLocation().toVector().subtract(player.getLocation().toVector()).setY(0);
        if (back.lengthSquared() > 0.01) {
            mob.setVelocity(back.normalize().multiply(0.45).setY(0.3));
        }
        look.tilt(0, 4);
    }

    void undress() {
        look.remove();
    }
}
