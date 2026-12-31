package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Block;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Part;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Zeichenwerkzeug für Bäume: Stämme und Äste als gebogene Linien, Laub als ausgefranste Massen. Koordinaten sind
 * Kommazahlen, die Mitte des Setzlings liegt bei (0.5, 0, 0.5), die Mitte von vier Setzlingen bei (1, 0, 1).
 */
final class Sketch {

    private static final double STEP = 0.5;
    /** Größe der Buckel im Umriss einer Laubmasse. */
    private static final double BUMP = 2.6;

    final Random random;
    private final Wood wood;
    private final String leaves;
    private final long noise;
    private final Map<Pos, Block> timber = new LinkedHashMap<>();
    private final Map<Pos, Block> foliage = new LinkedHashMap<>();
    private final Map<Pos, Block> hollow = new LinkedHashMap<>();
    private final Map<Pos, Block> ornaments = new LinkedHashMap<>();

    Sketch(Wood wood, long seed) {
        this.wood = wood;
        random = new Random(seed);
        noise = random.nextLong();
        leaves = wood.leaves().get(random.nextInt(wood.leaves().size()));
    }

    double between(double min, double max) {
        return min + random.nextDouble() * (max - min);
    }

    /** Ganze Zahl, beide Grenzen eingeschlossen. */
    int count(int min, int max) {
        return min + random.nextInt(max - min + 1);
    }

    boolean chance(double share) {
        return random.nextDouble() < share;
    }

    // ------------------------------------------------------------------- Holz

    /** Zeichnet einen Ast oder Stamm und liefert seine Punkte vom Ansatz bis zur Spitze, siehe {@link #course}. */
    List<Vec> limb(Vec from, double yaw, double pitch, double length, double thick, double thin, double lift, double wobble) {
        List<Vec> path = course(from, yaw, pitch, length, lift, wobble);
        timber(path, thick, thin);
        return path;
    }

    /**
     * Verlauf eines Asts, ohne ihn zu zeichnen.
     *
     * @param lift   Grad je Block, um die er sich nach oben biegt, negativ hängt er
     * @param wobble wie unruhig er wächst, in Grad je Block
     */
    List<Vec> course(Vec from, double yaw, double pitch, double length, double lift, double wobble) {
        List<Vec> path = new ArrayList<>();
        Vec at = from;
        double turn = 0;
        for (double done = 0; done <= length; done += STEP) {
            path.add(at);
            // Schwankt um die Richtung, statt sich immer weiter einzudrehen
            turn = turn * 0.9 + random.nextGaussian() * wobble * STEP;
            yaw += turn;
            pitch = Math.clamp(pitch + (lift + random.nextGaussian() * wobble * 0.5) * STEP, -80, 90);
            at = at.plus(Vec.direction(yaw, pitch), STEP);
        }
        return path;
    }

    /** Holz entlang eines Verlaufs, das von thick auf thin dünner wird. */
    void timber(List<Vec> path, double thick, double thin) {
        for (int i = 0; i < path.size(); i++) {
            Vec before = path.get(Math.max(0, i - 1));
            Vec after = path.get(Math.min(path.size() - 1, i + 1));
            Vec direction = after.plus(before, -1);
            double length = Math.sqrt(direction.x() * direction.x() + direction.y() * direction.y() + direction.z() * direction.z());
            Vec along = length == 0 ? new Vec(0, 1, 0) : new Vec(direction.x() / length, direction.y() / length, direction.z() / length);
            join(before.pos(), path.get(i).pos(), along);
            timber(path.get(i), thick + (thin - thick) * i / path.size(), along);
        }
    }

    /** Füllt den Winkel bei einem schrägen Schritt, damit dünne Äste nicht nur über Kanten zusammenhängen. */
    private void join(Pos from, Pos to, Vec along) {
        if (from.x() != to.x()) {
            from = new Pos(to.x(), from.y(), from.z());
            put(from, along, Part.TRUNK);
        }
        if (from.z() != to.z()) {
            put(new Pos(to.x(), from.y(), to.z()), along, Part.TRUNK);
        }
    }

