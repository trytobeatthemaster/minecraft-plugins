package io.github.trytobeatthemaster.serverplugin.pokern;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Den;
import io.github.trytobeatthemaster.serverplugin.pokern.spiel.Card;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Was auf dem Tisch liegt: Tuch, Karten, Einsätze. Alles nur Anzeige und nie gespeichert. Alle Anzeigen stehen an derselben Stelle über
 * der Tischmitte, wo man sie sieht, sagt allein ihre Verschiebung. So gleiten sie, ohne dass sich eine Entity bewegt.
 */
final class Table {

    /** Karte bei Größe 1: drei Zeilen zu 10 Pixeln hoch und 20 Pixel breit, 40 Pixel sind ein Block */
    private static final float CARD_HEIGHT = 0.75f;
    private static final float CARD_WIDTH = 0.5f;
    /** Die leere Zeile hält alle Karten gleich breit */
    private static final String BLANK = "\n     ";
    private static final float HAND_SIZE = 0.5f;
    private static final float BOARD_SIZE = 0.56f;
    private static final float GAP = 0.03f;
    /** Vor der Brust, über den verschränkten Armen */
    private static final float HAND_HEIGHT = 1.12f;
    private static final float HAND_FORWARD = 0.46f;
    private static final float HAND_GAP = 0.06f;
    private static final float LEAN = (float) Math.toRadians(-20);
    private static final float FAN = (float) Math.toRadians(7);
    /** Rand vor dem Spieler, dort liegt sein Vorrat */
    private static final float EDGE = 0.17f;
    private static final float CHIP = 0.24f;
    private static final float CHIP_THICK = 0.022f;
    /** So viele Einsätze zeigt ein Stück auf dem Haufen */
    private static final int PER_CHIP = 8;
    private static final int MOST_CHIPS = 3;
    private static final float CLOTH = 0.015f;
    private static final float CLOTH_MARGIN = 0.05f;
    private static final int GLIDE = 6;

    private static final Color FRONT = Color.fromRGB(0xF6F0DE);
    private static final Color BACK = Color.fromRGB(0x8A1F2B);
    private static final Color CLEAR = Color.fromARGB(0, 0, 0, 0);
    private static final TextColor BLACK_INK = TextColor.color(0x1B1B1F);
    private static final TextColor RED_INK = TextColor.color(0xC4161C);

    private record Piece(Display display, boolean card) {
    }

    private final class Seat {
        private final Location spot;
        /** Zeigt vom Platz zum Tisch */
        private final Vector3f forward;
        private final Quaternionf facing;
        private final List<Piece> chips = new ArrayList<>();
        private final List<Piece> fronts = new ArrayList<>();
        private final List<Piece> backs = new ArrayList<>();
        private Piece note;

        private Seat(Location spot, Vector3f forward) {
            this.spot = spot;
            this.forward = forward;
            facing = new Quaternionf().rotateY((float) Math.atan2(-forward.x, -forward.z));
        }

        /** right: aus Sicht des Spielers */
        private Vector3f point(float right, float up, float ahead) {
            Vector3f side = facing.transform(new Vector3f(1, 0, 0));
            return spot.toVector().subtract(anchor.toVector()).toVector3f().add(side.mul(right))
                .add(forward.x * ahead, up, forward.z * ahead);
        }
    }

    private final JavaPlugin plugin;
    private final World world;
    private final NamespacedKey marker;
    private final Stake stake;
    /** Mitte der Tischplatte */
    private final Location anchor;
    private final Vector3f size;
    /** Dreht alles so, dass es längs auf dem Tisch liegt */
    private final Quaternionf along;
    private final float boardSize;
    private final List<Seat> seats = new ArrayList<>();
    private final List<Block> furniture = new ArrayList<>();
    private final List<Material> built;
    private final List<Piece> board = new ArrayList<>();
    private final List<Piece> pot = new ArrayList<>();
    private final List<Piece> pieces = new ArrayList<>();
    private Piece potNote;
    private boolean covered;

