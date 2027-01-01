package io.github.trytobeatthemaster.serverplugin.roulette;

import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Felt;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Felt.Spot;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Wheel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Alles auf dem Tisch: Tuch, Felder, Kessel, Chips. Nur Anzeigen, nie gespeichert. Sie stehen in der Tischmitte, wo man sie sieht,
 * sagt ihre Verschiebung. Nur was sich mit dem Kessel dreht, steht in dessen Mitte und dreht sich mit seiner Blickrichtung.
 */
final class Furniture {

    private static final Quaternionf NONE = new Quaternionf();
    private static final Color CLEAR = Color.fromARGB(0, 0, 0, 0);
    private static final Display.Brightness LIGHT = new Display.Brightness(13, 15);
    private static final float VIEW = 0.7f;
    /** Höhe einer Textzeile bei Größe 1 */
    private static final float LINE = 0.25f;
    private static final double FIELD = 0.045;
    private static final double CHIP = 0.2;
    private static final double CHIP_THICK = 0.035;
    private static final int TALLEST = 6;
    private static final int GROW_TICKS = 8;
    private static final int UNFOLD_TICKS = 45;
    /** Kommt beim Aufbauen zum Schluss */
    private static final double LAST = 3.9;
    private static final double POCKET_FROM = 1.02;
    private static final double POCKET_TO = 1.4;

    private record Piece(Display display, Transformation rest, double u) {
    }

    private record Step(int tick, int number, Runnable run) {
    }

    /** Ein Stapel Chips eines Spielers auf einem Feld. */
    private record Stack(List<Piece> pieces) {
    }

    private final JavaPlugin plugin;
    private final World world;
    private final Place place;
    private final NamespacedKey marker;
    private final Location middle;
    private final Location hub;
    private final Quaternionf turn;
    private final List<Piece> fixed = new ArrayList<>();
    private final List<Display> rotor = new ArrayList<>();
    private final Map<Object, Stack> stacks = new HashMap<>();
    private final Map<UUID, BlockDisplay> highlights = new HashMap<>();
    private final List<Display> loose = new ArrayList<>();
    private final PriorityQueue<Step> steps = new PriorityQueue<>(Comparator.comparingInt(Step::tick).thenComparingInt(Step::number));
    private ItemDisplay ball;
    private TextDisplay sign;
    private int tick;
    private int scheduled;

    /** unfold: Alles wächst nacheinander aus der Platte, sonst steht es gleich da. */
    Furniture(JavaPlugin plugin, World world, Place place, NamespacedKey marker, boolean unfold) {
        this.plugin = plugin;
        this.world = world;
        this.place = place;
        this.marker = marker;
        middle = location(Felt.LENGTH / 2.0, Felt.WIDTH / 2.0, 0);
        hub = location(Felt.HUB_U, Felt.HUB_V, 0);
        turn = new Quaternionf().rotateY(place.turn());
        buildTable();
        buildFields();
        buildWheel();
        sign = spawn(TextDisplay.class, hub, transformation(new Vector3f(0, 1.05f, 0), NONE, new Vector3f(0.9f)), display -> {
            display.setBillboard(Display.Billboard.VERTICAL);
            display.setBackgroundColor(CLEAR);
            display.setShadowed(true);
        });
        fixed.add(new Piece(sign, sign.getTransformation(), LAST));
        if (unfold) {
            for (Piece piece : fixed) {
                piece.display.setTransformation(folded(piece.rest));
                later(3 + delay(piece), () -> glide(piece.display, piece.rest, GROW_TICKS));
            }
        }
    }

    /** Erst die Platte von einem Ende zum andern, der Kessel zuletzt. */
    private static int delay(Piece piece) {
        return piece.u >= 4 ? (int) ((piece.u - 4) * 3) : 24 + (int) (piece.u * 4);
    }

    static int unfoldTicks() {
        return UNFOLD_TICKS + GROW_TICKS;
    }

    // ------------------------------------------------------------------- Bauen

    Location location(double u, double v, double height) {
        Vector3d point = place.point(u, v, height);
        return new Location(world, point.x, point.y, point.z);
    }

