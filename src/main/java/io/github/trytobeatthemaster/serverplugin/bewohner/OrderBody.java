package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.auftrag.Action;
import io.github.trytobeatthemaster.serverplugin.auftrag.Assignment;
import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;
import io.github.trytobeatthemaster.serverplugin.auftrag.Spot;
import io.github.trytobeatthemaster.serverplugin.auftrag.Step;
import io.github.trytobeatthemaster.serverplugin.auftrag.Target;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Route;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand.Walk;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Manner;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Objections;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Remark;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Request;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Section;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Bubbles;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.memory.MemoryKey;
import org.bukkit.util.Vector;

/** So führt ein Bewohner die Schritte eines Auftrags aus. Wege, Tempo und Haltung sind seine Sache, siehe {@link Manner}. */
final class OrderBody implements Body {

    /** Kämpfen kann kein Dorfbewohner. Sammeln, Bringen und Bauen kommen mit den Siedlungen dazu, siehe {@link Labour}. */
    static final Set<Skill> SKILLS = Set.of(Skill.GO, Skill.FOLLOW, Skill.LEAD, Skill.GUARD, Skill.STAY, Skill.SAY, Skill.SHOW,
        Skill.GESTURE, Skill.LOOK, Skill.SEARCH, Skill.HIDE, Skill.FLEE, Skill.GATHER, Skill.MARK);
    /** Dabei ist er unterwegs und bleibt stehen, wenn ihn jemand anspricht. */
    private static final Set<Skill> MOVING = Set.of(Skill.GO, Skill.FOLLOW, Skill.LEAD, Skill.GUARD, Skill.SEARCH);

    private static final double NEAR = 2;
    private static final double BEING_NEAR = 2.8;
    private static final double LEAD_LIMIT = 9;
    private static final double LEAD_AGAIN = 6;
    private static final int CALL_AFTER = 6 * 20;
    private static final int CALL_EVERY = 12 * 20;
    private static final int FETCH_AFTER = 20 * 20;
    private static final double FETCH_REACH = 40;
    /** So lange wartet er auf jemanden, der gerade nicht da ist oder unerreichbar steht. */
    private static final int GRACE = 20 * 20;
    private static final double[] CIRCLES = {2.8, 4.4};
    private static final int SEATS = 8;
    private static final int LOOK_TICKS = 40;
    private static final int GESTURE_TICKS = 40;
    private static final int PATROL = 5;
    private static final int PATROL_PAUSE = 100;
    private static final int SEARCH_PAUSE = 45;
    private static final double GOLDEN_ANGLE = 2.4;
    private static final double FACES = 8;
    private static final int PEER_TICKS = 20;
    private static final int WARN_TICKS = 20 * 20;
    private static final double GOLEM_REACH = 24;
    private static final int FREEZE_LIMIT = 15 * 20;
    private static final double[] COVER_RINGS = {5, 9, 13};
    private static final int COVER_ANGLES = 12;
    private static final double[] FLIGHT_ANGLES = {0, 0.6, -0.6, 1.2, -1.2, 1.9, -1.9};

    private final Residents residents;
    private final Resident resident;
    private final Villager villager;
    private final Stagehand hand;
    private final Route route;
    private Assignment order;
    private Manner manner;
    /** Bleibt bis zum Ende des Auftrags zu sehen */
    private Material prop;
    private Target pointedAt;
    private boolean moving;
    private int peerAt;
    private int warnAt;
    private int frozenSince;
    private LivingEntity threat;
    /** Ohne Bett und Glocke: Von hier brach er auf, hierhin kommt er zurück */
    private Location origin;

    OrderBody(Residents residents, Resident resident) {
        this.residents = residents;
        this.resident = resident;
        this.villager = resident.villager();
        this.hand = resident.hand();
        this.route = new Route(hand);
    }

