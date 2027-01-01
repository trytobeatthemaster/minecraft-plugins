package io.github.trytobeatthemaster.serverplugin.roulette;

import io.github.trytobeatthemaster.serverplugin.Items;
import io.github.trytobeatthemaster.serverplugin.Menu;
import io.github.trytobeatthemaster.serverplugin.gebiet.RegionModule;
import io.github.trytobeatthemaster.serverplugin.geld.Purse;
import io.github.trytobeatthemaster.serverplugin.geld.Taler;
import io.github.trytobeatthemaster.serverplugin.roulette.Place.Cell;
import io.github.trytobeatthemaster.serverplugin.roulette.RouletteTable.Aim;
import io.github.trytobeatthemaster.serverplugin.roulette.TableStore.Saved;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Felt;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Ledger;
import io.github.trytobeatthemaster.serverplugin.welten.Mode;
import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;

/** Befehl /roulette: Tische, die man als Gegenstand aufstellt und an denen alle um Taler spielen. */
public final class RouletteModule implements TabExecutor, Listener {

    /** So viele Blöcke hoch muss es frei sein, die Platte mitgezählt. */
    static final int CLEARANCE = 3;
    private static final String ADMIN = "roulette.admin";
    private static final String SETUP = "roulette.aufstellen";
    private static final int PLACE_RANGE = 8;
    private static final int PREVIEW_TICKS = 5;
    private static final int SAVE_TICKS = 20;
    /** Gehaltene Maustaste soll nicht gleich alles setzen */
    private static final long CLICK_PAUSE = 180;
    private static final long BAR_MILLIS = 2_000;
    private static final Material[] CHIP_ICONS = {Material.IRON_NUGGET, Material.GOLD_NUGGET, Material.LAPIS_LAZULI, Material.EMERALD, Material.DIAMOND};

    /** Warum ein Tisch dort nicht steht, sonst null, und wo der Trupp neben ihm anfängt. */
    private record Check(Place place, String problem, Cell start) {
    }

    private final JavaPlugin plugin;
    private final Purse purse;
    private final RegionModule regions;
    private final Predicate<Player> busy;
    private final NamespacedKey itemKey;
    private final NamespacedKey marker;
    private final TableStore store;
    private final List<RouletteTable> tables = new ArrayList<>();
    /** Tische in Welten, die es gerade nicht gibt. */
    private final List<Saved> waiting = new ArrayList<>();
    private final Map<Block, RouletteTable> blocks = new HashMap<>();
    private final Map<UUID, Integer> chips = new HashMap<>();
    private final Map<UUID, Long> clicks = new HashMap<>();
    private final Map<UUID, Long> bars = new HashMap<>();
    private boolean changed;
    private boolean readable = true;

    /** busy: Wer gerade in einem Spiel ist, spielt nicht nebenbei Roulette. */
    public RouletteModule(JavaPlugin plugin, Purse purse, RegionModule regions, Predicate<Player> busy) {
        this.plugin = plugin;
        this.purse = purse;
        this.regions = regions;
        this.busy = busy;
        itemKey = new NamespacedKey(plugin, "roulette_tisch");
        marker = new NamespacedKey(plugin, "roulette_anzeige");
        store = new TableStore(plugin.getDataFolder().toPath().resolve("roulette.yml"));
        Bukkit.getWorlds().forEach(world -> Furniture.sweepUp(world, marker));
        try {
            waiting.addAll(store.load());
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Die Tische liegen in roulette.yml.kaputt, es geht ohne sie weiter", e);
            // Ließ sie sich nicht einmal weglegen, nie überschreiben
            readable = !Files.exists(plugin.getDataFolder().toPath().resolve("roulette.yml"));
        }
        Bukkit.getWorlds().forEach(this::open);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        var command = plugin.getCommand("roulette");
        command.setExecutor(this);
        command.setTabCompleter(this);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
        Bukkit.getScheduler().runTaskTimer(plugin, this::preview, PREVIEW_TICKS, PREVIEW_TICKS);
        Bukkit.getScheduler().runTaskTimer(plugin, this::save, SAVE_TICKS, SAVE_TICKS);
    }

