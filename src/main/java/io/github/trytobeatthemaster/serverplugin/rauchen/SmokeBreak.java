package io.github.trytobeatthemaster.serverplugin.rauchen;

import io.github.trytobeatthemaster.serverplugin.kreaturen.Director;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Raid;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Raider;
import org.bukkit.entity.Villager;
import org.bukkit.util.Vector;

/**
 * Eine laufende Raucherpause. Erst gehen alle an ihren Platz, dann spielt der Ablauf aus {@link Script}. So lange ruht
 * das Gehirn der Dorfbewohner, damit der Kopf ruhig bleibt. Jeder Grund aufzuhören gibt sie sofort frei.
 */
public final class SmokeBreak {

    /** So lange stehen alle schon still, bevor das Gehirn ruht. Sonst liefe der letzte Schritt immer weiter. */
    private static final int SETTLE_TICKS = 8;
    private static final int REACH_TICKS = 15 * 20;
    /** Der Weg endet in der Mitte eines Blocks, bis in dessen Ecken sind es 0,71 */
    private static final double NEAR = 0.75;
    /** So weit stehen zwei auseinander, nah genug zum Feuergeben. Der Weg allein trifft das nur auf einen Block genau */
    static final double PAIR_DISTANCE = 1.35;
    private static final double PAIR_TOLERANCE = 0.1;
    /** So nah am ersten reicht dem zweiten auch, sein Platz ist oft nur an ihm vorbei zu erreichen */
    private static final double PAIR_CLOSE = 2;
    private static final double SHUFFLE = 0.05;
    private static final int SHUFFLE_TICKS = 50;
    private static final double WALK_SPEED = 0.55;
    private static final double SHOVED = 1.2;
    private static final int DANGER_RANGE = 10;
    /** Vor Plünderern laufen Dorfbewohner schon so früh weg */
    private static final int RAIDER_RANGE = 16;
    /** So weit um die Mitte eines Überfalls raucht niemand */
    private static final int RAID_RANGE = 96;
    private static final int TAKE_OUT = 10;
    /** In diesen Ticks berühren sich beide Zigaretten */
    private static final int TOUCH_FROM = 14;
    private static final int TOUCH_TO = 30;
    private static final int DANGER_CHECK = 10;
    private static final int PLAYER_RANGE = 6;
    /** Ab hier zieht es Dorfbewohner ins Bett */
    static final int BEDTIME = 12_000;
    static final int MORNING = 23_500;

    /** Ein Dorfbewohner in der Pause. */
    private static final class Smoker {
        final Villager villager;
        Location spot;
        /** Zigarette, erst ab dem Herausholen */
        Cigarette cigarette;
        Location stood;
        float yaw;
        float pitch;
        float gaze;
        int puffs;

        Smoker(Villager villager, Location spot) {
            this.villager = villager;
            this.spot = spot;
            this.yaw = villager.getEyeLocation().getYaw();
        }
    }

    private final SmokeModule module;
    private final Director director;
    private final List<Smoker> smokers;
    private final List<Beat> script;
    private final Player company;
    private final Consumer<End> done;
    private final int allPuffs;
    /** Zu zweit drehen sich beide um so viel zur selben offenen Seite, damit man die Gesichter sieht */
    private final float open;
    private final int length;
    private final int began = Bukkit.getCurrentTick();
    private int tick = -1;
    private int settled;
    private int shuffled;
    private boolean spoke;
    private boolean heard;
    private boolean over;

    /**
     * @param spots   Platz und Blickrichtung je Dorfbewohner
     * @param company Spieler, dem sich der Raucher zuwendet, sonst null
     */
    SmokeBreak(SmokeModule module, Director director, List<Villager> villagers, List<Location> spots, List<Beat> script,
               Player company, Consumer<End> done) {
        this.module = module;
        this.director = director;
        this.script = script;
        this.company = company;
        this.done = done;
        smokers = new ArrayList<>();
        for (int i = 0; i < villagers.size(); i++) {
            smokers.add(new Smoker(villagers.get(i), spots.get(i)));
        }
        Location first = spots.getFirst();
        open = spots.size() < 2 ? 0 : Location.normalizeYaw(first.getYaw() - yawTo(first, spots.getLast()));
        length = Script.length(script);
        allPuffs = Math.max(1, (int) script.stream().filter(beat -> beat.act() == Act.DRAW && beat.who() == 0).count());
    }

    public List<Villager> villagers() {
        return smokers.stream().map(smoker -> smoker.villager).toList();
    }

    public boolean running() {
        return !over;
    }

    public void cancel() {
        end(End.STOPPED);
    }

    Location spot() {
        return smokers.getFirst().spot;
    }