    /** Verschiebung ab der Tischmitte. */
    private Vector3f offset(double u, double v, double height) {
        return turn.transform(new Vector3f((float) (u - Felt.LENGTH / 2.0), (float) height, (float) (Felt.WIDTH / 2.0 - v)));
    }

    private static Transformation transformation(Vector3f at, Quaternionf turned, Vector3f scale) {
        return new Transformation(at, new Quaternionf(turned), scale, new Quaternionf());
    }

    private static Transformation folded(Transformation rest) {
        return transformation(new Vector3f(rest.getTranslation()).add(0, 0.5f, 0), rest.getLeftRotation(), new Vector3f());
    }

    private <T extends Display> T spawn(Class<T> type, Location at, Transformation transformation, Consumer<T> setup) {
        return world.spawn(at, type, display -> {
            display.setPersistent(false);
            display.getPersistentDataContainer().set(marker, PersistentDataType.BOOLEAN, true);
            display.setViewRange(VIEW);
            display.setBrightness(LIGHT);
            display.setTransformation(transformation);
            setup.accept(display);
        });
    }

    /** Quader, dessen Unterseite mittig auf base steht. */
    private static Transformation block(Vector3f base, Quaternionf turned, double width, double height, double depth) {
        Vector3f corner = turned.transform(new Vector3f((float) (-width / 2), 0, (float) (-depth / 2))).add(base);
        return transformation(corner, turned, new Vector3f((float) width, (float) height, (float) depth));
    }

    private Piece box(Material material, double u, double v, double bottom, double width, double top, double depth, double angle) {
        Transformation rest = block(offset(u, v, bottom), new Quaternionf(turn).rotateY((float) angle), width, top - bottom, depth);
        return new Piece(spawn(BlockDisplay.class, middle, rest, display -> display.setBlock(material.createBlockData())), rest, u);
    }

    private void fix(Material material, double u, double v, double bottom, double width, double top, double depth) {
        fixed.add(box(material, u, v, bottom, width, top, depth, 0));
    }

    /** Vieleck aus gedrehten Rechtecken, von Weitem rund. */
    private List<Piece> disc(Material material, double u, double v, double radius, double bottom, double top, int rectangles) {
        List<Piece> pieces = new ArrayList<>();
        for (int i = 0; i < rectangles; i++) {
            pieces.add(box(material, u, v, bottom, 2 * radius, top, 2 * radius * Math.tan(Math.PI / 2 / rectangles), Math.PI * i / rectangles));
        }
        return pieces;
    }

    /** Liegt flach auf dem Tisch und steht für den, der vorne steht, richtig herum. */
    private Piece text(Component text, double u, double v, double height, float scale) {
        Quaternionf flat = new Quaternionf(turn).rotateX((float) -Math.PI / 2);
        Transformation rest = transformation(offset(u, v - LINE * scale / 2, height), flat, new Vector3f(scale));
        return new Piece(spawn(TextDisplay.class, middle, rest, display -> {
            display.text(text);
            display.setBackgroundColor(CLEAR);
        }), rest, u);
    }

    private void buildTable() {
        double length = Felt.LENGTH;
        double width = Felt.WIDTH;
        fix(Material.GREEN_CONCRETE, length / 2, width / 2, 0, length - 0.1, 0.02, width - 0.1);
        for (double v : new double[] {0.03, width - 0.03}) {
            fix(Material.DARK_OAK_PLANKS, length / 2, v, -0.02, length + 0.08, 0.1, 0.14);
            fix(Material.GOLD_BLOCK, length / 2, v < 1 ? 0 : width, -0.3, length + 0.03, -0.24, 0.03);
        }
        for (double u : new double[] {0.03, length - 0.03}) {
            fix(Material.DARK_OAK_PLANKS, u, width / 2, -0.02, 0.14, 0.1, width - 0.2);
            fix(Material.GOLD_BLOCK, u < 1 ? 0 : length, width / 2, -0.3, 0.03, -0.24, width + 0.03);
        }
        for (double u : new double[] {0.4, length / 2, length - 0.4}) {
            for (double v : new double[] {0.4, width - 0.4}) {
                fix(Material.DARK_OAK_LOG, u, v, -1, 0.3, -0.5, 0.3);
                fix(Material.GOLD_BLOCK, u, v, -1, 0.36, -0.94, 0.36);
            }
        }
    }

