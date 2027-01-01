package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Backup;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Builder;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Premises;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.Town;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.Planner.Design;
import io.github.trytobeatthemaster.serverplugin.wald.PlacedLogs;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;

/**
 * Eine Baustelle des Orts. Wer zusieht, sieht jeden Block aus einer Hand kommen, sonst wächst sie leise. Läuft im Haupt-Thread.
 */
final class Yard extends Premises {

    /** So lange darf eine Baustelle je Tick rechnen. */
    private static final long TICK_NANOS = 2_000_000;
    private static final int SINGLE_EVERY = 20;
    /** So viele Blöcke je Tick, wenn der Anfang eines Orts vor Zuschauern entsteht: ein Haus in einer halben Minute. */
    private static final int BRISK = 2;
    /** So viel von Spielern darf im Weg sein, dann wird drumherum gebaut. Steht dort mehr, ist es keine Fackel mehr. */
    private static final int MOST_KEPT = 12;
    /** Wer so lange nichts von sich hören ließ, schläft, flieht oder redet gerade. */
    private static final int LOST_TICKS = 20;
    private static final int SOFT_LANDING = 15 * 20;

    private final Design design;
    private final Tract tract;
    private final Map<Long, Integer> marks;
    private final Set<Pos> touched;
    private final List<ResidentHand> hands = new ArrayList<>();
    private final Footing footing;
    /** Hier wollte der Ort bauen, es steht aber etwas von einem Spieler. */
    private final Set<Pos> kept = new HashSet<>();
    private Builder builder;
    private double share;
    private int prepared;
    private boolean built;
    private boolean emptied;

    /** @param marks was die Chunks beim Planen zeigten */
    Yard(Plugin plugin, PlacedLogs logs, World world, Design design, Map<Long, Integer> marks) {
        super(plugin, logs, spot(world, design.deed().parcel()), new Task(design.before(), design.plan(), design.old(), design.materials()));
        this.design = design;
        this.marks = marks;
        tract = new Tract(design.deed().parcel());
        touched = design.plan().touched();
        footing = new Footing(this, tract, design.plan().target());
    }

    private static Spot spot(World world, Parcel parcel) {
        return new Spot(world, parcel.x(), parcel.floor(), parcel.z(), new Tract(parcel).extent());
    }

    Deed deed() {
        return design.deed();
    }

    Town town() {
        return design.town();
    }

    Tract tract() {
        return tract;
    }

    // -------------------------------------------------------------------- Ablauf

    boolean isLoaded() {
        return isLoaded(1);
    }

    /**
     * Ein Tick. Nur aufrufen, wenn {@link #isLoaded} gilt.
     *
     * @param most bis zu diesem Anteil
     * @return true, sobald alles steht oder alles zurückgenommen ist
     */
    boolean tick(Audience audience, double most) {
        share = most;
        if (deed().isLeaving()) {
            return restore();
        }
        if (builder == null) {
            prepare();
            return false;
        }
        if (built) {
            // Wer beim Bauen einen Stamm wegschlägt, bringt das Gedächtnis durcheinander
            rememberLogs(design.plan().target().blocks());
            return true;
        }
        built = switch (audience) {
            case HAENDE -> tend();
            case EINZELN -> present().isEmpty() ? Bukkit.getCurrentTick() % SINGLE_EVERY == 0 && builder.single(share) : tend();
            case EILIG -> builder.hasten(share, BRISK);
            case STILL -> builder.rush(TICK_NANOS, share);
            case RUHE -> {
                builder.recall();
                yield false;
            }
        };
        return false;
    }

    /** Jeder Handgriff in einem eigenen Tick. */
    private void prepare() {
        switch (prepared++) {
            case 0 -> forgetLogs(design.plan().removed().stream().map(Map.Entry::getKey).toList());
            case 1 -> rememberLogs(design.plan().target().blocks());
            default -> builder = new Builder(this, design.plan(), TICK_NANOS / 2);
        }
    }

    private boolean tend() {
        return builder.tend(present(), share, Pace.most(builder.whole()), footing);
    }

    /** Alles, was gerade fliegt, kommt zurück auf den Stapel. */
    void pause() {
        if (builder != null) {
            builder.recall();
        }
    }

    void close() {
        if (builder != null) {
            builder.recall();
            builder.release();
        }
        hands.clear();
    }

    /** So viel steht, 0 bis 1. */
    double built() {
        return builder == null ? 0 : builder.built();
    }

    /** Für heute getan. */
    boolean isWaiting() {
        return builder != null && builder.built() >= share;
    }

    // ------------------------------------------------------------------ Bewohner

    /** Meldet sich an oder zurück. In jedem Takt aufrufen. */
    void join(ResidentHand hand) {
        if (!hands.contains(hand)) {
            hands.add(hand);
        }
    }

    void leave(ResidentHand hand) {
        hands.remove(hand);
    }