    /** Vor dem Konto aufrufen: Offene Einsätze gehen zurück. */
    public void disable() {
        for (RouletteTable table : List.copyOf(tables)) {
            attempt(table, table::close);
        }
        tables.removeIf(RouletteTable::isGone);
        changed = true;
        save();
    }

    private void open(World world) {
        for (Saved saved : List.copyOf(waiting)) {
            if (saved.world().equals(world.getUID())) {
                waiting.remove(saved);
                RouletteTable table = new RouletteTable(this, world, saved);
                add(table);
                table.refundLeftover();
            }
        }
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        open(event.getWorld());
    }

    private void add(RouletteTable table) {
        tables.add(table);
        table.blocks().forEach(block -> blocks.put(block, table));
    }

    private void tick() {
        for (RouletteTable table : List.copyOf(tables)) {
            attempt(table, table::tick);
            if (table.isGone()) {
                remove(table);
            }
        }
    }

    private void remove(RouletteTable table) {
        tables.remove(table);
        table.blocks().forEach(blocks::remove);
        changed = true;
    }

    private void attempt(RouletteTable table, Runnable step) {
        try {
            step.run();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Roulette-Tisch bei " + table.middle() + " hakt", e);
        }
    }

    private void save() {
        if (!changed || !readable) {
            return;
        }
        changed = false;
        try {
            store.save(Stream.concat(waiting.stream(), tables.stream().map(RouletteTable::saved)).toList());
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Roulette-Tische nicht gespeichert", e);
        }
    }

    // -------------------------------------------------------------- Für die Tische

    JavaPlugin plugin() {
        return plugin;
    }

    NamespacedKey marker() {
        return marker;
    }

    Purse purse() {
        return purse;
    }

    /** Muss bald auf die Platte. */
    void changed() {
        changed = true;
    }

    boolean isBusy(Player player) {
        return busy.test(player);
    }

    /** Sonst geht es um Spielgeld, etwa in der Kreativwelt. */
    boolean playsForReal(Player player) {
        return !Purse.isResting(player) && !purse.isClosed();
    }

    long chip(Player player) {
        return RouletteTable.CHIPS[chips.getOrDefault(player.getUniqueId(), 1)];
    }

    boolean mayShowBar(Player player) {
        return !purse.isShowing(player) && System.currentTimeMillis() > bars.getOrDefault(player.getUniqueId(), 0L);
    }

    /** Was gerade in der Aktionsleiste steht, bleibt kurz stehen. */
    void holdBar(Player player) {
        bars.put(player.getUniqueId(), System.currentTimeMillis() + BAR_MILLIS);
    }

    // ------------------------------------------------------------------ Aufstellen