    boolean includes(Entity entity) {
        return smokers.stream().anyMatch(smoker -> smoker.villager.equals(entity));
    }

    /** Hat eine brennende Zigarette und kann Feuer geben. */
    boolean lit() {
        return !over && smokers.stream().anyMatch(smoker -> smoker.puffs > 0);
    }

    /** Es kam nicht dazu, oder es gab etwas zu sagen und niemand war nah genug. */
    boolean unnoticed() {
        return tick < 0 || spoke && !heard;
    }

    void begin() {
        for (Smoker smoker : smokers) {
            if (!director.assign(this, smoker.villager, new Director.Duty(() -> smoker.spot, NEAR, WALK_SPEED, null))) {
                end(End.LOST);
                return;
            }
        }
    }

    /** Jeden Tick. */
    void tick() {
        End reason = interruption();
        if (reason != null) {
            end(reason);
            return;
        }
        if (tick < 0) {
            approach();
            return;
        }
        for (Beat beat : script) {
            if (beat.covers(tick)) {
                play(beat, smokers.get(beat.who()), tick - beat.at());
            }
        }
        smokers.forEach(this::pose);
        if (++tick >= length) {
            end(End.FINISHED);
        }
    }

    private void approach() {
        joinFirst();
        boolean there = smokers.stream().allMatch(SmokeBreak::arrived);
        settled = there ? settled + 1 : 0;
        if (settled > SETTLE_TICKS && !shuffle()) {
            tick = 0;
            face();
            for (Smoker smoker : smokers) {
                module.calm(smoker.villager, true);
                smoker.stood = smoker.villager.getLocation();
                smoker.yaw = smoker.villager.getEyeLocation().getYaw();
            }
            module.log(this, "Pause beginnt mit " + smokers.size() + " nach " + (Bukkit.getCurrentTick() - began) / 20.0 + " s Weg, geplant " + length / 20.0 + " s");
        } else if (Bukkit.getCurrentTick() - began > REACH_TICKS) {
            end(End.UNREACHED);
        }
    }

    private static boolean arrived(Smoker smoker) {
        return Director.flatDistance(smoker.spot, smoker.villager.getLocation()) <= NEAR && smoker.villager.isOnGround();
    }

    /** Ist der zweite schon beim ersten, bleibt er dort. */
    private void joinFirst() {
        if (smokers.size() == 2 && arrived(smokers.getFirst()) && !arrived(smokers.getLast())) {
            Smoker second = smokers.getLast();
            Location here = second.villager.getLocation();
            double distance = here.distance(smokers.getFirst().villager.getLocation());
            if (distance < PAIR_CLOSE && distance > PAIR_DISTANCE / 2 && second.villager.isOnGround()) {
                second.spot = here.setRotation(second.spot.getYaw(), 0);
            }
        }
    }

    /** Der zweite rückt mit kleinen Schritten zurecht. false, wenn der Abstand stimmt oder nicht besser wird. */
    private boolean shuffle() {
        if (smokers.size() < 2 || ++shuffled > SHUFFLE_TICKS) {
            return false;
        }
        Location first = smokers.getFirst().villager.getLocation();
        Smoker second = smokers.getLast();
        Location here = second.villager.getLocation();
        Vector way = here.toVector().subtract(first.toVector()).setY(0);
        double missing = PAIR_DISTANCE - way.length();
        if (Math.abs(missing) <= PAIR_TOLERANCE || way.isZero()) {
            return false;
        }
        way.normalize();
        // Der Platz wandert mit, sonst schickte ihn die Regie zurück
        second.spot = here.clone().add(way.clone().multiply(missing)).setRotation(second.spot.getYaw(), 0);
        second.villager.setVelocity(way.multiply(Math.clamp(missing, -SHUFFLE, SHUFFLE))
            .setY(second.villager.getVelocity().getY()));
        return true;
    }

    /** Sie stehen nie genau auf ihrem Platz, deshalb richten sie sich erst hier zueinander oder zum Spieler aus. */
    private void face() {
        Location first = smokers.getFirst().spot;
        if (smokers.size() == 2) {
            Location second = smokers.getLast().spot;
            Location here = smokers.getFirst().villager.getLocation();
            Location there = smokers.getLast().villager.getLocation();
            first.setYaw(yawTo(here, there) + open);
            second.setYaw(yawTo(there, here) - open);
        } else if (company != null && company.getWorld() == first.getWorld()) {
            first.setYaw(yawTo(smokers.getFirst().villager.getLocation(), company.getLocation()));
        }
    }

    // ------------------------------------------------------------- Unterbrechen

