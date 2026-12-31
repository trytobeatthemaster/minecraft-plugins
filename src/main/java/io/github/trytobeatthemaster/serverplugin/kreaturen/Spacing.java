package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Tactics;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;

/** Hält einen Werfer oder Schützen auf Abstand, ohne dass er davonläuft: Einholen muss man ihn können. */
final class Spacing {

    /** Weiter weg vom Ort des Ereignisses geht er nicht */
    private static final double LEASH = 22;

    private final Mob mob;
    private int backOffSince = Integer.MIN_VALUE / 2;
    /** Ort des Ereignisses, null bei freien Mobs */
    private Location post;

    Spacing(Mob mob) {
        this.mob = mob;
    }

    void stayNear(Location spot) {
        post = spot;
    }

    boolean allowed(Location spot) {
        return spot != null && (post == null || Director.flatDistance(spot, post) <= LEASH);
    }

    /** scared: weicht vor einer Fackel ohne Pause zurück. */
    void keep(LivingEntity target, boolean sees, double min, double max, double speed, double backSpeed, boolean scared) {
        double distance = target.getLocation().distance(mob.getLocation());
        int now = Stage.now();
        switch (sees || scared ? Tactics.keep(distance, min, max, scared ? 0 : now - backOffSince) : Tactics.Move.APPROACH) {
            case APPROACH -> {
                if (allowed(target.getLocation())) {
                    mob.getPathfinder().moveTo(target, speed);
                } else if (allowed(mob.getLocation())) {
                    mob.getPathfinder().stopPathfinding();
                } else {
                    // Der Gegner wartet draußen, also an ihm vorbei zur Beute
                    mob.getPathfinder().moveTo(post, speed);
                }
            }
            case HOLD -> mob.getPathfinder().stopPathfinding();
            case BACK_OFF -> {
                Location away = CookieThiefGoal.away(mob.getLocation(), target.getLocation(), 8);
                if (!allowed(away)) {
                    mob.getPathfinder().stopPathfinding();
                    return;
                }
                if (now - backOffSince >= Tactics.BACK_OFF_TICKS) {
                    backOffSince = now;
                }
                mob.getPathfinder().moveTo(away, backSpeed);
            }
        }
    }
}
