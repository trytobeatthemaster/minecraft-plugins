package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.UUID;

/** Ein Dorf ohne Minecraft: Laufen kostet Zeit, manche Wege scheitern, nachts schlafen alle. */
final class Simulation {

    /** Eigene Rechenzeit, damit ein ausgelasteter Rechner das Ergebnis nicht verfälscht */
    private static final ThreadMXBean CPU = ManagementFactory.getThreadMXBean();

    private static final int STEP = 10;
    private static final double SPEED = 0.11;
    private static final double LOST = 0.08;
    private static final Point BELL = new Point(0, 64, 0);
    private static final Point FIRE = new Point(6, 64, -5);
    private static final Point FIELD = new Point(-14, 64, -6);

    final class Dweller {
        final Mind mind;
        final Will will = new Will();
        final Point home;
        final Point job;
        double x;
        double z;
        boolean lost;
        long arrivedAt = -1;
        long lastActive;
        // Messwerte
        final Map<String, Integer> done = new TreeMap<>();
        final List<Long> starts = new ArrayList<>();
        long longestDeed;
        long longestIdle;
        long lastSnowman = -1;
        long steeredWork;
        long steeredFree;
        long workTicks;
        long freeTicks;

        Dweller(Mind mind, Point home, Point job) {
            this.mind = mind;
            this.home = home;
            this.job = job;
            x = home.x();
            z = home.z();
        }

        Point at() {
            return new Point((int) x, 64, (int) z);
        }
    }

    final VillageClock clock = new VillageClock(0);
    final Chronicle chronicle = new Chronicle(clock, 1, List.of());
    final Village village = new Village("0,0");
    final List<Dweller> dwellers = new ArrayList<>();
    final Map<UUID, Dweller> byId = new HashMap<>();
    private final SplittableRandom random;
    long now;
    final List<Venture> ventures = new ArrayList<>();
    long thoughts;
    long thinkNanos;

    Simulation(long seed, int size) {
        random = new SplittableRandom(seed);
        String[] jobs = {"farmer", "fletcher", "librarian", "cleric", "cartographer", "butcher", "fisherman",
            "armorer"};
        for (int i = 0; i < size; i++) {
            UUID id = new UUID(random.nextLong(), random.nextLong());
            boolean adult = i % 5 != 4;
            boolean employed = adult && i % 5 != 3;
            double angle = 2 * Math.PI * i / size;
            Point home = new Point((int) (Math.cos(angle) * (12 + i % 3 * 7)), 64, (int) (Math.sin(angle) * (12 + i % 3 * 7)));
            Mind mind = new Mind(id, "b" + i, Names.pick(id, i % 2 == 0, java.util.Set.of()), i % 2 == 0, Traits.of(id));
            mind.observe(employed ? jobs[i % jobs.length] : "none", adult, null);
            mind.favour(new Point(home.x() + 9, 64, home.z() - 8));
            Dweller dweller = new Dweller(mind, home, employed ? new Point(home.z() / 2, 64, home.x() / 2) : null);
            dwellers.add(dweller);
            byId.put(id, dweller);
        }
    }

    int time() {
        return (int) (now % VillageClock.DAY);
    }

    void days(int days) {
        long end = now + (long) days * VillageClock.DAY;
        while (now < end) {
            step();
        }
    }

    private void step() {
        now += STEP;
        clock.slept(STEP);
        int time = time();
        boolean asleep = time >= 12_000 && time < 23_900;
        village.tick(now, this::meet);
        for (Dweller dweller : dwellers) {
            boolean working = dweller.job != null && Section.workTime(time);
            if (now % 200 == 0) {
                dweller.mind.pass(clock.time(), asleep ? Needs.Lodging.ASLEEP
                    : precipitation() ? Needs.Lodging.COLD : Needs.Lodging.OUTDOORS);
            }
            if (asleep) {
                dweller.will.end(Will.End.INTERRUPTED, dweller.mind, now, working);
                dweller.x = dweller.home.x();
                dweller.z = dweller.home.z();
                dweller.lastActive = now;
                continue;
            }
            dweller.mind.planDay((int) (now / VillageClock.DAY));
            body(dweller, working);
            if (dweller.will.due(now)) {
                think(dweller, working);
            }
            measure(dweller, working, time);
        }
    }

