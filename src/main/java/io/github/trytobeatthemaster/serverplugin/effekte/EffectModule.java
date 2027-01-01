package io.github.trytobeatthemaster.serverplugin.effekte;

import io.github.trytobeatthemaster.serverplugin.Menu;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.data.Directional;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkEffectMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Befehl /effekt mit Menü, dazu Schneebazooka, Kugelbombe und Zünder für die Hand. */
public final class EffectModule implements TabExecutor, Listener {

    private static final String BAZOOKA = "bazooka";
    private static final String IGNITER = "zuender";
    private static final String BOMB = "kugelbombe";
    private static final String WINGS = "fluegel";
    private static final String STOP = "stop";
    private static final int SHOT_COOLDOWN = 8;
    private static final int IGNITE_COOLDOWN = 20;
    private static final int[] SHOW_SLOTS = {10, 11, 12, 13, 14, 15, 16, 22};
    /** Shows aus Befehlsblöcken gehören niemandem, teilen sich aber eine Obergrenze. */
    private static final UUID NOBODY = new UUID(0, 0);

    private final EffectRunner runner;
    private final SnowWings wings;
    private final Predicate<Player> busy;
    private final CannonModule cannons;
    private final NamespacedKey toolKey;
    private final NamespacedKey showKey;

    public EffectModule(JavaPlugin plugin, Predicate<Player> busy, CannonModule cannons) {
        this.busy = busy;
        this.cannons = cannons;
        runner = new EffectRunner(plugin);
        wings = new SnowWings(plugin, busy);
        toolKey = new NamespacedKey(plugin, "effekt_werkzeug");
        showKey = new NamespacedKey(plugin, "effekt_show");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        var command = plugin.getCommand("effekt");
        command.setExecutor(this);
        command.setTabCompleter(this);
    }

    public void disable() {
        runner.stop(null);
    }

    // ------------------------------------------------------------------ Menü

    private void openMenu(Player player) {
        Menu menu = new Menu(Component.text("❄ Effekte und Shows", NamedTextColor.DARK_AQUA), 5);
        for (Show show : Show.values()) {
            menu.button(SHOW_SLOTS[show.ordinal()], new ItemStack(show.icon), Component.text(show.title, NamedTextColor.GOLD),
                List.of(gray(show.description), Component.text("Klicken: startet vor dir", NamedTextColor.YELLOW)), false,
                clicker -> {
                    clicker.closeInventory();
                    start(clicker, show, "");
                });
        }
        menu.button(29, new ItemStack(Material.BREEZE_ROD), Component.text("Schneebazooka", NamedTextColor.AQUA),
            List.of(gray("Verschießt Riesenschneebälle"), Component.text("Klicken: ins Inventar", NamedTextColor.YELLOW)),
            false, clicker -> give(clicker, bazooka()));
        menu.button(30, new ItemStack(Material.FIREWORK_STAR), Component.text("Zünder", NamedTextColor.AQUA),
            List.of(gray("Startet jede Show per Rechtsklick"), Component.text("Klicken: ins Inventar", NamedTextColor.YELLOW)),
            false, clicker -> give(clicker, igniter(Show.FEUERWERK)));
        menu.button(31, bomb(), Component.text("Kugelbombe", NamedTextColor.AQUA),
            List.of(gray("Zählt von 10 herunter, dann knallt es riesig"), gray("Macht nichts kaputt"),
                Component.text("Klicken: ins Inventar", NamedTextColor.YELLOW)),
            false, clicker -> give(clicker, bomb()));
        boolean wearing = wings.isWearing(player);
        menu.button(32, new ItemStack(Material.FEATHER), Component.text("Schneeflügel", NamedTextColor.AQUA),
            List.of(gray(wearing ? "Klicken zum Ablegen" : "Klicken zum Anlegen")), wearing, clicker -> {
                toggleWings(clicker);
                openMenu(clicker);
            });
        menu.button(33, new ItemStack(Material.DISPENSER), Component.text("Schneekanone zum Aufstellen", NamedTextColor.AQUA),
            List.of(gray("Macht echten Schnee, beliebig viele"), Component.text("Klicken: ins Inventar", NamedTextColor.YELLOW)),
            false, clicker -> cannons.give(clicker));
        menu.button(40, new ItemStack(Material.BARRIER), Component.text("Meine Shows beenden", NamedTextColor.RED),
            List.of(), false, clicker -> {
                clicker.closeInventory();
                stop(clicker);
            });
        menu.open(player);
    }

