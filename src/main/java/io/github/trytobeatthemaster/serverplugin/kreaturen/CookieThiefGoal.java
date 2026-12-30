package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Fox;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Keksdieb: schleicht sich an Kekse heran, nimmt genau einen und rennt weg. */
final class CookieThiefGoal extends CreatureGoal<Fox> {

    private static final double NOTICE_DISTANCE = 12;
    private static final double GRAB_DISTANCE = 1.8;
    private static final int FLEE_TICKS = 15 * 20;
    private static final int REST_TICKS = 60 * 20;
    private static final int FIND_TICKS = 60 * 20;

    private final Stage stage;
    /** Wer ihm Beeren gegeben hat, wird nicht mehr bestohlen. */
    private final Set<UUID> friends = new HashSet<>();
    private UUID friend;
    private int findAt;
    private UUID victim;
    private int fleeUntil;
    private int restUntil;
    private int nextThought;

    CookieThiefGoal(Stage stage, Fox fox) {
        super(stage.plugin, fox, Fox.class, "keksdieb");
        this.stage = stage;
    }

    @Override
    public boolean shouldActivate() {
        int now = Stage.now();
        return now < fleeUntil || friend != null || now >= restUntil && (cookieOnGround() != null || owner() != null);
    }

    @Override
    public void tick() {
        int now = Stage.now();
        if (now < nextThought) {
            return;
        }
        nextThought = now + 5;
        if (now < fleeUntil) {
            flee();
        } else if (carrying()) {
            eat();
        } else if (friend != null) {
            accompany(now);
        } else {
            sneakUp();
        }
    }

    @Override
    public void stop() {
        if (carrying() && Stage.now() >= fleeUntil) {
            eat();
        }
    }

    private void flee() {
        Player player = victim == null ? null : Bukkit.getPlayer(victim);
        if (mob.getPathfinder().hasPath() || player == null || player.getWorld() != mob.getWorld()) {
            return;
        }
        Location away = away(mob.getLocation(), player.getLocation(), 12);
        if (away != null) {
            mob.getPathfinder().moveTo(away, 1.2);
        }
    }