    @Override
    public Act begin(Action action, Assignment assignment) {
        if (assignment != order) {
            order = assignment;
            origin = origin == null ? villager.getLocation() : origin;
            manner = Manner.of(resident.mind());
            prop = null;
            pointedAt = null;
            resident.seat = null;
            resident.companion = null;
        }
        moving = MOVING.contains(action.skill());
        route.restart();
        threat = null;
        frozenSince = 0;
        Act act = switch (action) {
            case Action.Go(Target to, Action.Pace pace) -> () -> go(to, pace);
            case Action.Follow(Target whom) -> new Following(whom);
            case Action.Lead(Target whom, Target to) -> new Leading(whom, to);
            case Action.Guard(Target what, double radius) -> new Rounds(what, Math.max(3, radius * 0.7), true);
            case Action.Search(Target around, double radius) -> new Rounds(around, radius, false);
            case Action.Stay() -> this::idle;
            case Action.Say(String text, Target to) -> new Speech(text, to);
            case Action.Show(String item) -> () -> show(item);
            case Action.Gesticulate(Action.Gesture gesture) -> new Gesticulation(gesture);
            case Action.Look(Target at) -> new Glance(at);
            case Action.Hide(Target from) -> new Hiding(from);
            case Action.Flee(Target from) -> new Fleeing(from);
            case Action.Gather(Target around) -> new Circle(around);
            default -> work(action);
        };
        // Bei der Arbeit bestimmt sie selbst, was er in der Hand hat
        boolean works = switch (action.skill()) {
            case COLLECT, BRING, BUILD -> true;
            default -> false;
        };
        return new Act() {
            @Override
            public Status tick() {
                if (!works) {
                    hand.hold(prop);
                }
                return act.tick();
            }

            @Override
            public void stop() {
                moving = false;
                act.stop();
                hand.pose(Pose.GERADEAUS);
                hand.look(null);
            }
        };
    }

    private Act work(Action action) {
        Act act = residents.labour().begin(action, resident);
        return act == null ? () -> Status.failed(Reason.UNABLE) : act;
    }

    /** Geht gerade, würde für ein Gespräch also anhalten müssen. */
    boolean moving() {
        return moving;
    }

    // ------------------------------------------------------------------ Wege

    private Status go(Target to, Action.Pace pace) {
        Location goal = where(to);
        if (goal == null) {
            return Status.failed(Reason.TARGET_GONE);
        }
        Status wary = wary();
        return wary != null ? wary : walk(goal, being(to) == null ? NEAR : BEING_NEAR, speed(pace));
    }

    private Status walk(Location goal, double near, double speed) {
        return switch (route.walk(goal, near, speed)) {
            case RUNNING -> Status.RUNNING;
            case THERE -> Status.DONE;
            case STUCK, UNREACHABLE -> {
                remark(Remark.LOST_WAY);
                yield Status.failed(Reason.UNREACHABLE);
            }
        };
    }

    private double speed(Action.Pace pace) {
        return manner.pace() * switch (pace) {
            case SLOW -> 0.4;
            case NORMAL -> Stagehand.STROLL;
            case FAST -> Stagehand.HURRY;
        };
    }

    /**
     * Schaut sich unterwegs nach Gegnern um. Ängstliche bleiben stehen, bis die Luft rein ist, Mutige warnen nur.
     *
     * @return null, wenn er weitergehen kann
     */
    private Status wary() {
        int now = Bukkit.getCurrentTick();
        if (now >= peerAt) {
            peerAt = now + PEER_TICKS;
            threat = Senses.threat(villager, manner.alarm() > 0 ? manner.alarm() : 12);
            if (threat != null) {
                warn(now);
            }
        }
        if (threat == null || manner.alarm() == 0) {
            frozenSince = 0;
            return null;
        }
        if (frozenSince == 0) {
            frozenSince = now;
        }
        hand.stand();
        hand.lookAt(threat);
        return now - frozenSince > FREEZE_LIMIT ? Status.failed(Reason.DANGER) : Status.RUNNING;
    }

