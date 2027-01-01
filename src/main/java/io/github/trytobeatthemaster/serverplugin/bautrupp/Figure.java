package io.github.trytobeatthemaster.serverplugin.bautrupp;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Eine Figur ohne eigene KI, meist ein Villager mit Weihnachtsmütze. Wird Tick für Tick geführt,
 * damit sie nirgends hängen bleibt. Positionen sind relativ zur Mitte der Baustelle.
 */
public final class Figure implements Hand {

    private static final double WALK_SPEED = 0.17;
    private static final double CLIMB_SPEED = 0.3;
    private static final int HOP_TICKS = 6;
    private static final Villager.Profession[] JOBS = {Villager.Profession.MASON, Villager.Profession.TOOLSMITH,
        Villager.Profession.FARMER, Villager.Profession.FLETCHER, Villager.Profession.LIBRARIAN,
        Villager.Profession.BUTCHER, Villager.Profession.SHEPHERD, Villager.Profession.CARTOGRAPHER};

    private final Ground site;
    private final LivingEntity body;
    private final List<BlockDisplay> hat = new ArrayList<>();
    private final Deque<Pos> path = new ArrayDeque<>();
    private double x;
    private double y;
    private double z;
    private float yaw;
    private int hop;

    private Figure(Ground site, LivingEntity body, double x, double y, double z, float yaw) {
        this.site = site;
        this.body = body;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
    }

    // ---------------------------------------------------------------- Erschaffen

    public static Figure villager(Ground site, double x, double y, double z, float yaw, boolean child, double scale, Material hatColor) {
        Villager villager = site.world().spawn(site.at(x, y, z, yaw), Villager.class, spawned -> {
            calm(spawned);
            spawned.setVillagerType(Villager.Type.SNOW);
            if (child) {
                spawned.setBaby();
                spawned.setAgeLock(true);
            } else {
                spawned.setAdult();
                spawned.setProfession(JOBS[ThreadLocalRandom.current().nextInt(JOBS.length)]);
                spawned.setVillagerLevel(1 + ThreadLocalRandom.current().nextInt(5));
            }
            scale(spawned, scale);
        });
        Figure figure = new Figure(site, villager, x, y, z, yaw);
        if (hatColor != null) {
            figure.wearHat(hatColor, (float) (scale * (child ? 0.75 : 1)));
        }
        return figure;
    }

    public static <T extends Mob> Figure animal(Ground site, Class<T> type, double x, double y, double z, float yaw,
                                         java.util.function.Consumer<T> setup) {
        T mob = site.world().spawn(site.at(x, y, z, yaw), type, spawned -> {
            calm(spawned);
            setup.accept(spawned);
        });
        return new Figure(site, mob, x, y, z, yaw);
    }

    /** Solche Figuren sind unverwundbar und werden nie mit der Welt gespeichert. */
    private static void calm(Mob mob) {
        mob.setAI(false);
        mob.setSilent(true);
        mob.setInvulnerable(true);
        mob.setCollidable(false);
        mob.setCanPickupItems(false);
        mob.setPersistent(false);
    }

    private static void scale(LivingEntity entity, double scale) {
        var attribute = entity.getAttribute(Attribute.SCALE);
        if (scale != 1 && attribute != null) {
            attribute.setBaseValue(scale);
        }
    }

    private void wearHat(Material color, float size) {
        hatPiece(Material.WHITE_WOOL, 0.56f * size, 0.14f * size, -0.14f * size);
        hatPiece(color, 0.44f * size, 0.26f * size, 0);
        hatPiece(color, 0.26f * size, 0.2f * size, 0.26f * size);
        hatPiece(Material.WHITE_WOOL, 0.17f * size, 0.17f * size, 0.46f * size);
    }

    /** Die Mützenteile reiten auf dem Villager, so folgen sie ihm von selbst. */
    private void hatPiece(Material material, float width, float height, float offset) {
        BlockDisplay piece = site.world().spawn(body.getLocation(), BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(material.createBlockData());
            display.setTeleportDuration(3);
            display.setTransformation(new Transformation(new Vector3f(-width / 2, offset, -width / 2), new Quaternionf(),
                new Vector3f(width, height, width), new Quaternionf()));
        });
        body.addPassenger(piece);
        hat.add(piece);
    }

    // ------------------------------------------------------------------- Bewegen

    /** Schickt die Figur über das fertige Wegenetz. */
    @Override
    public void walk(Collection<Pos> route) {
        path.clear();
        path.addAll(route);
    }

    @Override
    public boolean isWalking() {
        return !path.isEmpty();
    }

    /** Ein Schritt auf dem Wegenetz. */
    @Override
    public void stroll() {
        Pos next = path.peek();
        if (next != null && glide(next.x(), next.z(), WALK_SPEED, 1)) {
            path.poll();
        } else if (next == null && hop > 0) {
            move();
        }
    }

    /** Geht geradewegs auf einen Punkt zu, auch über noch unebenes Gelände. Liefert true bei Ankunft. */
    @Override
    public boolean glide(double toX, double toZ, double speed, double ground) {
        double dx = toX - x;
        double dz = toZ - z;
        double distance = Math.hypot(dx, dz);
        boolean arrived = distance <= speed;
        x = arrived ? toX : x + dx / distance * speed;
        z = arrived ? toZ : z + dz / distance * speed;
        y += Math.clamp(ground - y, -CLIMB_SPEED, CLIMB_SPEED);
        if (distance > 0.02) {
            yaw = yaw(dx, dz);
        }
        move();
        return arrived;
    }

    public void place(double toX, double toY, double toZ, float newYaw) {
        x = toX;
        y = toY;
        z = toZ;
        yaw = newYaw;
        move();
    }

    @Override
    public void lookAt(double toX, double toZ) {
        if (Math.hypot(toX - x, toZ - z) > 0.1) {
            yaw = yaw(toX - x, toZ - z);
            move();
        }
    }

    /** Kleiner Hüpfer, etwa beim Anpacken. */
    @Override
    public void hop() {
        hop = HOP_TICKS;
    }

    private void move() {
        double lift = hop > 0 ? 0.35 * Math.sin(Math.PI * hop-- / HOP_TICKS) : 0;
        body.teleport(site.at(x, y + lift, z, yaw));
        for (BlockDisplay piece : hat) {
            piece.setRotation(yaw, 0);
        }
    }

    public static float yaw(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    // ------------------------------------------------------------------ Abfragen

    @Override
    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    @Override
    public double z() {
        return z;
    }

    @Override
    public void carry(Material item) {
        var equipment = body.getEquipment();
        if (equipment != null) {
            equipment.setItemInMainHand(item == null ? null : new ItemStack(item));
        }
    }

    @Override
    public LivingEntity body() {
        return body;
    }

    @Override
    public Location head() {
        return site.at(x, y + 1.6, z, yaw);
    }

    @Override
    public boolean isGone() {
        return !body.isValid();
    }

    public void remove() {
        hat.forEach(Entity::remove);
        body.eject();
        body.remove();
    }
}