    /** Dasselbe wie Residents.begin. */
    private void meet(Gathering gathering) {
        List<Mind> members = gathering.members().stream().map(id -> byId.get(id).mind).toList();
        chronicle.together(gathering.deed(), members);
        if (gathering.deed().gossips()) {
            Venture.propose(members, clock.time(), time()).ifPresent(ventures::add);
        }
    }

    boolean precipitation() {
        return now / VillageClock.DAY % 3 == 1 && time() > 3000 && time() < 9500;
    }

    private void think(Dweller dweller, boolean working) {
        Situation situation = situation(dweller, working);
        long start = CPU.getCurrentThreadCpuTime();
        Optional<Choice> choice = dweller.will.think(dweller.mind, situation, village);
        thinkNanos += CPU.getCurrentThreadCpuTime() - start;
        thoughts++;
        choice.ifPresent(next -> {
            dweller.arrivedAt = -1;
            dweller.lost = next.deed().where() != Where.HIER && random.nextDouble() < LOST;
            // Gefahr darf unterbrechen, das ist kein Zappeln
            if (!next.deed().besides() && !dangerous()) {
                dweller.starts.add(now);
            }
            dweller.done.merge(next.deed().id(), 1, Integer::sum);
            if (next.deed().where() == Where.SCHNEEMANN) {
                dweller.lastSnowman = now / VillageClock.DAY;
            }
            if (next.gathering() != null && dweller.mind.id().equals(next.gathering().host())) {
                dwellers.stream().filter(other -> other != dweller).forEach(other -> other.will.nudge(now + 20));
            }
        });
    }

    /** Dasselbe, was im Plugin die Darstellung einer Handlung tut. */
    private void body(Dweller dweller, boolean working) {
        Choice choice = dweller.will.current();
        if (choice == null) {
            wander(dweller, working);
            return;
        }
        if (dweller.will.overdue(now)) {
            finish(dweller, Will.End.FAILED, working);
            return;
        }
        Gathering gathering = choice.gathering();
        if (gathering != null && gathering.phase() == Gathering.Phase.VORBEI) {
            finish(dweller, gathering.happened() ? Will.End.DONE : Will.End.LONELY, working);
            return;
        }
        if (choice.deed().besides() && dweller.at().distance(dweller.job) > 2.2) {
            finish(dweller, Will.End.DONE, working);
            return;
        }
        double near = gathering == null ? 1 : 2.5;
        if (dweller.arrivedAt < 0) {
            if (dweller.at().distance(choice.place()) > near && !choice.deed().besides()) {
                walk(dweller, choice.place());
                if (dweller.lost && now - dweller.will.since() > 120) {
                    finish(dweller, Will.End.FAILED, working);
                }
                return;
            }
            dweller.arrivedAt = now;
            if (gathering != null) {
                gathering.arrived(dweller.mind.id());
            }
        }
        if (gathering == null && now - dweller.arrivedAt >= choice.deed().ticks()) {
            finish(dweller, Will.End.DONE, working);
        }
    }

    private void finish(Dweller dweller, Will.End how, boolean working) {
        dweller.will.end(how, dweller.mind, now, working);
    }

    private void wander(Dweller dweller, boolean working) {
        if (working) {
            walk(dweller, dweller.job);
        } else if (Section.at(time()) == Section.ABEND) {
            walk(dweller, BELL);
        } else {
            walk(dweller, new Point(dweller.home.x() / 2 + (int) (now / 400 % 7), 64, dweller.home.z() / 2));
        }
    }

    private void walk(Dweller dweller, Point goal) {
        double dx = goal.x() - dweller.x;
        double dz = goal.z() - dweller.z;
        double distance = Math.hypot(dx, dz);
        double way = Math.min(distance, SPEED * STEP);
        if (distance > 0.1) {
            dweller.x += dx / distance * way;
            dweller.z += dz / distance * way;
        }
    }