    private void warn(int now) {
        if (now < warnAt) {
            return;
        }
        warnAt = now + WARN_TICKS;
        say(Remark.ENEMY);
        for (IronGolem golem : villager.getWorld().getNearbyEntitiesByType(IronGolem.class, villager.getLocation(), GOLEM_REACH)) {
            if (golem.getTarget() == null && !golem.isPlayerCreated()) {
                golem.setTarget(threat);
            }
        }
    }

    /** Beiläufig, nur wer gern redet. */
    private void remark(Remark remark) {
        if (manner.chatty()) {
            say(remark);
        }
    }

    private void say(Remark remark) {
        residents.hearing().speak(resident, remark.line(resident.mind(), ThreadLocalRandom.current()), null, order.rank());
    }

    /** Jemand, mit dem er unterwegs ist. "spieler" meint bis zum Schluss denselben, solange der da ist. */
    private final class Companion {
        private final Target who;
        private Entity current;
        private int missingSince;

        Companion(Target who) {
            this.who = who;
        }

        /** null, solange er fehlt. */
        Entity get() {
            if (current == null || !present(current)) {
                current = being(who);
            }
            missingSince = current != null ? 0 : missingSince == 0 ? Bukkit.getCurrentTick() : missingSince;
            return current;
        }

        /** Wartet noch etwas, ob er zurückkommt. */
        Status missing() {
            hand.stand();
            hand.look(null);
            hand.pose(Pose.UMSCHAUEN);
            return Bukkit.getCurrentTick() - missingSince > GRACE ? Status.failed(Reason.TARGET_GONE) : Status.RUNNING;
        }

        double company() {
            return Manner.company(current instanceof Player ? resident.mind().bonds().standing(current.getUniqueId()) : Standing.BEKANNT);
        }
    }

    private final class Following implements Act {
        private final Companion companion;
        private boolean close;
        private int blockedSince;

        Following(Target whom) {
            companion = new Companion(whom);
        }

        @Override
        public Status tick() {
            Entity whom = companion.get();
            if (whom == null) {
                return companion.missing();
            }
            hand.pose(Pose.GERADEAUS);
            Location at = whom.getLocation();
            if (at.distance(home()) > Objections.LEASH && villager.getLocation().distance(home()) > Objections.LEASH - 8) {
                say(Remark.TOO_FAR);
                return Status.failed(Reason.REFUSES);
            }
            double distance = at.distance(villager.getLocation());
            // Spielraum, sonst trippelt er bei jeder Bewegung nach
            close = distance <= companion.company() + (close ? 1.5 : 0);
            if (close) {
                blockedSince = 0;
                hand.stand();
                hand.look(() -> eyes(whom));
                return Status.RUNNING;
            }
            Status wary = wary();
            if (wary != null) {
                return wary;
            }
            int now = Bukkit.getCurrentTick();
            if (route.walk(at, companion.company(), distance > 9 ? Stagehand.HURRY : speed(Action.Pace.NORMAL)) == Walk.UNREACHABLE) {
                // Wer springt, fliegt oder klettert, ist nur kurz unerreichbar
                blockedSince = blockedSince == 0 ? now : blockedSince;
            }
            return blockedSince > 0 && now - blockedSince > GRACE ? Status.failed(Reason.UNREACHABLE) : Status.RUNNING;
        }
    }

    /** Geht voraus. Bleibt der andere zurück, wartet er, ruft und holt ihn schließlich ab. */
    private final class Leading implements Act {
        private final Companion companion;
        private final Target to;
        private int apartSince;
        private int callAt;
        private boolean fetching;

        Leading(Target whom, Target to) {
            companion = new Companion(whom);
            this.to = to;
        }