    // --------------------------------------------------------------- Aktionen

    private void start(Player player, Show show, String text) {
        if (isBusy(player)) {
            return;
        }
        String refusal = runner.refusal(player.getUniqueId());
        if (refusal != null) {
            player.sendMessage(info(refusal));
            return;
        }
        runner.show(show.create(Stage.of(player.getLocation()), text), player.getUniqueId());
        player.sendActionBar(info(show.title + " startet"));
    }

    private void placeBomb(Player player, Location spot) {
        String refusal = runner.refusal(player.getUniqueId());
        if (refusal != null) {
            player.sendMessage(info(refusal));
            return;
        }
        runner.show(new BallBomb(Stage.of(BallBomb.floorBelow(spot))), player.getUniqueId());
        player.sendActionBar(info("Die Lunte brennt!"));
    }

    private void stop(CommandSender sender) {
        boolean all = !(sender instanceof Player) || sender.hasPermission("effekte.stop");
        int count = runner.stop(all ? null : ((Player) sender).getUniqueId());
        sender.sendMessage(info(count == 0 ? "Gerade läuft keine Show." : count == 1 ? "Show beendet." : count + " Shows beendet."));
    }

    private void toggleWings(Player player) {
        player.sendActionBar(info(wings.toggle(player) ? "Schneeflügel an" : "Schneeflügel aus"));
    }

    private void give(Player player, ItemStack item) {
        if (isBusy(player)) {
            return;
        }
        String tool = tool(item);
        if (Arrays.stream(player.getInventory().getContents()).anyMatch(owned -> tool.equals(tool(owned)))) {
            player.sendMessage(info("Das hast du schon im Inventar."));
        } else if (!player.getInventory().addItem(item).isEmpty()) {
            player.sendMessage(info("Dein Inventar ist voll."));
        } else {
            player.sendActionBar(info("Liegt in deinem Inventar"));
        }
    }

    private boolean isBusy(Player player) {
        if (busy.test(player)) {
            player.sendMessage(info("Das geht erst nach dem Spiel."));
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------ Gegenstände

    private ItemStack bazooka() {
        return item(Material.BREEZE_ROD, BAZOOKA, "Schneebazooka", List.of("Rechtsklick: Riesenschneeball abfeuern"));
    }

    private ItemStack bomb() {
        ItemStack item = item(Material.FIREWORK_STAR, BOMB, "Kugelbombe",
            List.of("Rechtsklick: hinlegen und anzünden", "Nach 10 Sekunden kommt das Riesenfeuerwerk", "Macht nichts kaputt"));
        item.editMeta(FireworkEffectMeta.class, meta -> {
            meta.setEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE).withColor(Color.RED).build());
            meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        });
        return item;
    }

    private ItemStack igniter(Show show) {
        ItemStack item = item(Material.FIREWORK_STAR, IGNITER, "Zünder: " + show.title,
            List.of("Rechtsklick: Show starten", "Schleichen + Rechtsklick: andere Show wählen"));
        item.editPersistentDataContainer(data -> data.set(showKey, PersistentDataType.STRING, show.id()));
        return item;
    }