    /** Unter den Feldern liegt Weiß, durch die Lücken sieht man es als Linien. */
    private void buildFields() {
        for (Spot field : Felt.FIELDS) {
            double width = field.toU() - field.fromU();
            double depth = field.toV() - field.fromV();
            fix(Material.WHITE_CONCRETE, field.u(), field.v(), 0.01, width + 0.03, 0.03, depth + 0.03);
            fix(ground(field), field.u(), field.v(), 0.02, width - 0.03, FIELD, depth - 0.03);
            fixed.add(text(Component.text(label(field), NamedTextColor.WHITE), field.u(), field.v(), FIELD + 0.006, size(field)));
        }
    }

    private static Material ground(Spot field) {
        String title = field.bet().title();
        if (field.bet().numbers().size() == 1) {
            return material(field.bet().numbers().getFirst());
        }
        return title.equals("Rot") ? Material.RED_CONCRETE : title.equals("Schwarz") ? Material.BLACK_CONCRETE : Material.GREEN_CONCRETE;
    }

    private static Material material(int number) {
        return switch (Wheel.color(number)) {
            case ROT -> Material.RED_CONCRETE;
            case SCHWARZ -> Material.BLACK_CONCRETE;
            case NULL -> Material.LIME_CONCRETE;
        };
    }

    private static String label(Spot field) {
        return field.bet().title().endsWith("Kolonne") ? "2:1" : field.bet().title();
    }

    private static float size(Spot field) {
        return switch (field.bet().numbers().size()) {
            case 1 -> 1.35f;
            case 12 -> field.bet().title().endsWith("Kolonne") ? 0.9f : 1.3f;
            default -> 0.8f;
        };
    }

    private void buildWheel() {
        double u = Felt.HUB_U;
        double v = Felt.HUB_V;
        int segments = 16;
        for (int i = 0; i < segments; i++) {
            double angle = 2 * Math.PI * i / segments;
            double radius = Felt.HUB_RADIUS - 0.08;
            fixed.add(box(Material.DARK_OAK_PLANKS, u + Math.cos(angle) * radius, v + Math.sin(angle) * radius, 0, 0.16, 0.3,
                2 * Felt.HUB_RADIUS * Math.tan(Math.PI / segments), angle));
        }
        fixed.addAll(disc(Material.BROWN_CONCRETE, u, v, Felt.HUB_RADIUS - 0.14, 0.02, 0.12, 8));
        fixed.addAll(disc(Material.YELLOW_TERRACOTTA, u, v, POCKET_TO + 0.03, 0.05, 0.14, 8));
        fixed.addAll(disc(Material.BROWN_TERRACOTTA, u, v, POCKET_FROM + 0.02, 0.06, 0.2, 8));
        fixed.addAll(disc(Material.BROWN_CONCRETE, u, v, 0.7, 0.07, 0.26, 8));
        for (int number : Wheel.ORDER) {
            buildPocket(number);
        }
        spindle(0.2, 0.55, 0.2, 0);
        spindle(0.9, 0.06, 0.06, 0.36);
        spindle(0.06, 0.06, 0.9, 0.36);
        spindle(0.13, 0.15, 0.13, 0.55);
    }

    private void spindle(double width, double height, double depth, double bottom) {
        turning(BlockDisplay.class, block(new Vector3f(0, (float) bottom, 0), NONE, width, height, depth),
            display -> display.setBlock(Material.GOLD_BLOCK.createBlockData()));
    }

    private <T extends Display> void turning(Class<T> type, Transformation rest, Consumer<T> setup) {
        T display = spawn(type, hub, rest, setup);
        display.setTeleportDuration(3);
        rotor.add(display);
        fixed.add(new Piece(display, rest, LAST));
    }

