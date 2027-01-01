package io.github.trytobeatthemaster.serverplugin.effekte;

import io.github.trytobeatthemaster.serverplugin.Items;
import io.github.trytobeatthemaster.serverplugin.gebiet.RegionModule;
import io.github.trytobeatthemaster.serverplugin.welten.Mode;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Snow;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Befehl /schneekanone: Kanonen zum Aufstellen, die echten Schnee machen. Sie stehen in der Welt und bleiben nach Neustarts. */
public final class CannonModule implements TabExecutor, Listener {

    /** So viele Schichten legen alle Kanonen zusammen höchstens je Tick, damit der Server nicht ruckelt. */
    private static final int LAYERS_PER_TICK = 80;
    private static final float WIDTH = 1.7f;
    private static final float HEIGHT = 2.9f;
    private static final double MIN_GAP = 2;

    private final JavaPlugin plugin;
    private final Predicate<Player> busy;
    private final RegionModule regions;
    private final NamespacedKey itemKey;
    private final NamespacedKey ownerKey;
    private final NamespacedKey yawKey;
    private final NamespacedKey onKey;
    /** Nach Entity, nicht nach UUID: Die Kopie in der Kreativwelt hat dieselbe. */
    private final Map<Entity, PlacedCannon> cannons = new HashMap<>();
    private int turn;

    public CannonModule(JavaPlugin plugin, Predicate<Player> busy, RegionModule regions) {
        this.plugin = plugin;
        this.busy = busy;
        this.regions = regions;
        itemKey = new NamespacedKey(plugin, "schneekanone");
        ownerKey = new NamespacedKey(plugin, "schneekanone_besitzer");
        yawKey = new NamespacedKey(plugin, "schneekanone_richtung");
        onKey = new NamespacedKey(plugin, "schneekanone_an");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        var command = plugin.getCommand("schneekanone");
        command.setExecutor(this);
        command.setTabCompleter(this);
        plugin.getServer().getWorlds().forEach(world -> world.getEntitiesByClass(Interaction.class).forEach(this::wake));
        plugin.getServer().getScheduler().runTaskTimer(plugin, () -> tick(), 1, 1);
    }

    public void disable() {
        cannons.values().forEach(PlacedCannon::end);
        cannons.clear();
    }

    private void tick() {
        List<PlacedCannon> all = new ArrayList<>(cannons.values());
        if (all.isEmpty()) {
            return;
        }
        // Jeden Tick fängt eine andere an, damit bei sehr vielen alle drankommen
        Collections.rotate(all, turn++ % all.size());
        int left = LAYERS_PER_TICK;
        for (PlacedCannon cannon : all) {
            try {
                if (cannon.body.isValid()) {
                    left -= cannon.advance(left);
                    continue;
                }
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Schneekanone bei " + cannon.body.getLocation() + " steht still", e);
            }
            sleep(cannon.body);
        }
    }

    // ------------------------------------------------------------- Laden

    private void wake(Entity entity) {
        PersistentDataContainer data = entity.getPersistentDataContainer();
        Float yaw = data.get(yawKey, PersistentDataType.FLOAT);
        if (yaw == null || !(entity instanceof Interaction body) || cannons.containsKey(body)) {
            return;
        }
        World world = body.getWorld();
        int x = body.getLocation().getBlockX();
        int z = body.getLocation().getBlockZ();
        cannons.put(body, new PlacedCannon(body, yaw, data.getOrDefault(onKey, PersistentDataType.BOOLEAN, false),
            (toX, toZ) -> regions.crosses(world, x, z, toX, toZ)));
    }