    private End interruption() {
        for (Smoker smoker : smokers) {
            Villager villager = smoker.villager;
            if (!villager.isValid() || director.claimed(this, villager)
                || smoker.stood != null && smoker.stood.distanceSquared(villager.getLocation()) > SHOVED * SHOVED) {
                return End.LOST;
            }
            if (villager.isTrading()) {
                return End.CLICKED;
            }
            if (villager.getFireTicks() > 0) {
                return End.HURT;
            }
            if (villager.isInRain() || villager.isInWater()) {
                return End.RAIN;
            }
            if (villager.isSleeping()) {
                return End.NIGHT;
            }
        }
        if (bedtime(spot().getWorld().getTime())) {
            return End.NIGHT;
        }
        return Bukkit.getCurrentTick() % DANGER_CHECK == 0 && danger(spot()) ? End.DANGER : null;
    }

    static boolean bedtime(long time) {
        return time >= BEDTIME && time < MORNING;
    }

    /** Gegner in der Nähe oder ein Überfall auf das Dorf, auch schon während er sich ankündigt. */
    static boolean danger(Location spot) {
        Raid raid = spot.getWorld().locateNearestRaid(spot, RAID_RANGE);
        return raid != null && raid.getStatus() == Raid.RaidStatus.ONGOING
            || !spot.getWorld().getNearbyEntitiesByType(LivingEntity.class, spot, RAIDER_RANGE, 6,
                entity -> entity instanceof Enemy && entity.isValid() && (entity instanceof Raider
                    || entity.getLocation().distanceSquared(spot) < DANGER_RANGE * DANGER_RANGE)).isEmpty();
    }

    /** Alles zurücknehmen und genau einmal Bescheid geben. */
    void end(End reason) {
        if (over) {
            return;
        }
        over = true;
        for (Smoker smoker : smokers) {
            if (smoker.cigarette != null) {
                if (reason != End.FINISHED) {
                    Smoke.stamp(smoker.villager, smoker.villager.getLocation().toVector());
                }
                smoker.cigarette.remove();
            }
            module.voice().hush(smoker.villager);
            module.calm(smoker.villager, false);
            director.release(this, smoker.villager);
        }
        module.log(this, "Pause endet nach " + Math.max(0, tick) / 20.0 + " s: " + reason);
        module.ended(this, reason);
        done.accept(reason);
    }

    // --------------------------------------------------------------- Darstellen

    private void play(Beat beat, Smoker smoker, int ticks) {
        Villager villager = smoker.villager;
        Head head = Head.of(villager);
        float progress = (float) ticks / beat.ticks();
        if (ticks == 0) {
            module.log(this, "  " + tick / 20.0 + " s, Figur " + (beat.who() + 1) + ": " + beat.act()
                + (beat.saying() == null ? "" : " " + beat.saying().id()));
            start(beat, smoker, head);
        }
        Cigarette cigarette = smoker.cigarette;
        Speech speech = beat.saying() == null ? null : beat.saying().speech();
        smoker.pitch += ((speech == null ? beat.act().pitch(progress) : pitch(speech, ticks)) - smoker.pitch) * 0.25f;
        // Nach der Pointe schaut er wieder geradeaus
        turn(smoker, speech != null && ticks > speech.end() ? smoker.spot.getYaw() : wanted(beat.act(), smoker, beat.who()));
        if (speech != null && speech.cough() != null && speech.cough().covers(ticks)) {
            if (ticks == speech.cough().from()) {
                module.voice().cough(villager);
            }
            Smoke.coughSilently(villager.getWorld(), head, ticks - speech.cough().from());
        }
        if (cigarette == null) {
            return;
        }
        cigarette.glow(beat.act().glow(progress));
        switch (beat.act()) {
            case TAKE -> {
                if (ticks == TAKE_OUT) {
                    cigarette.move(Cigarette.Pose.MOUTH);
                }
            }
            case ACCEPT -> {
                if (ticks == TOUCH_FROM) {
                    Smoke.inhale(villager.getWorld(), head);
                }
                if (ticks >= TOUCH_FROM && ticks < TOUCH_TO && ticks % 4 == 0) {
                    Smoke.flame(villager.getWorld(), cigarette.tip(head));
                }
            }
            case LIGHT -> {
                if (ticks > 3 && ticks < beat.ticks() - 5 && ticks % 3 == 0) {
                    Smoke.flame(villager.getWorld(), cigarette.tip(head));
                }
            }
            case DRAW -> cigarette.burn(1 - (smoker.puffs - 1 + progress) / allPuffs);
            case EXHALE -> Smoke.exhale(villager.getWorld(), head, progress);
            case COUGH -> Smoke.cough(villager.getWorld(), head, ticks);
            case STAMP -> {
                if (ticks == beat.ticks() / 2) {
                    Smoke.stamp(villager, cigarette.tip(head));
                }
                if (ticks == beat.ticks() - 1) {
                    cigarette.remove();
                    smoker.cigarette = null;
                }
            }
            default -> { }
        }
    }