    private void buildPocket(int number) {
        double angle = Wheel.angle(number);
        Vector3f out = new Vector3f((float) Math.cos(angle), 0, (float) Math.sin(angle));
        float center = (float) ((POCKET_FROM + POCKET_TO) / 2);
        turning(BlockDisplay.class, block(new Vector3f(out).mul(center).add(0, 0.08f, 0), new Quaternionf().rotateY((float) -angle),
            POCKET_TO - POCKET_FROM, 0.08, 0.185), display -> display.setBlock(material(number).createBlockData()));
        float scale = 0.55f;
        Vector3f at = new Vector3f(out).mul((float) POCKET_TO - 0.1f - LINE * scale / 2).add(0, 0.168f, 0);
        turning(TextDisplay.class, transformation(at, new Quaternionf().rotateY((float) (-angle - Math.PI / 2)).rotateX((float) -Math.PI / 2),
            new Vector3f(scale)), display -> {
            display.text(Component.text(number, NamedTextColor.WHITE));
            display.setBackgroundColor(CLEAR);
        });
    }

    // ------------------------------------------------------------------ Bewegen

    /** Einmal je Tick. */
    void tick() {
        tick++;
        while (!steps.isEmpty() && steps.peek().tick <= tick) {
            steps.poll().run.run();
        }
    }

    private void later(int ticks, Runnable run) {
        steps.add(new Step(tick + ticks, scheduled++, run));
    }

    private static void glide(Display display, Transformation to, int ticks) {
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(to);
    }

    /** yaw in Grad, im Uhrzeigersinn. Mehr als jeden zweiten Tick braucht es nicht. */
    void turnWheel(double yaw) {
        rotor.forEach(display -> display.setRotation((float) yaw, 0));
    }

    /** angle im Bogenmaß im Uhrzeigersinn, wie er auch beim Kessel zählt. */
    Location ballAt(double angle, double radius, double height) {
        return hub.clone().add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
    }

    void moveBall(Location to, int ticks) {
        if (ball == null) {
            ball = spawn(ItemDisplay.class, to, transformation(new Vector3f(), NONE, new Vector3f(0.17f)), display -> {
                display.setItemStack(new ItemStack(Material.SNOWBALL));
                display.setBillboard(Display.Billboard.CENTER);
            });
        }
        ball.setTeleportDuration(ticks);
        ball.teleport(to);
    }

    void takeBall() {
        if (ball != null) {
            ball.remove();
            ball = null;
        }
    }

    Location hub() {
        return hub.clone();
    }

    void sign(Component text) {
        sign.text(text);
    }

    // -------------------------------------------------------------------- Chips

    /** key: wem der Stapel auf welchem Feld gehört. color: wievielte Farbe. */
    void stack(Object key, Spot spot, int color, Material material, long amount) {
        clear(key);
        int height = Math.clamp(1 + 63 - Long.numberOfLeadingZeros(amount), 1, TALLEST);
        // Jede Farbe liegt etwas anders, damit man mehrere auf einem Feld sieht
        double u = spot.u() + (color == 0 ? 0 : 0.1 * Math.cos(color * 2.4));
        double v = spot.v() + (color == 0 ? 0 : 0.14 * Math.sin(color * 2.4));
        double top = FIELD + height * CHIP_THICK + color * 0.001;
        List<Piece> pieces = new ArrayList<>(disc(material, u, v, CHIP / 2, FIELD, top, 4));
        pieces.addAll(disc(Material.WHITE_CONCRETE, u, v, CHIP / 2 * 0.72, FIELD, top + 0.004, 4));
        pieces.add(text(Component.text(amount, TextColor.color(0x1B1B1F)), u, v, top + 0.01, amount > 99 ? 0.3f : 0.4f));
        stacks.put(key, new Stack(pieces));
    }

    void clear(Object key) {
        Stack old = stacks.remove(key);
        if (old != null) {
            old.pieces.forEach(piece -> piece.display.remove());
        }
    }

