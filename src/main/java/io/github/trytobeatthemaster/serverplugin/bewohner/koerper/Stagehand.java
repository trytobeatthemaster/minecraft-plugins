package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import com.destroystokyo.paper.entity.Pathfinder;
import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pace;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Bubbles;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Director;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Layer;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * Einziger Weg, einen Bewohner zu bewegen und etwas zeigen zu lassen. Alle Aufrufe dürfen in jedem Takt wiederholt
 * werden, sie tun nur etwas, wenn sich etwas ändert. {@link #release} nimmt alles zurück.
 */
public final class Stagehand {

    /** STUCK: Er kommt nicht voran. UNREACHABLE: Es führt kein Weg hin. */
    public enum Walk { RUNNING, THERE, STUCK, UNREACHABLE }

    public static final double STROLL = 0.5;
    public static final double HURRY = 0.8;

    private static final int SEEN_FROM = 48;
    private static final int CHECK_TICKS = 40;
    private static final int MAX_STALLS = 3;
    private static final double SAME_GOAL_SQUARED = 2.25;
    private static final double FAR = 16;
    /** So viel näher muss ein Teilstück mindestens bringen */
    private static final double WORTH_IT = 6;
    private static final double DETOUR_MIN = 3;
    private static final int MAX_MISSES = 6;
    private static final double NEW_GOAL_SQUARED = 64;
    private static final double AT_END = 1.2;
    /** Neben einer Treppe liegt das Ende des Weges vielleicht genau unter ihm */
    private static final double LEVEL = 1.5;
    private static final int PROP_TICKS = 60;
    private static final double SLIP = 0.2;
    private static final int SLIP_TICKS = 8;
    private static final int AWAKE_TICKS = 80;

    private final Villager villager;
    private final Director director;
    private final Bubbles bubbles;
    private final Pace pace;
    private final Doors doors;
    private Location target;
    /** Bis dahin reicht der gefundene Weg */
    private Location end;
    private boolean aside;
    /** Wohin er im Ganzen will, wie nah er schon war und wie oft die Suche seitdem nichts fand */
    private Location aim;
    private double nearest;
    private int misses;
    private boolean detour;
    private Location progress;
    private int progressAt;
    private int stalls;
    private Vector slip;
    private int slipUntil;
    private int searchAt;
    private int awakeUntil;
    private boolean standing;
    private Supplier<Location> facing;
    private Pose pose = Pose.GERADEAUS;
    private float yaw;
    private Material prop;
    private int propAt;

    public Stagehand(Villager villager, Director director, Bubbles bubbles, Pace pace, Doors doors) {
        this.villager = villager;
        this.director = director;
        this.bubbles = bubbles;
        this.pace = pace;
        this.doors = doors;
    }

    public Villager villager() {
        return villager;
    }

    // ----------------------------------------------------------------- Laufen

    /** In jedem Takt aufrufen, bis etwas anderes als RUNNING kommt. Das Ziel darf sich bewegen. */
    public Walk walk(Location goal, double near, double speed) {
        Location here = villager.getLocation();
        double distance = goal.getWorld() == here.getWorld() ? Director.flatDistance(here, goal) : Double.MAX_VALUE;
        if (distance <= near && (standing || inTheOpen(goal))) {
            stand();
            return Walk.THERE;
        }
        if (!goal.isWorldLoaded() || !goal.isChunkLoaded() || distance == Double.MAX_VALUE) {
            return Walk.UNREACHABLE;
        }
        int now = Bukkit.getCurrentTick();
        keepAwake(now);
        if (now < slipUntil) {
            villager.setVelocity(slip.clone().setY(villager.getVelocity().getY()));
            return Walk.RUNNING;
        }
        if (target != null && target.distanceSquared(goal) <= SAME_GOAL_SQUARED
            && Director.flatDistance(here, end) <= AT_END && Math.abs(here.getY() - end.getY()) < LEVEL) {
            if (Director.flatDistance(end, goal) <= near + 1) {
                // Näher führt kein Weg, zum Beispiel ans Lagerfeuer oder zum Tier hinter dem Zaun
                stand();
                return Walk.THERE;
            }
            // Ende eines Teilstücks
            target = null;
        } else if (standing) {
            target = null;
        }
        if (target == null || target.distanceSquared(goal) > SAME_GOAL_SQUARED) {
            return now >= searchAt && pace.search() ? search(goal, near, speed, distance, now) : Walk.RUNNING;
        }
        Pathfinder.PathResult path = villager.getPathfinder().getCurrentPath();
        doors.pass(villager, path == null ? null : path.getNextPoint(), now);
        return now - progressAt >= CHECK_TICKS ? check(here, speed, now) : Walk.RUNNING;
    }

    /** Nah genug zählt nicht, wenn noch eine Hauswand dazwischen steht. */
    private boolean inTheOpen(Location goal) {
        Location eye = villager.getEyeLocation();
        Vector way = goal.clone().add(0, 1, 0).subtract(eye).toVector();
        if (way.lengthSquared() < 1) {
            return true;
        }
        RayTraceResult wall = eye.getWorld().rayTraceBlocks(eye, way, way.length(), FluidCollisionMode.NEVER, true);
        // Glocke, Bett oder Ofen am Ziel selbst sind keine Wand
        return wall == null || wall.getHitBlock().getLocation().toCenterLocation().distanceSquared(goal) < 2.5;
    }

    /**
     * Ab 32 Blöcken Abstand zu allen Spielern hält der Server Villager an, außer auf ihnen liegt eine Wirkung. Glück ist
     * bei ihnen folgenlos, unsichtbar und läuft von selbst ab.
     */
    private void keepAwake(int now) {
        if (now >= awakeUntil) {
            awakeUntil = now + AWAKE_TICKS / 2;
            villager.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, AWAKE_TICKS, 0, true, false, false));
        }
    }

    private Walk search(Location goal, double near, double speed, double distance, int now) {
        searchAt = now + 10;
        Location here = villager.getLocation();
        if (aim == null || aim.getWorld() != goal.getWorld() || aim.distanceSquared(goal) > NEW_GOAL_SQUARED) {
            aim = goal.clone();
            nearest = distance;
            misses = 0;
            detour = false;
        } else if (distance < nearest - WORTH_IT) {
            nearest = distance;
            misses = 0;
        }
        Location via = detour ? towards(here, goal) : goal;
        Pathfinder.PathResult path = via == null ? null : villager.getPathfinder().findPath(via);
        if (path == null && !villager.isOnGround() && ++misses < MAX_MISSES) {
            // Mitten im Sprung gibt es keinen Weg. Wer an einer Leiter hängt, bleibt aber dort
            return Walk.RUNNING;
        }
        Location last = path == null ? null : path.getFinalPoint();
        boolean useful = last != null && (detour
            ? Director.flatDistance(here, last) > DETOUR_MIN
            : path.canReachFinalPoint() || Director.flatDistance(last, goal) <= near + 1
                || distance > FAR && Director.flatDistance(last, goal) < distance - WORTH_IT);
        if (!useful) {
            if (++misses >= MAX_MISSES) {
                return Walk.UNREACHABLE;
            }
            // Weit weg über ein Zwischenziel wie Vanilla, aus der Nähe hilft oft schon ein Schritt daneben
            detour = distance > FAR;
            if (!detour && stepAside(here, speed)) {
                target = goal.clone();
                end = target;
                standing = false;
                progress = here;
                progressAt = now;
            }
            return Walk.RUNNING;
        }
        detour = false;
        if (target == null) {
            progress = here;
            progressAt = now;
        }
        target = goal.clone();
        end = last;
        standing = false;
        villager.getPathfinder().moveTo(path, speed);
        head(end, speed);
        return Walk.RUNNING;
    }

    /** Ein begehbarer Punkt grob in Richtung des Ziels. */
    private static Location towards(Location here, Location goal) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double angle = Math.atan2(goal.getZ() - here.getZ(), goal.getX() - here.getX()) + random.nextDouble(-1.4, 1.4);
        double length = random.nextDouble(7, 14);
        return Stage.ground(here, here.getX() + length * Math.cos(angle), here.getZ() + length * Math.sin(angle), 5);
    }

    private void head(Location to, double speed) {
        director.assign(this, villager, new Director.Duty(() -> to, AT_END, speed, null));
    }

    /** Kommt er voran? Erst neu suchen, dann einen Schritt zur Seite, dann aufgeben. Nie teleportieren. */
    private Walk check(Location here, double speed, int now) {
        boolean stalled = here.distanceSquared(progress) < 0.25;
        progress = here;
        progressAt = now;
        if (aside) {
            aside = false;
            target = null;
            return Walk.RUNNING;
        }
        if (!stalled) {
            stalls = 0;
            return Walk.RUNNING;
        }
        stalls++;
        if (stalls >= MAX_STALLS) {
            return Walk.STUCK;
        }
        if (stalls == 1) {
            slip(here, now);
            target = null;
            return Walk.RUNNING;
        }
        stepAside(here, speed);
        return Walk.RUNNING;
    }

    /** Hängt er mit der Schulter an einem Türpfosten oder auf einer Mauer, rutscht er ein Stück zur Seite. */
    private void slip(Location here, int now) {
        Pathfinder.PathResult path = villager.getPathfinder().getCurrentPath();
        Location next = path == null ? null : path.getNextPoint();
        if (next == null || !villager.isOnGround() || next.distanceSquared(here) < 0.01) {
            return;
        }
        Vector way = new Vector(next.getBlockX() + 0.5 - here.getX(), 0, next.getBlockZ() + 0.5 - here.getZ());
        Vector side = Math.abs(way.getX()) > Math.abs(way.getZ()) ? new Vector(0, 0, way.getZ()) : new Vector(way.getX(), 0, 0);
        // Geht es schnurgerade nicht weiter, zum Beispiel unter einem Vordach, dann ein Stück zurück
        Vector away = side.length() > 0.15 ? side.normalize() : way.normalize().multiply(-1);
        if (Stage.ground(here, here.getX() + away.getX(), here.getZ() + away.getZ(), 2) != null) {
            slip = away.multiply(SLIP);
            slipUntil = now + SLIP_TICKS;
        }
    }

    private boolean stepAside(Location here, double speed) {
        double angle = ThreadLocalRandom.current().nextDouble(2 * Math.PI);
        Location step = Stage.ground(here, here.getX() + 2 * Math.cos(angle), here.getZ() + 2 * Math.sin(angle), 1);
        if (step == null) {
            return false;
        }
        aside = true;
        head(step, speed);
        return true;
    }

    /** Bleibt stehen, Blick wie zuletzt gewünscht. */
    public void stand() {
        if (!standing) {
            standing = true;
            stalls = 0;
            yaw = villager.getYaw();
            director.assign(this, villager, new Director.Duty(() -> null, 0, 1, this::gaze));
        }
    }

    /** Ein kleiner Hüpfer im Stehen. */
    void hop() {
        if (villager.isOnGround()) {
            villager.setVelocity(villager.getVelocity().setY(0.32));
        }
    }

    /** Wie {@link #walk}, als Zustand für eine Handlung. null: Er ist da. */
    Body.Status approach(Location goal, double near, double speed) {
        return switch (walk(goal, near, speed)) {
            case RUNNING -> Body.Status.RUNNING;
            case THERE -> null;
            case STUCK, UNREACHABLE -> Body.Status.failed(Reason.UNREACHABLE);
        };
    }

    // ------------------------------------------------------------ Körpersprache

    /** Schaut dorthin, solange er steht. null: geradeaus. */
    public void look(Supplier<Location> facing) {
        this.facing = facing;
    }

    public void lookAt(LivingEntity target) {
        look(target::getEyeLocation);
    }

    public void pose(Pose pose) {
        this.pose = pose;
    }

    private Location gaze() {
        Location eye = villager.getEyeLocation();
        Location at = facing == null ? null : facing.get();
        eye.setYaw(yaw);
        eye.setPitch(0);
        if (at != null && at.getWorld() == eye.getWorld() && at.distanceSquared(eye) > 0.01) {
            eye.setDirection(at.toVector().subtract(eye.toVector()));
        }
        int now = Bukkit.getCurrentTick();
        switch (pose) {
            case HOCH -> eye.setPitch(-35);
            case RUNTER -> eye.setPitch(40);
            case UMSCHAUEN -> eye.setYaw(eye.getYaw() + (float) (55 * Math.sin(now / 25.0)));
            case WISCHEN -> {
                eye.setYaw(eye.getYaw() + (float) (35 * Math.sin(now / 4.0)));
                eye.setPitch(45);
            }
            case NICKEN -> eye.setPitch(eye.getPitch() + (now % 70 < 24 ? (float) (22 * Math.abs(Math.sin(now % 70 / 4.0))) : 0));
            case GERADEAUS -> { }
        }
        return eye.add(eye.getDirection().multiply(4));
    }

    /** Zeigt etwas in den Armen. Auf dem Server bleiben sie leer, es kann also nichts fallen oder verloren gehen. */
    public void hold(Material item) {
        int now = Bukkit.getCurrentTick();
        // Wer neu dazukommt, sieht sonst leere Hände
        if (item != prop || item != null && now - propAt >= PROP_TICKS) {
            prop = item;
            propAt = now;
            show(item == null ? villager.getEquipment().getItemInMainHand() : new ItemStack(item));
        }
    }

    private void show(ItemStack item) {
        for (Player player : villager.getWorld().getNearbyPlayers(villager.getLocation(), SEEN_FROM)) {
            player.sendEquipmentChange(villager, EquipmentSlot.HAND, item);
        }
    }

    /** Beiläufig, nur für Leute, die länger nichts gehört haben. */
    public void say(String name, String text) {
        bubbles.speak(villager, Layer.EVERYDAY, name, text, bubbles.audience(villager));
    }

    public Bubbles bubbles() {
        return bubbles;
    }

    public void sound(Sound sound, float volume, float pitch) {
        villager.getWorld().playSound(villager.getLocation(), sound, SoundCategory.NEUTRAL, volume, pitch);
    }

    public void particles(Particle particle, int count) {
        particles(particle, count, null);
    }

    /** @param at null: vor seinem Gesicht */
    public void particles(Particle particle, int count, Location at) {
        if (particle == Particle.ITEM) {
            if (prop != null) {
                villager.getWorld().spawnParticle(particle, front(), count, 0.1, 0.1, 0.1, 0.03, new ItemStack(prop));
            }
        } else if (particle.getDataType() == Void.class) {
            villager.getWorld().spawnParticle(particle, at == null ? front() : at, count, 0.2, 0.2, 0.2, 0.01);
        }
    }

    private Location front() {
        Location eye = villager.getEyeLocation();
        // Im Stehen zeigt die Drehung des Körpers dorthin, wo sein Gehirn hinwill, nicht dorthin, wo er hinschaut
        Vector way = standing ? gaze().subtract(eye).toVector() : eye.getDirection();
        way.setY(0);
        return eye.add(way.isZero() ? way : way.normalize().multiply(0.5)).subtract(0, 0.4, 0);
    }

    // -------------------------------------------------------------- Rückgabe

    /** Immer am Ende, egal warum: Danach ist er wieder ein ganz normaler Villager. Mehrfach aufrufen schadet nicht. */
    public void release() {
        director.release(this, villager);
        if (prop != null && villager.isValid()) {
            hold(null);
        }
        prop = null;
        target = null;
        standing = false;
        aside = false;
        aim = null;
        stalls = 0;
        slipUntil = 0;
        facing = null;
        pose = Pose.GERADEAUS;
    }
}