        @Override
        public Status tick() {
            Location goal = where(to);
            if (goal == null) {
                return Status.failed(Reason.TARGET_GONE);
            }
            Entity whom = companion.get();
            if (whom == null) {
                return companion.missing();
            }
            Status wary = wary();
            if (wary != null) {
                return wary;
            }
            hand.pose(Pose.GERADEAUS);
            int now = Bukkit.getCurrentTick();
            double distance = whom.getLocation().distance(villager.getLocation());
            if (distance > (apartSince > 0 ? LEAD_AGAIN : LEAD_LIMIT)) {
                return apart(whom, distance, now);
            }
            if (fetching) {
                remark(Remark.FETCH);
                route.restart();
            }
            fetching = false;
            apartSince = 0;
            return walk(goal, NEAR, speed(Action.Pace.NORMAL));
        }

        private Status apart(Entity whom, double distance, int now) {
            if (apartSince == 0) {
                apartSince = now;
                callAt = now + CALL_AFTER;
            }
            fetching = now - apartSince > FETCH_AFTER && distance < FETCH_REACH;
            if (now >= callAt && !fetching) {
                callAt = now + CALL_EVERY;
                remark(Remark.CALL);
            }
            if (!fetching || route.walk(whom.getLocation(), LEAD_AGAIN - 1, speed(Action.Pace.NORMAL)) == Walk.UNREACHABLE) {
                hand.stand();
                hand.look(() -> eyes(whom));
            }
            return Status.RUNNING;
        }
    }

    /** Geht reihum an mehrere Stellen und sieht sich dort um: auf Wache außen herum, beim Suchen kreuz und quer. */
    private final class Rounds implements Act {
        private final Target around;
        private final double radius;
        private final boolean guarding;
        private final double start = ThreadLocalRandom.current().nextDouble(2 * Math.PI);
        private int index;
        private int misses;
        private Location next;
        private int until;

        Rounds(Target around, double radius, boolean guarding) {
            this.around = around;
            this.radius = radius;
            this.guarding = guarding;
        }

        private int spots() {
            return guarding ? PATROL : Math.clamp(Math.round(radius / 4), 3, 5);
        }

        @Override
        public Status tick() {
            Location middle = where(around);
            if (middle == null) {
                return Status.failed(Reason.TARGET_GONE);
            }
            Status wary = wary();
            if (wary != null) {
                return wary;
            }
            int now = Bukkit.getCurrentTick();
            if (now < until) {
                hand.stand();
                hand.pose(guarding ? Pose.UMSCHAUEN : Pose.RUNTER);
                return Status.RUNNING;
            }
            if (next == null) {
                if (!guarding && index >= spots()) {
                    villager.shakeHead();
                    return Status.DONE;
                }
                if (misses >= spots()) {
                    return Status.failed(Reason.UNREACHABLE);
                }
                double angle = start + index * (guarding ? 2 * Math.PI / PATROL : GOLDEN_ANGLE);
                double far = guarding ? radius : radius * Math.sqrt((index + 0.5) / spots());
                index++;
                next = Stage.ground(middle, middle.getX() + Math.cos(angle) * far, middle.getZ() + Math.sin(angle) * far, 4);
                misses += next == null ? 1 : 0;
                return Status.RUNNING;
            }
            hand.pose(Pose.GERADEAUS);
            Walk walk = route.walk(next, NEAR, speed(guarding ? Action.Pace.SLOW : Action.Pace.NORMAL));
            if (walk != Walk.RUNNING) {
                next = null;
                misses = walk == Walk.THERE ? 0 : misses + 1;
                until = walk == Walk.THERE ? now + (guarding ? PATROL_PAUSE : SEARCH_PAUSE) : 0;
            }
            return Status.RUNNING;
        }
    }

    private final class Fleeing implements Act {
        private final Target from;
        private Location refuge;
        private int turn;

        Fleeing(Target from) {
            this.from = from;
        }