    /** Stamm entlang einer Neigung, die mit der Höhe zunimmt und leicht schlängelt. */
    List<Vec> trunk(Vec foot, double height, double thick, double thin, double leanYaw, double lean, double sway) {
        List<Vec> path = new ArrayList<>();
        double phase = between(0, 360);
        double swayYaw = between(0, 360);
        for (double y = 0; y < height; y += STEP) {
            double part = y / height;
            double bow = sway * (StrictMath.sin(StrictMath.toRadians(phase + part * 300)) - StrictMath.sin(StrictMath.toRadians(phase)));
            Vec at = foot.plus(0, y, 0).plus(Vec.direction(leanYaw, 0), lean * StrictMath.pow(part, 1.6))
                .plus(Vec.direction(swayYaw, 0), bow);
            join(path.isEmpty() ? at.pos() : path.getLast().pos(), at.pos(), new Vec(0, 1, 0));
            path.add(at);
            // Der Fuß läuft breiter aus
            double flare = Math.max(0, 1 - y / (thick * 2.2)) * thick * 0.18;
            timber(at, thick + (thin - thick) * StrictMath.pow(part, 1.2) + flare, new Vec(0, 1, 0));
        }
        return path;
    }

    private void timber(Vec at, double radius, Vec direction) {
        Pos middle = at.pos();
        put(middle, direction, Part.TRUNK);
        if (radius < 0.7) {
            return;
        }
        int reach = (int) Math.ceil(radius);
        boolean upright = Math.abs(direction.y()) > 0.75;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                for (int dy = upright ? 0 : -reach; dy <= (upright ? 0 : reach); dy++) {
                    Pos pos = middle.plus(dx, dy, dz);
                    double x = pos.x() + 0.5 - at.x();
                    double y = upright ? 0 : pos.y() + 0.5 - at.y();
                    double z = pos.z() + 0.5 - at.z();
                    if (x * x + y * y + z * z <= radius * radius) {
                        put(pos, direction, Part.TRUNK);
                    }
                }
            }
        }
    }

    private void put(Pos pos, Vec direction, Part part) {
        Block old = timber.get(pos);
        if (old == null || old.part() != Part.TRUNK) {
            timber.put(pos, new Block(pos.x(), pos.y(), pos.z(), part, part == Part.TRUNK
                ? wood.log() + "[axis=" + axis(direction) + "]" : wood.bark()));
        }
    }

    private static String axis(Vec direction) {
        double x = Math.abs(direction.x());
        double y = Math.abs(direction.y());
        double z = Math.abs(direction.z());
        return y >= x && y >= z ? "y" : x >= z ? "x" : "z";
    }

    /** Wurzelanlauf: Rippen, die vom Stamm nach außen auslaufen. */
    void roots(Vec foot, double trunk, int count, double reach, double height) {
        double start = between(0, 360);
        for (int i = 0; i < count; i++) {
            root(foot, trunk, start + 360.0 * i / count + between(-20, 20), reach * between(0.6, 1.15), height * between(0.55, 1.15));
        }
    }

    void root(Vec foot, double trunk, double yaw, double reach, double height) {
        double turn = between(-9, 9);
        Vec at = foot.plus(Vec.direction(yaw, 0), Math.max(0, trunk - 0.3));
        for (double done = 0; done <= reach; done += STEP) {
            Pos ground = at.pos();
            double top = height * StrictMath.pow(1 - done / (reach + 1), 1.7);
            for (int y = 0; y < Math.max(1, Math.round(top)); y++) {
                put(ground.plus(0, y, 0), new Vec(0, 1, 0), Part.ROOT);
            }
            yaw += turn * STEP;
            at = at.plus(Vec.direction(yaw, 0), STEP);
        }
    }

    /** Bogen aus Stelzwurzeln: vom Stamm schräg nach außen und dann steil in den Boden. */
    void stilt(Vec from, double yaw, double reach, String block) {
        Vec at = from;
        double pitch = between(-25, -5);
        while (at.y() >= 0) {
            stilt(at.pos(), block);
            double out = at.flatDistance(from) / reach;
            pitch = Math.max(-88, pitch - between(6, 14) * (0.4 + out));
            at = at.plus(Vec.direction(yaw, out >= 1 ? -90 : pitch), STEP);
        }
    }

    void stilt(Pos pos, String block) {
        timber.putIfAbsent(pos, new Block(pos.x(), pos.y(), pos.z(), Part.ROOT, block));
    }

    /** Überzieht Holz mit Rinde, dessen Schnittfläche sonst oben oder an der Spitze zu sehen wäre. */
    void bark(Pos pos) {
        timber.put(pos, new Block(pos.x(), pos.y(), pos.z(), Part.BARK, wood.bark()));
    }

    /** Stück Holz aus einem bestimmten Block, etwa entrindet. */
    void timber(Pos pos, Part part, String block) {
        timber.put(pos, new Block(pos.x(), pos.y(), pos.z(), part, block));
    }

    Collection<Pos> timber() {
        return List.copyOf(timber.keySet());
    }

    boolean isTimber(Pos pos) {
        return timber.containsKey(pos);
    }

    // ------------------------------------------------------------------- Laub

    /**
     * Laubmasse mit unruhigem Rand und flacher Unterseite. Große Massen bekommen innen Zweige, sonst wäre der Rand
     * zu weit vom Holz weg.
     *
     * @param density 1 ist dicht, kleinere Werte lassen Himmel durch
     */
    void tuft(Vec center, double width, double height, double density) {
        if (width > 3.4) {
            twigs(center, width);
        }
        int reach = (int) Math.ceil(width * 1.3);
        int rise = (int) Math.ceil(height * 1.3);
        Pos middle = center.pos();
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dy = -rise; dy <= rise; dy++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    Pos pos = middle.plus(dx, dy, dz);
                    double x = (pos.x() + 0.5 - center.x()) / width;
                    double y = (pos.y() + 0.5 - center.y()) / (pos.y() + 0.5 < center.y() ? height * 0.6 : height);
                    double z = (pos.z() + 0.5 - center.z()) / width;
                    double out = x * x + y * y + z * z;
                    if (out > 1.37) {
                        continue;
                    }
                    double edge = 0.62 + 0.75 * bump(pos);
                    if (out < edge && (out < edge * 0.55 ? density + 0.25 : density * 0.88) > random.nextDouble()) {
                        leaf(pos);
                    }
                }
            }
        }
    }

    private void twigs(Vec center, double width) {
        int count = (int) Math.min(9, Math.round(width * 1.1));
        double start = between(0, 360);
        for (int i = 0; i < count; i++) {
            cover(limb(center, start + 360.0 * i / count + between(-18, 18), between(-4, 14), (width - 2) * between(0.7, 1),
                0.5, 0.5, between(-2, 3), 6));
        }
    }

    /** Laub direkt auf einem Zweig, damit er nicht kahl oben aus dem Laub schaut. */
    void cover(List<Vec> twig) {
        for (Vec at : twig) {
            leaf(at.plus(0, 1, 0).pos());
        }
    }

    void leaf(Pos pos) {
        foliage.putIfAbsent(pos, new Block(pos.x(), pos.y(), pos.z(), Part.LEAVES, leaves));
    }

    /** Strähnen, die von der Unterseite des Laubs hängen. */
    void droop(double share, int longest) {
        for (Pos pos : List.copyOf(foliage.keySet())) {
            Pos below = pos.plus(0, -1, 0);
            if (!foliage.containsKey(below) && !timber.containsKey(below) && chance(share)) {
                int length = count(1, longest);
                for (int i = 1; i <= length && pos.y() - i > 1; i++) {
                    leaf(pos.plus(0, -i, 0));
                }
            }
        }
    }

    /** Glattes Rauschen von 0 bis 1, damit Laub in Buckeln wächst und nicht als Ellipse. */
    double bump(Pos pos) {
        double x = pos.x() / BUMP;
        double y = pos.y() / BUMP;
        double z = pos.z() / BUMP;
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        int z0 = (int) Math.floor(z);
        double sum = 0;
        for (int i = 0; i < 8; i++) {
            int cornerX = x0 + (i & 1);
            int cornerY = y0 + (i >> 1 & 1);
            int cornerZ = z0 + (i >> 2);
            sum += smooth(1 - Math.abs(x - cornerX)) * smooth(1 - Math.abs(y - cornerY)) * smooth(1 - Math.abs(z - cornerZ))
                * scatter(cornerX, cornerY, cornerZ);
        }
        return sum;
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    private double scatter(int x, int y, int z) {
        long hash = noise + x * 0x9E3779B97F4A7C15L + y * 0xC2B2AE3D27D4EB4FL + z * 0x165667B19E3779F9L;
        hash = (hash ^ hash >>> 31) * 0xBF58476D1CE4E5B9L;
        hash = (hash ^ hash >>> 29) * 0x94D049BB133111EBL;
        return ((hash ^ hash >>> 32) & 0xFFFFFF) / (double) 0x1000000;
    }

    // --------------------------------------------------------- Boden und Schmuck

    void soil(Pos pos, String block) {
        hollow.remove(pos);
        hollow.put(pos, new Block(pos.x(), pos.y(), pos.z(), Part.SOIL, block));
    }

    /** Räumt eine Stelle, auch Holz, das schon gezeichnet ist. */
    void hollow(Pos pos) {
        timber.remove(pos);
        foliage.remove(pos);
        hollow.put(pos, new Block(pos.x(), pos.y(), pos.z(), Part.HOLLOW, "air"));
    }

    private void ornament(Pos pos, String block) {
        if (!timber.containsKey(pos) && !foliage.containsKey(pos) && !hollow.containsKey(pos)) {
            ornaments.putIfAbsent(pos, new Block(pos.x(), pos.y(), pos.z(), Part.ORNAMENT, block));
        }
    }

    /** Schnee in Flecken auf allem, was nach oben offen ist. */
    void snow(double share) {
        settle();
        Set<Long> covered = new HashSet<>();
        List<Pos> all = new ArrayList<>(foliage.keySet());
        all.addAll(timber.keySet());
        all.sort((a, b) -> b.y() - a.y());
        for (Pos pos : all) {
            if (covered.add((long) pos.x() << 32 | pos.z() & 0xFFFFFFFFL) && pos.y() >= 0 && bump(pos.plus(40, 0, 40)) < share) {
                ornament(pos.plus(0, 1, 0), "snow[layers=1]");
            }
        }
    }

    /** Moos auf den Wurzeln und dem Fuß des Stamms. */
    void mossOnRoots(double share, int highest) {
        for (Pos pos : timber()) {
            Pos above = pos.plus(0, 1, 0);
            if (pos.y() >= -1 && pos.y() < highest && isOpen(above) && bump(pos.plus(80, 0, 80)) < share) {
                ornament(above, "moss_carpet");
            }
        }
    }

    /** Hängt etwas unter Astholz, gut verteilt und von außen zu sehen. gap: Mindestabstand untereinander. */
    void hangFromBranches(String block, int count, int gap, int lowest) {
        List<Pos> spots = new ArrayList<>(timber.keySet());
        spots.removeIf(pos -> pos.y() <= lowest || !canHang(pos.plus(0, -1, 0)));
        Collections.shuffle(spots, random);
        List<Pos> used = new ArrayList<>();
        for (Pos spot : spots) {
            if (used.size() == count) {
                return;
            }
            if (used.stream().allMatch(other -> Math.abs(other.x() - spot.x()) + Math.abs(other.y() - spot.y())
                + Math.abs(other.z() - spot.z()) >= gap)) {
                used.add(spot);
                foliage.remove(spot.plus(0, -1, 0));
                ornament(spot.plus(0, -1, 0), block);
            }
        }
    }

    private boolean canHang(Pos pos) {
        if (timber.containsKey(pos) || ornaments.containsKey(pos)) {
            return false;
        }
        for (int far = 1; far <= 2; far++) {
            if (isOpen(pos.plus(far, 0, 0)) || isOpen(pos.plus(-far, 0, 0)) || isOpen(pos.plus(0, 0, far)) || isOpen(pos.plus(0, 0, -far))) {
                return true;
            }
        }
        return false;
    }

    /** Strähnen aus Moos unter dem Laub, das untere Ende läuft spitz aus. */
    void moss(double share, int longest) {
        settle();
        for (Pos pos : List.copyOf(foliage.keySet())) {
            if (isOpen(pos.plus(0, -1, 0)) && chance(share)) {
                int length = count(1, longest);
                for (int i = 1; i <= length && pos.y() - i > 1 && isOpen(pos.plus(0, -i, 0)); i++) {
                    boolean tip = i == length || pos.y() - i == 2 || !isOpen(pos.plus(0, -i - 1, 0));
                    ornament(pos.plus(0, -i, 0), "pale_hanging_moss[tip=" + tip + "]");
                }
            }
        }
    }

    /** Lianen an den Seiten von Stamm und Laub. */
    void vines(double share, int longest) {
        settle();
        List<Pos> all = new ArrayList<>(foliage.keySet());
        all.addAll(timber.keySet());
        for (Pos pos : all) {
            int side = random.nextInt(4);
            int dx = side == 0 ? 1 : side == 1 ? -1 : 0;
            int dz = side == 2 ? 1 : side == 3 ? -1 : 0;
            if (pos.y() < 3 || !isOpen(pos.plus(dx, 0, dz)) || !chance(share)) {
                continue;
            }
            String block = "vine[" + (side == 0 ? "west" : side == 1 ? "east" : side == 2 ? "north" : "south") + "=true]";
            int length = count(1, longest);
            for (int i = 0; i < length && pos.y() - i > 1 && isOpen(pos.plus(dx, -i, dz)); i++) {
                ornament(pos.plus(dx, -i, dz), block);
            }
        }
    }

    private boolean isOpen(Pos pos) {
        return !timber.containsKey(pos) && !foliage.containsKey(pos) && !ornaments.containsKey(pos);
    }

    /** Wirft Laub ab, das nicht halten würde, damit darauf nichts liegt und nichts daran hängt. */
    private void settle() {
        Set<Pos> kept = new HashSet<>();
        TreePlan.of(allBlocks()).blocks().forEach(block -> kept.add(block.pos()));
        foliage.keySet().retainAll(kept);
    }

    private List<Block> allBlocks() {
        List<Block> all = new ArrayList<>(hollow.values());
        all.removeIf(block -> timber.containsKey(block.pos()));
        all.addAll(timber.values());
        foliage.forEach((pos, block) -> {
            if (!timber.containsKey(pos) && !hollow.containsKey(pos)) {
                all.add(block);
            }
        });
        all.addAll(ornaments.values());
        return all;
    }

    /** Schnittflächen, die offen zu sehen wären, bekommen Rinde. */
    private void closeEnds() {
        for (Block block : List.copyOf(timber.values())) {
            int dx = block.block().endsWith("[axis=x]") ? 1 : 0;
            int dy = block.block().endsWith("[axis=y]") ? 1 : 0;
            int dz = block.block().endsWith("[axis=z]") ? 1 : 0;
            boolean below = isCovered(block.pos().plus(-dx, -dy, -dz)) || dy == 1 && block.y() <= 0;
            if (block.part() == Part.TRUNK && !(isCovered(block.pos().plus(dx, dy, dz)) && below)) {
                timber.put(block.pos(), new Block(block.x(), block.y(), block.z(), Part.BARK, wood.bark()));
            }
        }
    }

    private boolean isCovered(Pos pos) {
        return timber.containsKey(pos) || foliage.containsKey(pos);
    }

    TreePlan plan() {
        settle();
        closeEnds();
        return TreePlan.of(allBlocks());
    }
}