    private void sleep(Entity entity) {
        PlacedCannon cannon = cannons.remove(entity);
        if (cannon != null) {
            cannon.end();
        }
    }

    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        event.getEntities().forEach(this::wake);
    }

    @EventHandler
    public void onUnload(EntitiesUnloadEvent event) {
        event.getEntities().forEach(this::sleep);
    }

    // --------------------------------------------------------- Aufstellen

    /** Legt dem Spieler das Werkzeug ins Inventar. Es verbraucht sich nicht. */
    void give(Player player) {
        if (busy.test(player)) {
            tell(player, "Das geht erst nach dem Spiel.");
        } else if (Arrays.stream(player.getInventory().getContents()).anyMatch(this::isCannon)) {
            tell(player, "Die Schneekanone hast du schon im Inventar. Du kannst damit beliebig viele aufstellen.");
        } else if (!player.getInventory().addItem(item()).isEmpty()) {
            tell(player, "Dein Inventar ist voll.");
        } else {
            tell(player, "Rechtsklick auf den Boden stellt eine Schneekanone auf, so oft du willst.");
        }
    }

    private ItemStack item() {
        ItemStack item = Items.named(new ItemStack(Material.DISPENSER), "Schneekanone",
            "Rechtsklick auf den Boden: aufstellen, beliebig oft", "An der Kanone:", "Rechtsklick: an und aus",
            "Schleichen + Rechtsklick: zu dir drehen", "Schleichen + Linksklick: abbauen");
        item.editMeta(meta -> {
            meta.setEnchantmentGlintOverride(true);
            meta.setMaxStackSize(1);
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.BOOLEAN, true);
        });
        return item;
    }

    private boolean isCannon(ItemStack item) {
        return item != null && item.getPersistentDataContainer().has(itemKey);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(PlayerInteractEvent event) {
        if (!isCannon(event.getItem()) || event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block clicked = event.getClickedBlock();
        Player player = event.getPlayer();
        if (clicked.getType().isInteractable() && !player.isSneaking() && event.useInteractedBlock() != Event.Result.DENY) {
            event.setUseItemInHand(Event.Result.DENY); // Türen und Kisten gehen weiter auf
            return;
        }
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND && player.hasPermission("effekte.nutzen")) {
            place(player, clicked, event.getBlockFace());
        }
    }

    /** Falls der Spender doch als Block gesetzt würde. */
    @EventHandler(ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (isCannon(event.getItemInHand())) {
            event.setCancelled(true);
        }
    }

    private void place(Player player, Block clicked, BlockFace face) {
        Block spot = clicked.getType() == Material.SNOW || clicked.isReplaceable() && !clicked.isLiquid() ? clicked : clicked.getRelative(face);
        // Auf Schnee oben drauf
        while (spot.getBlockData() instanceof Snow && spot.getRelative(BlockFace.UP).getBlockData() instanceof Snow) {
            spot = spot.getRelative(BlockFace.UP);
        }
        Location location = spot.getLocation().add(0.5, spot.getBlockData() instanceof Snow snow ? snow.getLayers() / 8.0 : 0, 0.5);
        String problem = problem(player, spot, location);
        if (problem != null) {
            player.sendActionBar(info(problem));
            return;
        }
        float yaw = player.getYaw();
        wake(spot.getWorld().spawn(location, Interaction.class, body -> {
            body.setInteractionWidth(WIDTH);
            body.setInteractionHeight(HEIGHT);
            body.setResponsive(true);
            PersistentDataContainer data = body.getPersistentDataContainer();
            data.set(ownerKey, PersistentDataType.STRING, player.getUniqueId().toString());
            data.set(yawKey, PersistentDataType.FLOAT, yaw);
            data.set(onKey, PersistentDataType.BOOLEAN, true);
        }));
        player.sendActionBar(info("Schneekanone läuft. Rechtsklick auf sie: an und aus"));
    }

    private String problem(Player player, Block spot, Location location) {
        if (busy.test(player)) {
            return "Das geht erst nach dem Spiel.";
        }
        if (Mode.of(spot.getWorld()) == null) {
            return "Hier kannst du keine Kanone aufstellen.";
        }
        String objection = regions.objection(player, spot.getWorld(), spot.getX(), spot.getZ(), spot.getX(), spot.getZ());
        if (objection != null) {
            return objection + ".";
        }
        Block below = spot.getRelative(BlockFace.DOWN);
        if (!below.isSolid() && !(below.getBlockData() instanceof Snow) || spot.isLiquid()) {
            return "Die Kanone braucht festen Boden.";
        }
        boolean free = spot.isPassable() || spot.getBlockData() instanceof Snow;
        if (!free || !spot.getRelative(0, 1, 0).isPassable() || !spot.getRelative(0, 2, 0).isPassable()) {
            return "Hier ist zu wenig Platz.";
        }
        return cannons.keySet().stream().anyMatch(other -> other.getWorld().equals(spot.getWorld())
            && other.getLocation().distance(location) < MIN_GAP) ? "Hier steht schon eine Kanone." : null;
    }

    // ----------------------------------------------------------- Bedienen

    @EventHandler(ignoreCancelled = true)
    public void onClick(PlayerInteractEntityEvent event) {
        PlacedCannon cannon = cannons.get(event.getRightClicked());
        if (cannon == null) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || !mayUse(player)) {
            return;
        }
        if (player.isSneaking()) {
            // Die Mündung zeigt danach zum Spieler
            Location toPlayer = cannon.body.getLocation().setDirection(player.getLocation().subtract(cannon.body.getLocation()).toVector());
            cannon.body.getPersistentDataContainer().set(yawKey, PersistentDataType.FLOAT, toPlayer.getYaw());
            sleep(cannon.body);
            wake(cannon.body);
            player.sendActionBar(info("Schneekanone gedreht"));
        } else {
            turn(cannon, !cannon.isOn());
            player.sendActionBar(info(cannon.isOn() ? "Schneekanone an" : "Schneekanone aus"));
        }
    }

    /** Kommt bei einer Interaction schon abgebrochen an, weil man sie nicht verletzen kann. */
    @EventHandler
    public void onPunch(PrePlayerAttackEntityEvent event) {
        PlacedCannon cannon = cannons.get(event.getAttacked());
        if (cannon == null) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!mayUse(player)) {
            return;
        }
        if (!owns(player, cannon)) {
            player.sendActionBar(info("Diese Schneekanone gehört jemand anderem."));
        } else if (!player.isSneaking()) {
            player.sendActionBar(info("Schleichen + Linksklick baut die Schneekanone ab"));
        } else {
            sleep(cannon.body);
            cannon.body.remove();
            player.sendActionBar(info("Schneekanone abgebaut"));
        }
    }

    private boolean mayUse(Player player) {
        return player.getGameMode() != GameMode.SPECTATOR && player.hasPermission("effekte.nutzen") && !busy.test(player);
    }

    private boolean owns(Player player, PlacedCannon cannon) {
        return player.hasPermission("effekte.stop") || player.getUniqueId().toString()
            .equals(cannon.body.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING));
    }

    private void turn(PlacedCannon cannon, boolean on) {
        cannon.body.getPersistentDataContainer().set(onKey, PersistentDataType.BOOLEAN, on);
        cannon.turn(on);
    }

    // ------------------------------------------------------------- Befehl

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Das geht nur im Spiel."));
            return true;
        }
        String choice = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (choice) {
            case "" -> give(player);
            case "an", "aus" -> turnAll(player, choice.equals("an"));
            default -> {
                return false;
            }
        }
        return true;
    }

    private void turnAll(Player player, boolean on) {
        List<PlacedCannon> mine = cannons.values().stream()
            .filter(cannon -> cannon.body.getWorld().equals(player.getWorld()) && owns(player, cannon)).toList();
        mine.forEach(cannon -> turn(cannon, on));
        tell(player, mine.isEmpty() ? "In der Nähe steht keine Schneekanone von dir."
            : (mine.size() == 1 ? "Eine Schneekanone ist" : mine.size() + " Schneekanonen sind") + " jetzt " + (on ? "an." : "aus."));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length != 1 ? List.of()
            : Stream.of("an", "aus").filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
    }

    private static void tell(Player player, String text) {
        player.sendMessage(info(text));
    }

    private static Component info(String text) {
        return Component.text("❄ ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE));
    }
}