    List<ResidentHand> present() {
        hands.removeIf(hand -> hand.isGone() || hand.isMissing(LOST_TICKS));
        return List.copyOf(hands);
    }

    /** Will der Ort genau hier etwas hinsetzen? */
    boolean plans(Block block) {
        return touched.contains(pos(block.getLocation()));
    }

    /** Hat jemand hier so viel gebaut, dass für den Ort kein Platz mehr ist? */
    boolean isOverrun() {
        kept.removeIf(pos -> !isForeign(pos, block(pos)));
        return kept.size() > MOST_KEPT;
    }

    /** Hierhin kommen sie zuerst: vor dem Bauplatz auf der Straße. */
    Location gate() {
        return at(tract.gateX(), 1, tract.gateZ(), 0);
    }

    // ------------------------------------------------------------------ Bauplatz

    @Override
    protected boolean isInTheWay(Entity entity) {
        Pos pos = pos(entity.getLocation());
        return touched.contains(pos) || touched.contains(new Pos(pos.x(), pos.y() + 1, pos.z()))
            || design.plan().usesColumn(pos.x(), pos.z()) && pos.y() > design.plan().level(pos.x(), pos.z());
    }

    /** Wer nicht im Weg ist, muss nicht hinaus. */
    @Override
    public boolean isAtHome(Entity entity) {
        return !isInTheWay(entity);
    }

    @Override
    public boolean isOccupied(Pos pos, BlockData next) {
        if (next.getMaterial().isAir()) {
            return false;
        }
        Block block = block(pos);
        return !world.getNearbyEntities(BoundingBox.of(block), entity -> entity instanceof LivingEntity && !entity.isInvulnerable()).isEmpty();
    }

    @Override
    public void replacing(Pos pos, Block block, BlockData next) {
        if (block.getType() != next.getMaterial()) {
            rescue(block, () -> stores(design.plan().target().blocks()));
        }
    }

    @Override
    public void placed(Pos pos, BlockData data) {
        super.placed(pos, data);
        if (data.getMaterial().isAir()) {
            dropSnow(pos);
        }
    }

    // --------------------------------------------------------------- Zurücknehmen

    private boolean restore() {
        Parcel parcel = tract.parcel();
        if (!emptied) {
            emptied = true;
            containers().forEach(this::empty);
            world.getPlayers().stream().filter(player -> parcel.owns(player.getLocation().getBlockX(), player.getLocation().getBlockZ()))
                .forEach(player -> player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, SOFT_LANDING, 0, true, false)));
            return false;
        }
        if (!design.before().restore(this, design.plan(), TICK_NANOS)) {
            return false;
        }
        logs.forget(rememberedLogs(logs, spot(), design.plan()).stream().filter(log -> !isForeign(pos(log.getLocation()), log)).toList());
        return true;
    }

    /** Was noch in den Behältern des Orts lag, liegt danach auf der Straße. Truhen von Spielern bleiben, wie sie sind. */
    private void empty(BlockInventoryHolder holder) {
        if (isForeign(pos(holder.getBlock().getLocation()), holder.getBlock())) {
            return;
        }
        List<ItemStack> items = items(holder.getInventory());
        holder.getInventory().clear();
        Location gate = gate();
        gate.setY(world.getHighestBlockYAt(gate, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1.2);
        items.forEach(item -> world.dropItem(gate, item));
    }

    @Override
    public boolean spares(Pos pos, BlockData next) {
        if (!deed().isLeaving()) {
            boolean spared = super.spares(pos, next);
            if (spared && touched.contains(pos)) {
                kept.add(pos);
            }
            return spared;
        }
        Parcel parcel = tract.parcel();
        if (marks.getOrDefault(Backup.chunkKey(parcel.x() + pos.x(), parcel.z() + pos.z()), 0) == Deed.GONE) {
            return true;
        }
        Block block = block(pos);
        // Die Aufschüttung unter dem Bau ist unsere
        return isForeign(pos, block) && !(block.getType() == Builder.FILLING && pos.y() < 1);
    }

    /**
     * Fehlende Teile, die einfach verschwunden sind, und wie viele jemand ersetzt hat.
     *
     * @param above Plätze, auf denen andere Bauten des Orts darüber stehen
     */
    Upkeep.Survey survey(List<Parcel> above) {
        Parcel parcel = deed().parcel();
        // Im Garten räumen die Bewohner um, dort fehlt nie etwas
        Set<Pos> garden = Set.copyOf(deed().states().getLast().garden());
        Map<Pos, String> house = new HashMap<>(design.plan().target().blocks());
        house.keySet().removeIf(pos -> HouseDraftsman.isGarden(garden, pos)
            || above.stream().anyMatch(other -> other.owns(parcel.x() + pos.x(), parcel.z() + pos.z())));
        return Upkeep.survey(house, design.materials(), design.old(), pos -> block(pos).getType());
    }
}