    /** Verlorenes zieht der Kessel ein, Gewonnenes fliegt zu dem, dem es gehört. to: null für den Kessel. */
    void sweep(Object key, Location to) {
        Stack stack = stacks.remove(key);
        if (stack == null) {
            return;
        }
        Location goal = to == null ? location(Felt.HUB_U, Felt.HUB_V, 0.4) : to;
        Vector3f target = goal.toVector().subtract(middle.toVector()).toVector3f();
        int ticks = to == null ? 14 : 20;
        for (Piece piece : stack.pieces) {
            loose.add(piece.display);
            glide(piece.display, transformation(target, piece.rest.getLeftRotation(), new Vector3f(0.01f)), ticks);
            later(ticks, () -> drop(piece.display));
        }
    }

    private void drop(Display display) {
        display.remove();
        loose.remove(display);
    }

    /** Markierung auf der gezogenen Zahl. */
    void mark(int number, int ticks) {
        Spot field = Felt.FIELDS.stream().filter(one -> one.bet().numbers().equals(List.of(number))).findFirst().orElseThrow();
        List<Piece> pieces = new ArrayList<>(disc(Material.GOLD_BLOCK, field.u(), field.v() + 0.2, 0.09, FIELD, 0.24, 4));
        pieces.addAll(disc(Material.DIAMOND_BLOCK, field.u(), field.v() + 0.2, 0.05, 0.2, 0.34, 2));
        for (Piece piece : pieces) {
            loose.add(piece.display);
            piece.display.setTransformation(folded(piece.rest));
            later(2, () -> glide(piece.display, piece.rest, 5));
            later(ticks, () -> drop(piece.display));
        }
    }

    /** Leuchtender Rahmen auf dem, was der Spieler gerade anvisiert. Nur er sieht ihn. spot darf null sein. */
    void highlight(Player player, Spot spot) {
        BlockDisplay shown = highlights.get(player.getUniqueId());
        if (spot == null) {
            if (shown != null) {
                shown.remove();
                highlights.remove(player.getUniqueId());
            }
            return;
        }
        Transformation rest = block(offset((spot.fromU() + spot.toU()) / 2, (spot.fromV() + spot.toV()) / 2, FIELD + 0.012), turn,
            spot.toU() - spot.fromU(), 0.012, spot.toV() - spot.fromV());
        if (shown != null && shown.isValid()) {
            if (!shown.getTransformation().equals(rest)) {
                glide(shown, rest, 2);
            }
            return;
        }
        shown = spawn(BlockDisplay.class, middle, rest, display -> {
            display.setBlock(Material.YELLOW_STAINED_GLASS.createBlockData());
            display.setVisibleByDefault(false);
        });
        player.showEntity(plugin, shown);
        highlights.put(player.getUniqueId(), shown);
    }

    /** Nimmt Rahmen von Leuten weg, die nicht mehr da sind. */
    void keepHighlights(Set<UUID> present) {
        highlights.entrySet().removeIf(entry -> {
            if (present.contains(entry.getKey())) {
                return false;
            }
            entry.getValue().remove();
            return true;
        });
    }

    // ------------------------------------------------------------------- Abbauen

    /** Klappt alles wieder ein, der Kessel zuletzt und mit Schwung. Danach {@link #remove}. */
    void fold() {
        steps.clear();
        sign.text(Component.empty());
        for (Piece piece : fixed) {
            boolean spins = rotor.contains(piece.display);
            later(1 + delay(piece), () -> glide(piece.display, spins
                ? transformation(new Vector3f(0, 2.2f, 0), piece.rest.getLeftRotation(), new Vector3f(0.01f)) : folded(piece.rest),
                spins ? 20 : GROW_TICKS));
        }
    }

    boolean isStanding() {
        return sign.isValid();
    }

    void remove() {
        steps.clear();
        fixed.forEach(piece -> piece.display.remove());
        loose.forEach(Entity::remove);
        List.copyOf(stacks.keySet()).forEach(this::clear);
        highlights.values().forEach(Entity::remove);
        highlights.clear();
        takeBall();
    }

    /** Räumt weg, was nach einem abgebrochenen Neuladen übrig ist. */
    static void sweepUp(World world, NamespacedKey marker) {
        world.getEntitiesByClass(Display.class).stream().filter(display -> display.getPersistentDataContainer().has(marker))
            .forEach(Entity::remove);
    }
}