    private Table(JavaPlugin plugin, World world, Den den, NamespacedKey marker, Stake stake) {
        this.plugin = plugin;
        this.world = world;
        this.marker = marker;
        this.stake = stake;
        BoundingBox top = null;
        for (Pos pos : den.table()) {
            Block block = world.getBlockAt(pos.x(), pos.y(), pos.z());
            furniture.add(block);
            BoundingBox box = new BoundingBox(block.getX(), block.getY(), block.getZ(), block.getX() + 1, height(block),
                block.getZ() + 1);
            top = top == null ? box : top.union(box);
        }
        anchor = new Location(world, top.getCenterX(), top.getMaxY(), top.getCenterZ());
        size = new Vector3f((float) top.getWidthX(), 0, (float) top.getWidthZ());
        along = new Quaternionf().rotateY(size.x >= size.z ? 0 : (float) Math.PI / 2);
        boardSize = Math.min(BOARD_SIZE, (Math.max(size.x, size.z) - 2 * CLOTH_MARGIN - 6 * GAP) / 5 / CARD_WIDTH);
        for (Pos pos : den.seats()) {
            Block block = world.getBlockAt(pos.x(), pos.y(), pos.z());
            double floor = height(block);
            furniture.add(floor > pos.y() ? block : block.getRelative(0, -1, 0));
            Location spot = new Location(world, pos.x() + 0.5, floor, pos.z() + 0.5);
            // Gerade auf den nächsten Tischblock zu
            Location near = den.table().stream().map(part -> new Location(world, part.x() + 0.5, floor, part.z() + 0.5))
                .min((a, b) -> Double.compare(a.distanceSquared(spot), b.distanceSquared(spot))).orElseThrow();
            seats.add(new Seat(spot, near.toVector().subtract(spot.toVector()).toVector3f().normalize()));
        }
        built = furniture.stream().map(Block::getType).toList();
    }

    /** null, wenn dort kein Tisch mehr steht. Der Chunk muss geladen sein. */
    static Table at(JavaPlugin plugin, World world, Den den, NamespacedKey marker, Stake stake) {
        boolean stands = den.table().stream().map(pos -> world.getBlockAt(pos.x(), pos.y(), pos.z()))
            .noneMatch(Block::isPassable);
        return stands ? new Table(plugin, world, den, marker, stake) : null;
    }

    /** Oberkante des Blocks, worauf man stehen oder etwas ablegen kann. */
    private static double height(Block block) {
        return block.getY() + block.getCollisionShape().getBoundingBoxes().stream().mapToDouble(BoundingBox::getMaxY).max().orElse(0);
    }

    int seats() {
        return seats.size();
    }

    Location middle() {
        return anchor.clone();
    }

    /** Wo der Spieler steht, zum Tisch gewandt. */
    Location seat(int seat) {
        Seat place = seats.get(seat);
        return place.spot.clone().setDirection(Vector.fromJOML(place.forward));
    }

