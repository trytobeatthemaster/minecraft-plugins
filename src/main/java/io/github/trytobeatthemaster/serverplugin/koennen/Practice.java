package io.github.trytobeatthemaster.serverplugin.koennen;

import static io.github.trytobeatthemaster.serverplugin.koennen.Field.*;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;

/** Eine Minute echtes Spiel. Mehr Taten in derselben Sekunde verlängern sie nie. */
final class Practice {
    record Spot(Object world, int x, int y, int z) {
        Spot cell(int width) {
            return new Spot(world, Math.floorDiv(x, width), 0, Math.floorDiv(z, width));
        }

        double distance(Spot other) {
            return Math.hypot(x - other.x, z - other.z);
        }
    }

    private static final class Work {
        long seconds;
        long acts;
        String kind;
        boolean varied;

        void add(int second, Field field, String what) {
            acts |= 1L << second;
            seconds |= ((1L << field.seconds) - 1) << second;
            varied |= kind != null && !kind.equals(what);
            kind = what;
        }
    }

    private record Placement(int second, Field field, String kind) { }

    private final Map<Field, Work> work = new EnumMap<>(Field.class);
    private final Map<Field, String> previous = new EnumMap<>(Field.class);
    private final Map<Field, Integer> repeats = new EnumMap<>(Field.class);
    private final Map<Field, LinkedHashSet<Spot>> recent = new EnumMap<>(Field.class);
    private final Map<Spot, Placement> placed = new LinkedHashMap<>();
    private int second;
    private int changes;
    private long engaged;
    private Spot from;
    private Spot to;
    private double walked;

    private boolean fresh(Field field, Spot spot) {
        LinkedHashSet<Spot> places = recent.computeIfAbsent(field, key -> new LinkedHashSet<>());
        if (!places.add(spot)) {
            places.addLast(spot);
            return false;
        }
        int memory = switch (field) {
            case REISEN -> 4096;
            case ANGELN -> 12;
            case FELD, KAMPF -> 64;
            default -> 512;
        };
        if (places.size() > memory) {
            places.removeFirst();
        }
        return true;
    }

    void act(Field field, String kind) {
        work.computeIfAbsent(field, key -> new Work()).add(second, field, kind);
    }

    void place(Spot spot, Field field, String kind) {
        if (fresh(BAUEN, spot)) {
            placed.put(spot, new Placement(second, field, kind));
        }
    }

    void breakAt(Spot spot, Field field, String kind, boolean placed) {
        this.placed.remove(spot);
        if (field != null && !placed && fresh(field, spot)) {
            act(field, kind);
        }
    }

    void fight(Spot spot, String kind, boolean spawner) {
        if (!spawner && fresh(KAMPF, spot.cell(6))) {
            act(KAMPF, kind);
        }
    }

    void fish(Spot spot, String kind) {
        if (fresh(ANGELN, spot)) {
            act(ANGELN, kind);
        }
    }

    void travel(Spot spot, String kind, boolean steering) {
        if (!steering) {
            return;
        }
        if (from == null) {
            from = spot;
        } else {
            walked += to.distance(spot);
        }
        to = spot;
        if (fresh(REISEN, spot.cell(8))) {
            act(REISEN, kind);
        }
    }

    void interruptTrip() {
        from = to = null;
        walked = 0;
        work.remove(REISEN);
    }

    boolean tick(boolean changed) {
        if (changed) {
            changes++;
            // Kurze Pausen beim Angeln und im Gespräch gehören dazu, anschließender Leerlauf nicht.
            int start = Math.max(0, second - 15);
            engaged |= ((1L << (second - start + 16)) - 1) << start;
        }
        return ++second == 60;
    }

    boolean finish(Progress progress) {
        placed.values().forEach(p -> work.computeIfAbsent(p.field, key -> new Work()).add(p.second, p.field, p.kind));
        if (from == null || !from.world.equals(to.world) || from.distance(to) < Math.max(32, walked * .45)) {
            work.remove(REISEN);
        }
        Map<Field, Integer> seconds = new EnumMap<>(Field.class);
        long occupied = 0;
        int total = 0;
        if (changes >= 2) {
            for (var entry : work.entrySet()) {
                Work done = entry.getValue();
                if (Long.bitCount(done.acts) >= 2) {
                    long bits = done.seconds & engaged & ((1L << second) - 1);
                    if (bits == 0) {
                        continue;
                    }
                    occupied |= bits;
                    int time = Long.bitCount(bits);
                    seconds.put(entry.getKey(), time);
                    total += time;
                }
            }
        }
        // Erst teilen, dann die Eintönigkeit abziehen. Sonst würde Masse sie wieder ausgleichen.
        double scale = Long.bitCount(occupied) * 1000.0 / Math.max(1, total);
        for (var entry : seconds.entrySet()) {
            Field field = entry.getKey();
            Work done = work.get(field);
            if (done.varied || !done.kind.equals(previous.get(field))) {
                repeats.put(field, 0);
            }
            previous.put(field, done.varied ? null : done.kind);
            int run = repeats.merge(field, 1, Integer::sum);
            long time = (long) (scale * entry.getValue() / Math.sqrt(run));
            progress.millis.merge(field, time, Long::sum);
        }
        work.clear();
        placed.clear();
        interruptTrip();
        second = changes = 0;
        engaged = 0;
        return total > 0;
    }
}