    /** Punkt auf der abgewandten Seite, null wenn dort kein Boden ist. */
    static Location away(Location from, Location danger, double distance) {
        Vector way = from.toVector().subtract(danger.toVector()).setY(0);
        if (way.lengthSquared() < 0.01) {
            way = new Vector(1, 0, 0);
        }
        way.normalize().multiply(distance);
        for (int turn : new int[] {0, 35, -35, 75, -75}) {
            Vector rotated = way.clone().rotateAroundY(Math.toRadians(turn));
            Location spot = Stage.ground(from, from.getX() + rotated.getX(), from.getZ() + rotated.getZ(), 6);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    private void eat() {
        mob.getEquipment().setItemInMainHand(null);
        Stage.sound(mob.getLocation(), Sound.ENTITY_FOX_EAT, 0.6f, 1);
        restUntil = Stage.now() + REST_TICKS;
    }

    private void accompany(int now) {
        Player player = Bukkit.getPlayer(friend);
        if (player == null || !stage.present(player) || player.getWorld() != mob.getWorld()
            || player.getLocation().distance(mob.getLocation()) > 32) {
            friend = null;
            return;
        }
        double distance = player.getLocation().distance(mob.getLocation());
        if (distance > 4) {
            mob.getPathfinder().moveTo(player, 1);
        } else {
            mob.getPathfinder().stopPathfinding();
            mob.lookAt(player);
        }
        if (now >= findAt && distance <= 6) {
            Presents.toss(mob.getEyeLocation(), player.getLocation(), Presents.find());
            Stage.particles(mob.getLocation().add(0, 0.8, 0), Particle.HEART, 4, 0.3);
            Stage.sound(mob.getLocation(), Sound.ENTITY_FOX_AMBIENT, 0.6f, 1.2f);
            friend = null;
            restUntil = now + REST_TICKS;
        }
    }

    private void sneakUp() {
        Item cookie = cookieOnGround();
        if (cookie != null) {
            if (near(cookie.getLocation())) {
                ItemStack rest = cookie.getItemStack();
                rest.subtract();
                if (rest.isEmpty()) {
                    cookie.remove();
                } else {
                    cookie.setItemStack(rest);
                }
                grab(nearestPlayer());
            } else {
                mob.getPathfinder().moveTo(cookie, 1.1);
            }
            return;
        }
        Player player = owner();
        if (player == null) {
            return;
        }
        if (!near(player.getLocation())) {
            mob.setInterested(true);
            mob.getPathfinder().moveTo(player, 1.15);
            return;
        }
        EquipmentSlot hand = hand(player);
        ItemStack stack = player.getInventory().getItem(hand);
        stack.subtract();
        player.getInventory().setItem(hand, stack);
        player.sendActionBar(Component.text("Der Keksdieb hat dir einen Keks stibitzt!", NamedTextColor.GOLD));
        grab(player);
    }

    private boolean near(Location spot) {
        return spot.distance(mob.getLocation()) <= GRAB_DISTANCE;
    }

    private void grab(Player from) {
        mob.setInterested(false);
        mob.getEquipment().setItemInMainHand(new ItemStack(Material.COOKIE));
        mob.getEquipment().setItemInMainHandDropChance(0);
        victim = from == null ? null : from.getUniqueId();
        fleeUntil = Stage.now() + FLEE_TICKS;
        mob.getPathfinder().stopPathfinding();
        Stage.sound(mob.getLocation(), Sound.ENTITY_FOX_BITE, 0.6f, 1.3f);
    }

    private Item cookieOnGround() {
        return mob.getWorld().getNearbyEntitiesByType(Item.class, mob.getLocation(), NOTICE_DISTANCE, 4,
                item -> item.getItemStack().getType() == Material.COOKIE && item.canPlayerPickup()
                    && item.getOwner() == null && item.getTicksLived() > 20).stream()
            .min(Comparator.comparingDouble(item -> item.getLocation().distanceSquared(mob.getLocation())))
            .orElse(null);
    }

    private Player owner() {
        return stage.playersNear(mob.getLocation(), NOTICE_DISTANCE).stream()
            .filter(stage::vulnerable).filter(player -> hand(player) != null && !friends.contains(player.getUniqueId()))
            .min(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(mob.getLocation())))
            .orElse(null);
    }

    private Player nearestPlayer() {
        return stage.playersNear(mob.getLocation(), 24).stream()
            .min(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(mob.getLocation())))
            .orElse(null);
    }

    private static EquipmentSlot hand(Player player) {
        return player.getInventory().getItemInMainHand().getType() == Material.COOKIE ? EquipmentSlot.HAND
            : player.getInventory().getItemInOffHand().getType() == Material.COOKIE ? EquipmentSlot.OFF_HAND : null;
    }

    boolean carrying() {
        return mob.getEquipment().getItemInMainHand().getType() == Material.COOKIE;
    }

    /** Vom Schneeball getroffen: lässt den Keks fallen und trollt sich. */
    void startle(Player player) {
        if (carrying()) {
            mob.getEquipment().setItemInMainHand(null);
            mob.getWorld().dropItemNaturally(mob.getLocation(), new ItemStack(Material.COOKIE));
        }
        victim = player.getUniqueId();
        fleeUntil = Stage.now() + 5 * 20;
        restUntil = Stage.now() + REST_TICKS;
        Stage.sound(mob.getLocation(), Sound.ENTITY_FOX_HURT, 0.6f, 1.3f);
    }

    /** Süßbeeren machen ihn zutraulich, nach einer Minute bringt er etwas mit. */
    boolean befriend(Player player) {
        if (friend != null || carrying()) {
            return false;
        }
        friends.add(player.getUniqueId());
        friend = player.getUniqueId();
        findAt = Stage.now() + FIND_TICKS;
        Stage.particles(mob.getLocation().add(0, 0.8, 0), Particle.HEART, 5, 0.3);
        Stage.sound(mob.getLocation(), Sound.ENTITY_FOX_EAT, 0.6f, 1);
        return true;
    }
}