    /** Alles noch da, worauf und woran sie sitzen. */
    boolean intact() {
        return furniture.stream().allMatch(block -> world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4))
            && furniture.stream().map(Block::getType).toList().equals(built);
    }

    // ---------------------------------------------------------------- Anzeigen

    private <T extends Display> Piece piece(Class<T> type, boolean card, Vector3f from, Quaternionf turn, float scale, Consumer<T> setup) {
        T display = world.spawn(anchor, type, one -> {
            one.setPersistent(false);
            one.getPersistentDataContainer().set(marker, PersistentDataType.BOOLEAN, true);
            one.setViewRange(0.4f);
            one.setTransformation(new Transformation(from, turn, new Vector3f(scale), new Quaternionf()));
            setup.accept(one);
        });
        Piece piece = new Piece(display, card);
        pieces.add(piece);
        return piece;
    }

    private static void move(Piece piece, Vector3f to, Quaternionf turn, float scale) {
        piece.display.setInterpolationDelay(0);
        piece.display.setInterpolationDuration(GLIDE);
        piece.display.setTransformation(new Transformation(to, turn, new Vector3f(scale), new Quaternionf()));
    }

    private void remove(List<Piece> gone) {
        gone.forEach(piece -> piece.display.remove());
        pieces.removeAll(gone);
        gone.clear();
    }

    private static void write(TextDisplay display, Component text, Color ground) {
        display.text(text);
        display.setBackgroundColor(ground);
    }

    private static Component face(Card card) {
        return Component.text(card.corner() + "\n" + card.suit().sign() + BLANK, card.suit().red() ? RED_INK : BLACK_INK);
    }

    private static Component back() {
        return Component.text(BLANK + "\n ❄ ", TextColor.color(0xE8C9A0));
    }

    /** Liegend: die Schrift zeigt nach oben. */
    private Quaternionf flat() {
        return new Quaternionf(along).rotateX((float) -Math.PI / 2);
    }

    /** Eine Karte kommt aus der Tischmitte an ihren Platz geflogen. */
    private Piece card(Component text, Color ground, Vector3f to, Quaternionf turn, float scale) {
        Piece piece = piece(TextDisplay.class, true, new Vector3f(0, 0.1f, 0), flat(), scale / 2, display -> {
            write(display, text, ground);
            // Im Keller soll man sie noch lesen können
            display.setBrightness(new Display.Brightness(12, 0));
        });
        later(() -> move(piece, to, turn, covered ? 0 : scale));
        return piece;
    }

    /** Erst muss die Anzeige beim Spieler angekommen sein, sonst gleitet nichts. */
    private void later(Runnable step) {
        Bukkit.getScheduler().runTaskLater(plugin, step, 2);
    }

    void sound(Sound sound, float pitch) {
        world.playSound(anchor, sound, SoundCategory.NEUTRAL, 0.5f, pitch);
    }

    // ---------------------------------------------------------------- Handgriffe

    /** Ein Abend beginnt: Das Tuch kommt auf den Tisch. */
    void layCloth() {
        Vector3f corner = new Vector3f(CLOTH_MARGIN - size.x / 2, 0.002f, CLOTH_MARGIN - size.z / 2);
        Vector3f cover = new Vector3f(size.x - 2 * CLOTH_MARGIN, CLOTH, size.z - 2 * CLOTH_MARGIN);
        piece(BlockDisplay.class, false, corner, new Quaternionf(), 1, display -> {
            display.setBlock(Material.GREEN_WOOL.createBlockData());
            display.setTransformation(new Transformation(corner, new Quaternionf(), cover, new Quaternionf()));
        });
        potNote = note(new Vector3f(0, 0.62f, 0), 0.5f);
        sound(Sound.BLOCK_WOOL_PLACE, 0.8f);
    }

    private Piece note(Vector3f at, float scale) {
        return piece(TextDisplay.class, false, at, new Quaternionf(), scale, display -> {
            display.setBillboard(Display.Billboard.CENTER);
            display.setBackgroundColor(CLEAR);
            display.setShadowed(true);
        });
    }

    /** Zwei Karten in die Hand: Er sieht sie, alle gegenüber nur die Rückseite. */
    void deal(int number, List<Card> hand) {
        Seat seat = seats.get(number);
        for (int i = 0; i < hand.size(); i++) {
            float side = i == 0 ? -1 : 1;
            Quaternionf turn = new Quaternionf(seat.facing).rotateX(LEAN).rotateZ(-side * FAN);
            // Breiter als er selbst, damit man schräg von hinten hineinsehen kann
            Vector3f to = seat.point(side * (CARD_WIDTH * HAND_SIZE / 2 + HAND_GAP), HAND_HEIGHT, HAND_FORWARD + i * 0.01f);
            Quaternionf around = new Quaternionf(turn).rotateY((float) Math.PI);
            seat.fronts.add(card(face(hand.get(i)), FRONT, to, turn, HAND_SIZE));
            seat.backs.add(card(back(), BACK, new Vector3f(to).add(around.transform(new Vector3f(0, 0, 0.004f))), around, HAND_SIZE));
        }
        sound(Sound.ITEM_BOOK_PAGE_TURN, 1.4f);
    }

    /** Wer passt oder geht, dessen Karten sind weg. */
    void fold(int number) {
        remove(seats.get(number).fronts);
        remove(seats.get(number).backs);
        sound(Sound.ITEM_BOOK_PAGE_TURN, 0.8f);
    }

    /** Dreht seine Karten um, sodass alle sie sehen. Hatte er eine im Ärmel, ist sie jetzt dabei. */
    void show(int number, List<Card> hand) {
        Seat seat = seats.get(number);
        for (int i = 0; i < seat.backs.size(); i++) {
            write((TextDisplay) seat.fronts.get(i).display, face(hand.get(i)), FRONT);
            write((TextDisplay) seat.backs.get(i).display, face(hand.get(i)), FRONT);
        }
        sound(Sound.ITEM_BOOK_PAGE_TURN, 1);
    }

    /** Eine weitere Karte in die Mitte. */
    void open(Card card) {
        float step = CARD_WIDTH * boardSize + GAP;
        // Der Ursprung einer Karte liegt unten in der Mitte
        Vector3f to = new Vector3f((board.size() - 2) * step, CLOTH + 0.006f, CARD_HEIGHT * boardSize / 2);
        board.add(card(face(card), FRONT, along.transform(to), flat(), boardSize));
        sound(Sound.ITEM_BOOK_PAGE_TURN, 1.2f);
    }

    /** Alle Karten wieder vom Tisch. */
    void clear() {
        remove(board);
        for (Seat seat : seats) {
            remove(seat.fronts);
            remove(seat.backs);
        }
    }

    /** Was über seinem Platz steht, leer für nichts. */
    void note(int number, String text) {
        Seat seat = seats.get(number);
        if (seat.note == null) {
            seat.note = note(seat.point(0, 0, 0.5f + EDGE).setComponent(1, 0.08f), 0.4f);
        }
        ((TextDisplay) seat.note.display).text(Component.text(text, NamedTextColor.WHITE));
    }

    /** Vorräte und Topf so, wie sie jetzt sind. */
    void stakes(int[] stacks, int inPot) {
        for (int i = 0; i < seats.size(); i++) {
            Seat seat = seats.get(i);
            pile(seat.chips, stacks[i], seat.point(0.3f, 0, 0.5f + EDGE).setComponent(1, 0));
        }
        pile(pot, inPot, along.transform(new Vector3f(Math.max(size.x, size.z) / 2 - 0.12f, 0, 0)));
        ((TextDisplay) potNote.display).text(inPot == 0 ? Component.empty()
            : Component.text("Topf: " + stake.count(inPot), NamedTextColor.GOLD));
    }

    private void pile(List<Piece> pile, int amount, Vector3f place) {
        int wanted = Math.min(MOST_CHIPS, Math.ceilDiv(amount, PER_CHIP));
        while (pile.size() > wanted) {
            Piece top = pile.removeLast();
            top.display.remove();
            pieces.remove(top);
        }
        while (pile.size() < wanted) {
            int i = pile.size();
            // Jedes Stück etwas verdreht und verrutscht, niemand stapelt ordentlich
            Vector3f to = new Vector3f(place).add(0.02f * (i % 2 * 2 - 1), CLOTH + 0.012f + i * CHIP_THICK, 0.015f * (i % 3 - 1));
            Quaternionf turn = new Quaternionf().rotateY(i * 2.1f).rotateX(stake.flat() ? (float) Math.PI / 2 : 0);
            pile.add(piece(ItemDisplay.class, false, to, turn, CHIP, display -> display.setItemStack(new ItemStack(stake.item()))));
        }
    }

    /** Karten schnell verschwinden lassen, wenn jemand hereinkommt, und danach wieder hervorholen. */
    void cover(boolean cover) {
        if (covered == cover) {
            return;
        }
        covered = cover;
        for (Piece piece : pieces) {
            if (piece.card) {
                Transformation now = piece.display.getTransformation();
                move(piece, now.getTranslation(), now.getLeftRotation(), cover ? 0 : board.contains(piece) ? boardSize : HAND_SIZE);
            }
        }
        sound(Sound.ITEM_BOOK_PAGE_TURN, cover ? 1.8f : 1);
    }

    void remove() {
        pieces.forEach(piece -> piece.display.remove());
        pieces.clear();
    }

    /** Räumt weg, was nach einem abgebrochenen Neuladen übrig ist. */
    static void sweep(World world, NamespacedKey marker) {
        world.getEntitiesByClass(Display.class).stream().filter(display -> display.getPersistentDataContainer().has(marker))
            .forEach(Entity::remove);
    }
}