    ItemStack item() {
        // Gekauft heißt hier nur: lässt sich nicht zu Talern machen
        ItemStack item = Items.bought(Items.named(new ItemStack(Material.CLOCK), "Roulette-Tisch",
            "Braucht " + Felt.LENGTH + " x " + Felt.WIDTH + " Blöcke ebenen Boden", "Rechtsklick: aufstellen",
            "Abbauen: am Tisch Schleichen + Rechtsklick"));
        item.editMeta(meta -> {
            meta.setEnchantmentGlintOverride(true);
            meta.setMaxStackSize(1);
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.BOOLEAN, true);
        });
        return item;
    }

    private boolean isItem(ItemStack item) {
        return item != null && item.getPersistentDataContainer().has(itemKey);
    }

    private Check check(Player player) {
        RayTraceResult hit = player.rayTraceBlocks(PLACE_RANGE);
        if (hit == null || hit.getHitBlock() == null) {
            return null;
        }
        Block block = hit.getHitBlock();
        if (!block.isReplaceable() && hit.getHitBlockFace() != null) {
            block = block.getRelative(hit.getHitBlockFace());
        }
        return check(player, Place.before(block.getX(), block.getY(), block.getZ(), player.getYaw()));
    }

    private Check check(Player player, Place place) {
        World world = player.getWorld();
        Cell start = null;
        for (int along = -1; along <= Felt.LENGTH && start == null; along++) {
            for (int across : new int[] {-1, Felt.WIDTH}) {
                Cell cell = place.cell(along, across);
                if (start == null && Assembly.isWalkable(world, place, cell.x(), cell.z())) {
                    start = cell;
                }
            }
        }
        return new Check(place, problem(player, world, place, start), start);
    }

    private String problem(Player player, World world, Place place, Cell start) {
        if (busy.test(player)) {
            return "Das geht erst nach dem Spiel";
        }
        if (Mode.of(world) == null) {
            return "Hier kannst du keinen Tisch aufstellen";
        }
        if (!player.hasPermission(ADMIN) && tables.stream().anyMatch(table -> table.owner().equals(player.getUniqueId()) && table.world().equals(world))) {
            return "Du hast in dieser Welt schon einen Tisch. /roulette wo zeigt ihn dir";
        }
        if (place.y() <= world.getMinHeight() || place.y() + CLEARANCE > world.getMaxHeight()) {
            return "Hier ist die Welt zu Ende";
        }
        Cell one = place.cell(0, 0);
        Cell other = place.cell(Felt.LENGTH - 1, Felt.WIDTH - 1);
        String objection = regions.objection(player, world, Math.min(one.x(), other.x()), Math.min(one.z(), other.z()),
            Math.max(one.x(), other.x()), Math.max(one.z(), other.z()));
        if (objection != null) {
            return objection;
        }
        for (Cell cell : place.cells()) {
            Block block = world.getBlockAt(cell.x(), cell.y(), cell.z());
            if (!block.getRelative(BlockFace.DOWN).isSolid()) {
                return "Der Boden muss auf " + Felt.LENGTH + " x " + Felt.WIDTH + " Blöcken eben und fest sein";
            }
            for (int up = 0; up < CLEARANCE; up++) {
                if (!isFree(block.getRelative(0, up, 0))) {
                    return "Hier ist etwas im Weg, der Tisch braucht " + Felt.LENGTH + " x " + Felt.WIDTH + " Blöcke";
                }
            }
        }
        return start == null ? "Neben dem Tisch muss man auch stehen können" : null;
    }

    private static boolean isFree(Block block) {
        return block.isEmpty() || block.isReplaceable() && !block.isLiquid() && block.getType() != Material.SEAGRASS
            && block.getType() != Material.TALL_SEAGRASS && block.getType() != Material.FIRE && block.getType() != Material.SOUL_FIRE;
    }

    /** Umriss für alle, die einen Tisch in der Hand haben. */
    private void preview() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!isItem(player.getInventory().getItemInMainHand()) || blocks.containsKey(player.getTargetBlockExact(PLACE_RANGE))) {
                continue;
            }
            Check check = check(player);
            if (check == null) {
                continue;
            }
            var dust = new Particle.DustOptions(check.problem == null ? Color.fromRGB(0x3CE06A) : Color.fromRGB(0xE03C3C), 1);
            for (double u = 0; u <= Felt.LENGTH; u += 0.5) {
                for (double v = 0; v <= Felt.WIDTH; v += 0.5) {
                    boolean edge = u == 0 || u == Felt.LENGTH || v == 0 || v == Felt.WIDTH;
                    double toRim = Math.abs(Math.hypot(u - Felt.HUB_U, v - Felt.HUB_V) - Felt.HUB_RADIUS);
                    if (edge || toRim < 0.2) {
                        var point = check.place.point(u, v, edge ? -0.9 : 0);
                        player.spawnParticle(Particle.DUST, point.x, point.y, point.z, 1, 0, 0, 0, 0, dust);
                    }
                }
            }
            player.sendActionBar(check.problem == null ? Component.text("Rechtsklick: Tisch hier aufstellen", NamedTextColor.GREEN)
                : Component.text(check.problem + ".", NamedTextColor.RED));
        }
    }

    private void set(Player player) {
        Check check = check(player);
        if (check == null) {
            player.sendActionBar(Component.text("Ziel auf den Boden, wo der Tisch stehen soll.", NamedTextColor.YELLOW));
            return;
        }
        if (!player.hasPermission(SETUP)) {
            player.sendActionBar(Component.text("Du darfst keine Tische aufstellen.", NamedTextColor.RED));
            return;
        }
        if (check.problem != null) {
            player.sendActionBar(Component.text(check.problem + ".", NamedTextColor.RED));
            return;
        }
        RouletteTable table = RouletteTable.build(this, player.getWorld(), check.place, player.getUniqueId(), check.start);
        add(table);
        player.getInventory().setItemInMainHand(null);
        // Der Tisch soll nach einem Absturz nicht zugleich in der Tasche und in der Welt sein
        player.saveData();
        changed = true;
        save();
        tell(player, "Der Bautrupp stellt deinen Tisch auf.");
    }

    // ------------------------------------------------------------------- Bedienen

    /** Vor dem Gebietsschutz, damit man auch dort spielen kann, wo man nicht bauen darf. */
    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL) {
            return;
        }
        boolean right = event.getAction().isRightClick();
        RouletteTable table = event.getClickedBlock() == null ? null : blocks.get(event.getClickedBlock());
        Player player = event.getPlayer();
        if (table == null) {
            if (right && isItem(event.getItem())) {
                event.setCancelled(true);
                if (event.getHand() == EquipmentSlot.HAND && isNewClick(player)) {
                    set(player);
                }
            }
            return;
        }
        event.setCancelled(true);
        if (right && event.getHand() != EquipmentSlot.HAND || player.getGameMode() == GameMode.SPECTATOR || !isNewClick(player)) {
            return;
        }
        if (busy.test(player)) {
            player.sendActionBar(Component.text("Das geht erst nach dem Spiel.", NamedTextColor.YELLOW));
            return;
        }
        Aim aim = table.aim(player).orElse(null);
        if (right && player.isSneaking()) {
            openMenu(player, table);
        } else if (aim == null) {
            return;
        } else if (!right) {
            if (!aim.isWheel()) {
                table.takeBack(player, aim.spot());
            }
        } else if (!aim.isWheel()) {
            table.bet(player, aim.spot());
        } else if (table.hasBets(player)) {
            table.ready(player);
        } else {
            openMenu(player, table);
        }
    }

    private boolean isNewClick(Player player) {
        long now = System.currentTimeMillis();
        Long last = clicks.put(player.getUniqueId(), now);
        if (last != null && now - last < CLICK_PAUSE) {
            clicks.put(player.getUniqueId(), last);
            return false;
        }
        return true;
    }

    /** F am Tisch wechselt den Chip statt die Hand. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (busy.test(player) || tables.stream().noneMatch(table -> table.isOpen() && table.aim(player).isPresent())) {
            return;
        }
        event.setCancelled(true);
        int count = RouletteTable.CHIPS.length;
        chips.merge(player.getUniqueId(), Math.floorMod(1 + (player.isSneaking() ? -1 : 1), count),
            (old, first) -> Math.floorMod(old + (player.isSneaking() ? -1 : 1), count));
        player.playSound(player, Sound.BLOCK_CHAIN_HIT, SoundCategory.PLAYERS, 0.6f, 1.2f + 0.15f * chips.get(player.getUniqueId()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        chips.remove(id);
        clicks.remove(id);
        bars.remove(id);
    }

    private void openMenu(Player player, RouletteTable table) {
        Menu menu = new Menu(Component.text("Roulette", NamedTextColor.DARK_GREEN), 4);
        boolean real = playsForReal(player);
        menu.button(4, new ItemStack(Material.SUNFLOWER), Component.text(real ? Taler.format(purse.balance(player)) : "Spielgeld", NamedTextColor.GOLD),
            List.of(gray(real ? "So viel hast du" : "Hier ruht dein Konto, du spielst nur zum Spaß"),
                gray("Gesetzt: " + table.staked(player) + " von höchstens " + Ledger.MOST_PER_PLAYER)), false, clicker -> { });
        for (int i = 0; i < RouletteTable.CHIPS.length; i++) {
            int choice = i;
            menu.button(11 + i, new ItemStack(CHIP_ICONS[i]), Component.text("Chip " + RouletteTable.CHIPS[i], NamedTextColor.YELLOW),
                List.of(gray("So viel setzt ein Klick"), gray("Geht auch mit [F] am Tisch")), chip(player) == RouletteTable.CHIPS[i], clicker -> {
                    chips.put(clicker.getUniqueId(), choice);
                    openMenu(clicker, table);
                });
        }
        Component history = table.numbers().isEmpty() ? gray("Noch keine") : table.history(10);
        menu.button(20, new ItemStack(Material.PAPER), Component.text("Letzte Zahlen", NamedTextColor.GOLD), List.of(history), false, clicker -> { });
        menu.button(21, new ItemStack(Material.REPEATER), Component.text("Noch einmal dasselbe", NamedTextColor.AQUA),
            List.of(gray("Setzt wie in deiner letzten Runde")), false, clicker -> act(clicker, table, () -> table.repeat(clicker)));
        menu.button(22, new ItemStack(Material.SNOWBALL), Component.text("Fertig, Kugel los", NamedTextColor.GREEN),
            List.of(gray("Sind alle fertig, rollt sie sofort")), false, clicker -> act(clicker, table, () -> table.ready(clicker)));
        menu.button(23, new ItemStack(Material.BUCKET), Component.text("Alles zurücknehmen", NamedTextColor.RED),
            List.of(gray("Solange die Kugel noch nicht rollt")), false, clicker -> act(clicker, table, () -> table.takeBack(clicker, null)));
        menu.button(24, new ItemStack(Material.BOOK), Component.text("Regeln", NamedTextColor.GOLD), List.of(gray("Im Chat lesen")), false, clicker -> {
            clicker.closeInventory();
            rules(clicker);
        });
        if (mayDismantle(player, table)) {
            menu.button(31, new ItemStack(Material.TNT), Component.text("Tisch abbauen", NamedTextColor.RED),
                List.of(gray("Offene Einsätze gehen zurück"), gray("Der Boden sieht danach aus wie vorher")), false, clicker -> confirm(clicker, table));
        }
        menu.open(player);
    }

    /** Der Tisch kann weg sein oder der Spieler in einem Spiel, seit er das Menü geöffnet hat. */
    private void act(Player player, RouletteTable table, Runnable action) {
        player.closeInventory();
        if (tables.contains(table) && !busy.test(player) && player.getWorld().equals(table.world())) {
            action.run();
        }
    }

    private void confirm(Player player, RouletteTable table) {
        Menu menu = new Menu(Component.text("Wirklich abbauen?", NamedTextColor.DARK_RED), 3);
        menu.button(12, new ItemStack(Material.LIME_CONCRETE), Component.text("Ja, abbauen", NamedTextColor.GREEN), List.of(), false,
            clicker -> act(clicker, table, () -> dismantle(clicker, table)));
        menu.button(14, new ItemStack(Material.RED_CONCRETE), Component.text("Lieber nicht", NamedTextColor.RED), List.of(), false,
            clicker -> openMenu(clicker, table));
        menu.open(player);
    }

    private static boolean mayDismantle(Player player, RouletteTable table) {
        return table.owner().equals(player.getUniqueId()) || player.hasPermission(ADMIN);
    }

    private void dismantle(Player player, RouletteTable table) {
        String reason = mayDismantle(player, table) ? table.keepReason() : "Dieser Tisch gehört jemand anderem";
        if (reason != null) {
            tell(player, reason + ".");
            return;
        }
        table.startDismantling(table.owner());
        save();
    }

    private static void rules(Player player) {
        for (String line : List.of("Ziel auf ein Feld und setz mit Rechtsklick. Auf einer Linie setzt du auf alle Zahlen, die sie berührt.",
            "Eine Zahl zahlt 35:1, zwei 17:1, eine Reihe 11:1, eine Ecke 8:1, zwei Reihen 5:1. Dutzend und Kolonne zahlen 2:1, Rot, Gerade und 1–18 zahlen 1:1.",
            "Der Einsatz kommt beim Gewinn dazu. Bei der Null verliert alles, was nicht auf ihr liegt.",
            "Nach dem ersten Einsatz bleiben 25 Sekunden. Rechtsklick auf den Kessel heißt: fertig.",
            "Höchstens " + Ledger.MOST_PER_PLAYER + " je Runde, auf einer einzelnen Zahl höchstens 50.")) {
            tell(player, line);
        }
    }

    // --------------------------------------------------------------------- Schutz

    private boolean isTable(Block block) {
        return blocks.containsKey(block);
    }

    private void protect(Block block, Cancellable event) {
        if (isTable(block)) {
            event.setCancelled(true);
        }
    }

    private void protect(Collection<Block> moved, Cancellable event) {
        if (moved.stream().anyMatch(this::isTable)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (isTable(event.getBlock())) {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(Component.text("Abbauen geht im Menü: Schleichen + Rechtsklick.", NamedTextColor.YELLOW));
            holdBar(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        // Auch nicht auf den Tisch, dort stehen Kessel und Chips, und nicht dorthin, wo gerade einer aufgebaut wird
        Block block = event.getBlock();
        if (isTable(block) || isTable(block.getRelative(BlockFace.DOWN)) || isItem(event.getItemInHand())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent event) {
        protect(event.getBlock(), event);
        protect(event.getBlock().getRelative(BlockFace.DOWN), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDestroy(BlockDestroyEvent event) {
        protect(event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        protect(event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent event) {
        protect(event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPush(BlockPistonExtendEvent event) {
        protect(event.getBlocks(), event);
        protect(event.getBlocks().stream().map(block -> block.getRelative(event.getDirection())).toList(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPull(BlockPistonRetractEvent event) {
        protect(event.getBlocks(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isTable);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isTable);
    }

    private boolean isWorker(Entity entity) {
        return entity != null && tables.stream().anyMatch(table -> table.employs(entity));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTouchWorker(PlayerInteractEntityEvent event) {
        if (isWorker(event.getRightClicked())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHurtWorker(EntityDamageEvent event) {
        if (isWorker(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTargetWorker(EntityTargetEvent event) {
        if (isWorker(event.getTarget())) {
            event.setCancelled(true);
        }
    }

    // --------------------------------------------------------------------- Befehl

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Das geht nur im Spiel."));
            return true;
        }
        switch (args.length == 0 ? "tisch" : args[0].toLowerCase(Locale.ROOT)) {
            case "tisch" -> give(player);
            case "regeln" -> rules(player);
            case "wo" -> tell(player, nearest(player, table -> true).map(table -> {
                Location middle = table.middle();
                return "Der nächste Tisch steht bei " + middle.getBlockX() + ", " + middle.getBlockY() + ", " + middle.getBlockZ() + ", "
                    + Math.round(middle.distance(player.getLocation())) + " Blöcke entfernt.";
            }).orElse("In dieser Welt steht kein Tisch."));
            case "abbauen" -> nearest(player, table -> mayDismantle(player, table))
                .filter(table -> table.middle().distance(player.getLocation()) < 24)
                .ifPresentOrElse(table -> confirm(player, table), () -> tell(player, "In deiner Nähe steht kein Tisch von dir."));
            default -> {
                return false;
            }
        }
        return true;
    }

    private Optional<RouletteTable> nearest(Player player, Predicate<RouletteTable> wanted) {
        return tables.stream().filter(table -> table.world().equals(player.getWorld())).filter(wanted)
            .min(Comparator.comparingDouble(table -> table.middle().distanceSquared(player.getLocation())));
    }

    private void give(Player player) {
        if (busy.test(player)) {
            tell(player, "Das geht erst nach dem Spiel.");
        } else if (Arrays.stream(player.getInventory().getContents()).anyMatch(this::isItem)) {
            tell(player, "Den Tisch hast du schon im Inventar. Nimm ihn in die Hand und ziel auf den Boden.");
        } else if (!player.getInventory().addItem(item()).isEmpty()) {
            tell(player, "Dein Inventar ist voll.");
        } else {
            tell(player, "Nimm den Tisch in die Hand und ziel auf den Boden: Der Umriss zeigt den Platz. Rechtsklick stellt ihn auf.");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length != 1 ? List.of()
            : Stream.of("tisch", "wo", "abbauen", "regeln").filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
    }

    static Component sign() {
        return Component.text("◎ ", NamedTextColor.GOLD);
    }

    static void tell(Player player, String text) {
        player.sendMessage(sign().append(Component.text(text, NamedTextColor.WHITE)));
    }

    static Component gray(String text) {
        return Component.text(text, NamedTextColor.GRAY);
    }
}