    private void start(Beat beat, Smoker smoker, Head head) {
        Villager villager = smoker.villager;
        if (beat.act() == Act.TAKE) {
            smoker.cigarette = new Cigarette(villager.getWorld(), head, module.helperKey(), Cigarette.Pose.HAND, 1);
        } else if (beat.act() == Act.OFFER) {
            offer(smoker, smokers.get(1 - beat.who()));
        } else if (smoker.cigarette != null) {
            smoker.cigarette.move(beat.act().atMouth() ? Cigarette.Pose.MOUTH
                : beat.act() == Act.STAMP ? Cigarette.Pose.GROUND : Cigarette.Pose.HAND);
        }
        switch (beat.act()) {
            case LIGHT -> Smoke.strike(villager.getWorld(), head);
            case DRAW -> {
                smoker.puffs++;
                Smoke.inhale(villager.getWorld(), head);
            }
            case EXHALE -> Smoke.blow(villager.getWorld(), head);
            case TALK -> {
                spoke = true;
                heard |= module.say(villager, beat.saying());
            }
            default -> { }
        }
    }

    /** Hält die eigene Glut an die Zigarette des anderen. Gerechnet wird mit der Haltung, wenn sich beide ansehen. */
    private static void offer(Smoker giver, Smoker taker) {
        if (giver.cigarette == null || taker.cigarette == null) {
            return;
        }
        Location here = giver.villager.getLocation();
        Location there = taker.villager.getLocation();
        giver.cigarette.offer(new Head(Head.of(giver.villager).neck(), yawTo(here, there), 0), taker.cigarette,
            new Head(Head.of(taker.villager).neck(), yawTo(there, here), Act.ACCEPT.pitch(0)));
    }

    private static float pitch(Speech speech, int ticks) {
        Speech.Span cough = speech.cough();
        return cough != null && cough.covers(ticks)
            ? Act.COUGH.pitch((float) (ticks - cough.from()) / (cough.to() - cough.from()))
            : Act.TALK.pitch(0) + speech.nod(ticks);
    }

    /** Wohin er in diesem Schritt schaut, als Drehung in Grad. */
    private float wanted(Act act, Smoker smoker, int who) {
        Location here = smoker.villager.getLocation();
        if (act.together() || act == Act.TALK) {
            if (smokers.size() > 1) {
                return yawTo(here, smokers.get(1 - who).villager.getLocation());
            }
            Player listener = listener(here);
            if (listener != null) {
                return yawTo(here, listener.getLocation());
            }
        }
        if (act == Act.REST) {
            return smoker.spot.getYaw() + smoker.gaze;
        }
        return smoker.spot.getYaw();
    }

    private Player listener(Location here) {
        if (company != null && company.isValid() && company.getWorld() == here.getWorld()
            && company.getLocation().distanceSquared(here) < 4 * PLAYER_RANGE * PLAYER_RANGE) {
            return company;
        }
        return here.getWorld().getNearbyPlayers(here, PLAYER_RANGE).stream().findFirst().orElse(null);
    }

    static float yawTo(Location from, Location to) {
        Vector way = to.toVector().subtract(from.toVector());
        return (float) Math.toDegrees(Math.atan2(-way.getX(), way.getZ()));
    }

    private static void turn(Smoker smoker, float wanted) {
        float way = Location.normalizeYaw(wanted - smoker.yaw);
        smoker.yaw = Location.normalizeYaw(smoker.yaw + Math.clamp(way * 0.2f, -9, 9));
    }

    /** Auch zwischen den Schritten bleibt er ruhig stehen und schaut ein wenig umher. */
    private void pose(Smoker smoker) {
        int who = smokers.indexOf(smoker);
        if (script.stream().noneMatch(beat -> beat.who() == who && beat.covers(tick))) {
            if (tick % 40 == 0) {
                smoker.gaze = ThreadLocalRandom.current().nextFloat(-14, 14);
            }
            smoker.pitch += (Act.REST.pitch(0) - smoker.pitch) * 0.15f;
            turn(smoker, wanted(Act.REST, smoker, who));
            if (smoker.cigarette != null && smoker.puffs > 0) {
                smoker.cigarette.move(Cigarette.Pose.HAND);
            }
        }
        smoker.villager.setRotation(smoker.yaw, smoker.pitch);
        if (smoker.cigarette != null) {
            Head head = Head.of(smoker.villager);
            smoker.cigarette.follow(smoker.villager.getWorld(), head);
            if (smoker.puffs > 0 && tick % 14 == 0) {
                Smoke.wisp(smoker.villager.getWorld(), smoker.cigarette.tip(head));
            }
        }
    }
}