    private ItemStack item(Material material, String tool, String title, List<String> lore) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.displayName(Component.text(title, NamedTextColor.AQUA, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
            meta.lore(lore.stream().map(line -> gray(line).decoration(TextDecoration.ITALIC, false)).toList());
            meta.setEnchantmentGlintOverride(true);
            meta.setMaxStackSize(1);
            meta.getPersistentDataContainer().set(toolKey, PersistentDataType.STRING, tool);
        });
        return item;
    }

    private String tool(ItemStack item) {
        return item == null ? null : item.getPersistentDataContainer().get(toolKey, PersistentDataType.STRING);
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        String tool = tool(event.getItem());
        if (tool == null || event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (event.getHand() != EquipmentSlot.HAND || player.hasCooldown(item) || isBusy(player)
            || !player.hasPermission("effekte.nutzen")) {
            return;
        }
        if (tool.equals(BAZOOKA)) {
            player.setCooldown(item, SHOT_COOLDOWN);
            runner.shot(new SnowShot(player), player.getUniqueId());
            return;
        }
        if (tool.equals(BOMB)) {
            player.setCooldown(item, IGNITE_COOLDOWN);
            placeBomb(player, event.getClickedBlock() == null ? player.getLocation().add(0, 0.5, 0)
                : event.getClickedBlock().getRelative(event.getBlockFace()).getLocation().add(0.5, 0.5, 0.5));
            return;
        }
        Show show = Show.byId(item.getPersistentDataContainer().getOrDefault(showKey, PersistentDataType.STRING, ""));
        if (show == null) {
            show = Show.FEUERWERK;
        }
        if (player.isSneaking()) {
            Show next = Show.values()[(show.ordinal() + 1) % Show.values().length];
            player.getInventory().setItemInMainHand(igniter(next));
            player.sendActionBar(info("Zünder: " + next.title));
        } else {
            player.setCooldown(item, IGNITE_COOLDOWN);
            start(player, show, "");
        }
    }

    /** Raketen aus der Show sind nur Deko. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager().getScoreboardTags().contains(FireworkShow.TAG)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        wings.forget(event.getPlayer());
    }

    // ----------------------------------------------------------------- Befehl

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String choice = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (choice.equals(STOP)) {
            stop(sender);
            return true;
        }
        Show show = Show.byId(choice);
        String text = args.length < 2 ? "" : Formation.clean(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
        if (show != null && args.length > 1) {
            String problem = show != Show.DROHNEN ? "Einen Text gibt es nur bei der Drohnenshow."
                : text.isEmpty() ? "Diese Zeichen können die Drohnen nicht fliegen."
                : text.length() > Formation.MAX_TEXT ? "Der Text darf höchstens " + Formation.MAX_TEXT + " Zeichen haben."
                : null;
            if (problem != null) {
                sender.sendMessage(info(problem));
                return true;
            }
        }
        if (sender instanceof BlockCommandSender block && show != null) {
            startFromBlock(block, show, text);
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Das geht nur im Spiel oder mit einem Befehlsblock."));
            return true;
        }
        if (show != null) {
            start(player, show, text);
            return true;
        }
        switch (choice) {
            case "" -> openMenu(player);
            case BAZOOKA -> give(player, bazooka());
            case BOMB -> give(player, bomb());
            case IGNITER -> give(player, igniter(Show.FEUERWERK));
            case WINGS -> toggleWings(player);
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Die Show startet über dem Befehlsblock in die Richtung, in die er zeigt. */
    private void startFromBlock(BlockCommandSender sender, Show show, String text) {
        String refusal = runner.refusal(NOBODY);
        if (refusal != null) {
            sender.sendMessage(info(refusal));
            return;
        }
        Location location = sender.getBlock().getLocation().add(0.5, 1, 0.5);
        if (sender.getBlock().getBlockData() instanceof Directional directional
            && directional.getFacing().getModY() == 0) {
            location.setDirection(directional.getFacing().getDirection());
        }
        runner.show(show.create(Stage.of(location), text), NOBODY);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        List<String> options = new ArrayList<>();
        for (Show show : Show.values()) {
            options.add(show.id());
        }
        options.addAll(List.of(BAZOOKA, BOMB, IGNITER, WINGS, STOP));
        return options.stream().filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
    }

    private static Component gray(String text) {
        return Component.text(text, NamedTextColor.GRAY);
    }

    private static Component info(String text) {
        return Component.text("❄ ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE));
    }
}