        @Override
        public Status tick() {
            Location danger = where(from);
            Location here = villager.getLocation();
            if (danger == null || danger.distance(here) > manner.flight()) {
                return Status.DONE;
            }
            if (refuge == null || refuge.distance(here) < 3 || refuge.distance(danger) < manner.flight() / 2) {
                double angle = Math.atan2(here.getZ() - danger.getZ(), here.getX() - danger.getX())
                    + FLIGHT_ANGLES[turn++ % FLIGHT_ANGLES.length];
                refuge = Stage.ground(here, here.getX() + Math.cos(angle) * manner.flight(),
                    here.getZ() + Math.sin(angle) * manner.flight(), 5);
            }
            if (refuge != null && hand.walk(refuge, NEAR, Stagehand.HURRY) != Walk.RUNNING) {
                hand.stand();
                refuge = null;
            }
            return Status.RUNNING;
        }
    }

    /** Sucht Deckung, wo man ihn nicht sieht. Ohne Deckung geht er nach Hause, ohne Zuhause läuft er weg. */
    private final class Hiding implements Act {
        private final Target from;
        private final Fleeing fleeing;
        private Location cover;
        private int tries;
        private boolean open;

        Hiding(Target from) {
            this.from = from;
            fleeing = new Fleeing(from);
        }

        @Override
        public Status tick() {
            Location danger = eyes(from);
            if (danger == null) {
                return Status.DONE;
            }
            if (open) {
                return fleeing.tick();
            }
            if (cover == null) {
                cover = tries++ < 3 ? cover(danger) : null;
                Location bed = Senses.near(villager, MemoryKey.HOME);
                cover = cover == null && bed != null && bed.distance(villager.getLocation()) < 32 ? bed : cover;
                open = cover == null || tries > 4;
                return Status.RUNNING;
            }
            switch (route.walk(cover, 1.2, Stagehand.HURRY)) {
                case RUNNING -> { }
                case THERE -> {
                    if (danger.getWorld() != villager.getWorld() || blocked(danger, villager.getEyeLocation())) {
                        hand.pose(Pose.RUNTER);
                        return Status.DONE;
                    }
                    cover = null;
                }
                case STUCK, UNREACHABLE -> cover = null;
            }
            return Status.RUNNING;
        }

        /** Die nächste Stelle außer Sicht, null wenn es keine gibt. */
        private Location cover(Location danger) {
            Location here = villager.getLocation();
            double start = ThreadLocalRandom.current().nextDouble(2 * Math.PI);
            for (double ring : COVER_RINGS) {
                for (int i = 0; i < COVER_ANGLES; i++) {
                    double angle = start + i * 2 * Math.PI / COVER_ANGLES;
                    Location spot = Stage.ground(here, here.getX() + Math.cos(angle) * ring, here.getZ() + Math.sin(angle) * ring, 3);
                    if (spot != null && spot.distance(danger) > 5 && blocked(danger, spot.clone().add(0, 1.6, 0))) {
                        return spot;
                    }
                }
            }
            return null;
        }

        private static boolean blocked(Location eye, Location spot) {
            Vector way = spot.toVector().subtract(eye.toVector());
            double length = way.length();
            return length > 0.1 && eye.getWorld().rayTraceBlocks(eye, way.normalize(), length, FluidCollisionMode.NEVER, true) != null;
        }
    }

    /** Sucht sich einen freien Platz im Kreis und schaut zur Mitte. */
    private final class Circle implements Act {
        private final Target around;

        Circle(Target around) {
            this.around = around;
        }

        @Override
        public Status tick() {
            Location middle = where(around);
            if (middle == null) {
                return Status.failed(Reason.TARGET_GONE);
            }
            if (resident.seat == null || resident.seat.distance(middle) > CIRCLES[1] + 4) {
                resident.seat = seat(middle);
            }
            hand.look(() -> eyes(around));
            return walk(resident.seat == null ? middle : resident.seat, 1.2, speed(Action.Pace.NORMAL));
        }

