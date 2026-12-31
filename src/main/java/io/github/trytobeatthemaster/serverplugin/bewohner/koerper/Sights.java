package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;
import java.util.function.Predicate;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;

/** Findet Lebewesen, mit denen ein Bewohner etwas anfangen kann. Nur lesen. */
public final class Sights {

    private static final double PASTURE = 24;
    private static final double GOLEM = 32;
    private static final double VISIT = 10;
    private static final double CRACKED = 0.7;
    private static final double DISLIKED = -10;

    private Sights() {
    }

    private static <T extends Entity> Optional<T> nearest(Villager villager, Class<T> type, double radius, Predicate<T> fits) {
        Location here = villager.getLocation();
        return here.getWorld().getNearbyEntitiesByType(type, here, radius, 8, radius, fits).stream()
            .min(Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(here)));
    }

    /** Weidetiere, keine Haustiere. */
    public static Optional<Animals> animal(Villager villager) {
        return nearest(villager, Animals.class, PASTURE, Sights::grazes);
    }

    static Collection<Animals> herd(Entity animal) {
        return animal.getWorld().getNearbyEntitiesByType(Animals.class, animal.getLocation(), 8, 4, 8, Sights::grazes);
    }

    private static boolean grazes(Animals animal) {
        return !(animal instanceof Tameable) && !animal.isInsideVehicle();
    }

    /** Hat Risse und gerade nichts Wichtigeres zu tun. */
    public static Optional<IronGolem> crackedGolem(Villager villager) {
        return nearest(villager, IronGolem.class, GOLEM, golem -> golem.hasAI() && golem.getTarget() == null
            && health(golem) < CRACKED);
    }

    /** 0 bis 1 */
    public static double health(LivingEntity being) {
        AttributeInstance most = being.getAttribute(Attribute.MAX_HEALTH);
        return most == null ? 1 : being.getHealth() / most.getValue();
    }

    static Optional<IronGolem> golem(Villager villager) {
        return nearest(villager, IronGolem.class, GOLEM, IronGolem::hasAI);
    }

    /** Wem Kinder hinterherlaufen: Spieler, die sie nicht fürchten, fahrende Händler und Golems. */
    public static Optional<? extends LivingEntity> visitor(Resident child) {
        Optional<Player> player = nearest(child.villager(), Player.class, VISIT, guest -> welcome(child, guest));
        return player.isPresent() ? player : nearest(child.villager(), LivingEntity.class, VISIT,
            being -> being instanceof WanderingTrader || being instanceof IronGolem golem && golem.getTarget() == null);
    }

    public static Optional<Player> cookie(Resident child) {
        return nearest(child.villager(), Player.class, VISIT, player -> welcome(child, player) && holdsCookie(player));
    }

    private static boolean welcome(Resident child, Player player) {
        return !player.isDead() && player.getGameMode() != org.bukkit.GameMode.SPECTATOR && !player.isInvisible()
            && child.mind().bonds().value(player.getUniqueId()) >= DISLIKED;
    }

    /** Wer beim Schneeballwerfen einen Schneeball in der Hand hat, spielt mit. */
    static boolean holdsSnowball(Player player) {
        return player.getInventory().getItemInMainHand().getType() == Material.SNOWBALL && !player.isDead()
            && player.getGameMode() != org.bukkit.GameMode.SPECTATOR;
    }

    static boolean holdsCookie(Player player) {
        return player.getInventory().getItemInMainHand().getType() == Material.COOKIE
            || player.getInventory().getItemInOffHand().getType() == Material.COOKIE;
    }
}