    Situation situation(Dweller dweller, boolean working) {
        Map<Where, Point> spots = new EnumMap<>(Where.class);
        Point here = dweller.at();
        spots.put(Where.HIER, here);
        spots.put(Where.EIGENE_TUER, dweller.home);
        spots.put(Where.GLOCKE, BELL);
        spots.put(Where.FEUER, FIRE);
        spots.put(Where.LIEBLINGSPLATZ, dweller.mind.favourite());
        if (dweller.job != null) {
            spots.put(Where.ARBEIT, dweller.job);
        }
        spots.put(Where.ZUHAUSE, dweller.home);
        spots.put(Where.FELD, FIELD);
        spots.put(Where.UFER, new Point(-20, 64, 14));
        spots.put(Where.AUSSICHT, new Point(28, 64, 3));
        spots.put(Where.WEIHNACHTEN, new Point(-9, 64, -17));
        spots.put(Where.WEIDE, new Point(12, 64, 18));
        spots.put(Where.SCHNEE, new Point(5, 64, 5));
        long day = now / VillageClock.DAY;
        // Steht einer, wird nicht noch einer gebaut
        if (dwellers.stream().noneMatch(other -> other.lastSnowman == day)) {
            spots.put(Where.SCHNEEMANN, new Point(5, 64, 5));
        }
        if (day % 2 == 0) {
            spots.put(Where.SCHMUCKPLATZ, dweller.home);
        }
        if (day % 4 == 3) {
            spots.put(Where.GOLEM, new Point(4, 64, 9));
        }
        if (day % 3 == 0 && time() / 1000 % 3 == 1) {
            spots.put(day % 2 == 0 ? Where.KEKS : Where.BESUCH, BELL);
        }
        danger(dweller, spots, here);
        List<Situation.Neighbor> neighbors = dwellers.stream().filter(other -> other != dweller)
            .map(other -> new Situation.Neighbor(other.mind.id(), other.mind.adult(),
                other.will.sociable(now, other.job != null && Section.workTime(time())),
                poorly(other), other.at(),
                other.at().distance(here)))
            .filter(other -> other.distance() < 32)
            .sorted(Comparator.comparingDouble(Situation.Neighbor::distance)).toList();
        return new Situation(now, clock.time(), time(), (int) (now / VillageClock.DAY), here, precipitation(), true,
            precipitation() && now / VillageClock.DAY % 6 == 4,
            Math.max(0, time() - 3000), true, dweller.job != null,
            dweller.job != null && here.distance(dweller.job) < 2.2, false, true, spots, neighbors);
    }

    private static boolean poorly(Dweller dweller) {
        return dweller.mind.traits().get(Trait.MUTIG) == -2;
    }

    private boolean dangerous() {
        return now / VillageClock.DAY % 5 == 4;
    }

    /** Jeden fünften Tag kommt zu einer festen Zeit etwas aus dem Wald. */
    private void danger(Dweller dweller, Map<Where, Point> spots, Point here) {
        if (!dangerous()) {
            return;
        }
        if (time() >= 4000 && time() < 4300) {
            spots.put(Where.GEFAHR, here);
            if (dweller.mind.traits().get(Trait.MUTIG) > 0) {
                spots.put(Where.KIND_IN_GEFAHR, FIELD);
            }
        } else if (time() >= 4700 && time() < 5000) {
            spots.put(Where.ENTWARNUNG, here);
        }
    }

    private void measure(Dweller dweller, boolean working, int time) {
        Choice current = dweller.will.current();
        // Der Weg zur Arbeit nimmt der Arbeit nichts weg
        boolean steered = current != null && current.deed().where() != Where.ARBEIT;
        if (current != null) {
            dweller.longestDeed = Math.max(dweller.longestDeed, now - dweller.will.since() - current.deed().limit());
            dweller.lastActive = now;
        }
        if (time < Section.WORK_END + 2000) {
            dweller.longestIdle = Math.max(dweller.longestIdle, now - dweller.lastActive);
        } else {
            dweller.lastActive = now;
        }
        if (working) {
            dweller.workTicks += STEP;
            dweller.steeredWork += steered ? STEP : 0;
        } else if (time < 11_000) {
            dweller.freeTicks += STEP;
            dweller.steeredFree += steered ? STEP : 0;
        }
    }
}