        private Location seat(Location middle) {
            List<Location> taken = residents.living().stream().filter(other -> other != resident && other.seat != null
                && other.agenda.current() != null && other.seat.getWorld() == middle.getWorld()).map(other -> other.seat).toList();
            for (double radius : CIRCLES) {
                List<Location> free = new ArrayList<>();
                for (int i = 0; i < SEATS; i++) {
                    double angle = i * 2 * Math.PI / SEATS;
                    Location spot = Stage.ground(middle, middle.getX() + radius * Math.cos(angle),
                        middle.getZ() + radius * Math.sin(angle), 3);
                    if (spot != null && taken.stream().noneMatch(other -> other.distance(spot) < 1.4)) {
                        free.add(spot);
                    }
                }
                if (!free.isEmpty()) {
                    return free.stream().min(Comparator.comparingDouble(spot -> spot.distance(villager.getLocation()))).get();
                }
            }
            return null;
        }
    }

    // ---------------------------------------------------------------- Zeigen

    /** Steht da und wartet, jeder auf seine Art. Wer nah kommt, wird angesehen. */
    private Status idle() {
        hand.stand();
        Player near = villager.getWorld().getNearbyPlayers(villager.getLocation(), FACES).stream().filter(this::noticed)
            .min(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(villager.getLocation()))).orElse(null);
        if (near != null) {
            hand.lookAt(near);
            hand.pose(Pose.GERADEAUS);
        } else {
            int mood = Math.floorMod(Bukkit.getCurrentTick() / 90 + villager.getEntityId(), 4);
            hand.look(null);
            hand.pose(mood == 0 ? Pose.HOCH : mood == 1 ? Pose.UMSCHAUEN : Pose.GERADEAUS);
        }
        return Status.RUNNING;
    }

    private boolean noticed(Player player) {
        return residents.real().watches(player) && resident.mind().bonds().standing(player.getUniqueId()) != Standing.VERFEINDET;
    }

    private Status show(String item) {
        Material material = item.isEmpty() ? null : Material.matchMaterial(item);
        if (!item.isEmpty() && (material == null || !material.isItem())) {
            return Status.failed(Reason.UNABLE);
        }
        prop = material;
        hand.hold(prop);
        return Status.DONE;
    }

    private final class Speech implements Act {
        private final String text;
        private final Target to;
        private int until;

        Speech(String text, Target to) {
            this.text = text;
            this.to = to;
        }

        @Override
        public Status tick() {
            int now = Bukkit.getCurrentTick();
            if (until == 0) {
                Entity listener = to == null ? null : being(to);
                if (to != null && listener == null) {
                    return Status.failed(Reason.TARGET_GONE);
                }
                until = now + Bubbles.readingTicks(text);
                hand.stand();
                residents.hearing().speak(resident, text, listener instanceof Player player ? player : null, order.rank());
                Entity face = listener != null ? listener : villager.getWorld()
                    .getNearbyPlayers(villager.getLocation(), FACES, OrderBody.this::noticed).stream().findFirst().orElse(null);
                if (face != null) {
                    hand.look(() -> eyes(face));
                }
            }
            return now >= until ? Status.DONE : Status.RUNNING;
        }
    }

    private final class Glance implements Act {
        private final Target at;
        private int until;

        Glance(Target at) {
            this.at = at;
        }

        @Override
        public Status tick() {
            if (until == 0) {
                if (where(at) == null) {
                    return Status.failed(Reason.TARGET_GONE);
                }
                until = Bukkit.getCurrentTick() + LOOK_TICKS;
                pointedAt = at;
                hand.stand();
                hand.look(() -> eyes(at));
            }
            return Bukkit.getCurrentTick() >= until ? Status.DONE : Status.RUNNING;
        }
    }

    /** Arme hat ein Villager nicht frei, also sprechen Kopf, Hüpfer, Klang und Partikel. */
    private final class Gesticulation implements Act {
        private static final int BEAT = 10;

        private final Action.Gesture gesture;
        private int until;
        private int beatAt;

        Gesticulation(Action.Gesture gesture) {
            this.gesture = gesture;
        }

        @Override
        public Status tick() {
            int now = Bukkit.getCurrentTick();
            if (until == 0) {
                until = now + GESTURE_TICKS;
                hand.stand();
                start();
            }
            // Nicht mehr im letzten Takt: Er soll gelandet sein, bevor er weitergeht
            if (now >= beatAt && now < until) {
                beatAt = now + BEAT;
                beat();
            }
            return now >= until ? Status.DONE : Status.RUNNING;
        }

        private void start() {
            switch (gesture) {
                case WAVE -> play(Pose.NICKEN, Sound.ENTITY_VILLAGER_YES, Particle.HAPPY_VILLAGER);
                case POINT -> {
                    // Zeigt auf das, was er zuletzt angesehen hat
                    hand.look(pointedAt == null ? null : () -> eyes(pointedAt));
                    play(Pose.GERADEAUS, Sound.ENTITY_VILLAGER_AMBIENT, Particle.CRIT);
                }
                case NOD -> play(Pose.NICKEN, Sound.ENTITY_VILLAGER_YES, null);
                case SHAKE -> play(Pose.GERADEAUS, Sound.ENTITY_VILLAGER_NO, null);
                case TREMBLE -> play(Pose.GERADEAUS, Sound.ENTITY_VILLAGER_NO, Particle.SPLASH);
                case BOW -> play(Pose.RUNTER, null, null);
                case CHEER, LAUGH -> play(Pose.HOCH, Sound.ENTITY_VILLAGER_CELEBRATE, Particle.HAPPY_VILLAGER);
                case CRY -> play(Pose.RUNTER, Sound.ENTITY_VILLAGER_HURT, Particle.SPLASH);
                case WORK -> play(Pose.WISCHEN, null, null);
                case DANCE -> play(Pose.UMSCHAUEN, Sound.ENTITY_VILLAGER_CELEBRATE, Particle.NOTE);
                case THINK -> play(Pose.HOCH, Sound.ENTITY_VILLAGER_AMBIENT, null);
            }
        }

        private void beat() {
            switch (gesture) {
                case SHAKE, TREMBLE -> villager.shakeHead();
                case CHEER, DANCE -> {
                    if (villager.isOnGround()) {
                        villager.setVelocity(villager.getVelocity().setY(0.28));
                    }
                }
                case WORK -> hand.sound(Sound.BLOCK_WOOD_HIT, 0.5f, 1);
                default -> { }
            }
        }

        private void play(Pose pose, Sound sound, Particle particle) {
            hand.pose(pose);
            if (sound != null) {
                hand.sound(sound, 0.5f, villager.isAdult() ? 1 : 1.5f);
            }
            if (particle != null) {
                hand.particles(particle, 8);
            }
        }
    }

    // ------------------------------------------------------------------ Ziele

    /** Was der Auftrag von ihm verlangt, für {@link Objections}. Rollen in der Gruppe stehen da noch nicht fest. */
    Request request(Assignment assignment) {
        Location home = home();
        double far = 0;
        String peril = null;
        boolean deadly = false;
        List<UUID> company = new ArrayList<>();
        for (Step step : assignment.steps()) {
            List<Target> targets = new ArrayList<>();
            step.action().with(target -> {
                targets.add(target);
                return target;
            });
            Skill skill = step.action().skill();
            for (Target target : targets) {
                if (being(target, assignment.probe()) instanceof Player player) {
                    company.add(player.getUniqueId());
                }
                Location spot = where(target, assignment.probe());
                if (spot == null || !MOVING.contains(skill) && skill != Skill.GATHER) {
                    continue;
                }
                // Bürger sind im ganzen eigenen Ort zu Hause
                far = Math.max(far, residents.ownTown(resident.mind(), spot) ? 0 : spot.distance(home));
                if (target instanceof Target.Place && spot.isChunkLoaded()) {
                    Material ground = spot.getBlock().getType();
                    if (ground == Material.LAVA || ground == Material.FIRE || ground == Material.SOUL_FIRE) {
                        peril = ground == Material.LAVA ? "Lava" : "Feuer";
                        deadly = true;
                    } else if (peril == null && Senses.enemyAt(spot)) {
                        peril = "ein Gegner";
                    }
                }
            }
        }
        long time = dayTime();
        return new Request(assignment.rank(), assignment.steps().stream().map(step -> step.action().skill()).collect(Collectors.toSet()),
            far, peril, deadly, Section.dark((int) time), health(), company);
    }

    /** Er ist wieder da, wo er aufbrach, oder dort nicht mehr zu Hause. */
    void settle() {
        origin = null;
    }

    /** Bett oder Dorfglocke, sonst da, wo er aufbrach. */
    Location home() {
        Location bed = Senses.near(villager, MemoryKey.HOME);
        Location bell = Senses.near(villager, MemoryKey.MEETING_POINT);
        return bed != null ? bed : bell != null ? bell : origin != null ? origin : villager.getLocation();
    }

    /** null, wenn das Ziel fehlt oder in einer anderen Welt liegt. */
    private Location where(Target target) {
        return where(target, probe());
    }

    private Location where(Target target, boolean probe) {
        Location found = switch (target) {
            case Target.Self() -> villager.getLocation();
            case Target.Home() -> home();
            case Target.Place(String _, Spot spot) -> {
                World world = Bukkit.getWorld(spot.world());
                yield world == null ? null : new Location(world, spot.x(), spot.y(), spot.z());
            }
            case Target.AnyPlayer _, Target.Being _ -> {
                Entity being = being(target, probe);
                yield being == null ? null : being.getLocation();
            }
            case Target.InRole _ -> null;
        };
        return found == null || found.getWorld() != villager.getWorld() ? null : found;
    }

    private Entity being(Target target) {
        return being(target, probe());
    }

    private boolean probe() {
        Assignment current = resident.agenda.current();
        return current != null && current.probe();
    }

    /**
     * @param probe beim Ausprobieren zählen auch Leute im Kreativmodus
     * @return null, wenn es kein Lebewesen ist oder gerade fehlt
     */
    private Entity being(Target target, boolean probe) {
        return switch (target) {
            case Target.Being(String _, UUID id) -> {
                Entity entity = Bukkit.getEntity(id);
                yield entity != null && present(entity) ? entity : null;
            }
            case Target.AnyPlayer() -> villager.getWorld().getPlayers().stream()
                .filter(player -> present(player) && (probe ? residents.real().watches(player) : residents.real().actor(player).isPresent()))
                .min(Comparator.comparingDouble(player -> player.getUniqueId().equals(resident.companion) ? -1
                    : player.getLocation().distanceSquared(villager.getLocation())))
                .orElse(null);
            default -> null;
        };
    }

    private boolean present(Entity entity) {
        return entity.isValid() && !entity.isDead() && entity.getWorld() == villager.getWorld();
    }

    private Location eyes(Target target) {
        Entity being = being(target);
        return being == null ? where(target) : eyes(being);
    }

    private static Location eyes(Entity being) {
        return being instanceof LivingEntity living ? living.getEyeLocation() : being.getLocation();
    }

    @Override
    public OptionalDouble distance(Target from, Target to) {
        Location start = where(from);
        Location end = where(to);
        return start == null || end == null ? OptionalDouble.empty() : OptionalDouble.of(start.distance(end));
    }

    @Override
    public double health() {
        var most = villager.getAttribute(Attribute.MAX_HEALTH);
        return villager.getHealth() / (most == null ? 20 : most.getValue());
    }

    @Override
    public long dayTime() {
        return villager.getWorld().getTime();
    }
}
