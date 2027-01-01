package io.github.trytobeatthemaster.serverplugin.ski;

import io.github.trytobeatthemaster.serverplugin.Items;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Befehl /ski: Skier zum Anziehen. Wer sie an den Füßen hat, gleitet auf Schnee und Eis, sonst ist nichts zu merken. */
public final class SkiModule implements TabExecutor, Listener {

    /** Schaden eines Sturzes aus etwa zwölf Blöcken. So weit federn die Skier im Schnee. */
    private static final double SOFT_DAMAGE = 9;

    private final JavaPlugin plugin;
    private final Predicate<Player> busy;
    private final NamespacedKey itemKey;
    private final Map<UUID, Skier> skiers = new HashMap<>();

    public SkiModule(JavaPlugin plugin, Predicate<Player> busy) {
        this.plugin = plugin;
        this.busy = busy;
        itemKey = new NamespacedKey(plugin, "ski");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        var command = plugin.getCommand("ski");
        command.setExecutor(this);
        command.setTabCompleter(this);
        plugin.getServer().getScheduler().runTaskTimer(plugin, () -> plugin.getServer().getOnlinePlayers().forEach(this::tick), 1, 1);
    }

    public void disable() {
        skiers.values().forEach(Skier::end);
        skiers.clear();
    }

    private void tick(Player player) {
        if (!maySki(player)) {
            takeOff(player);
            return;
        }
        try {
            skiers.computeIfAbsent(player.getUniqueId(), id -> new Skier(plugin, player)).tick();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Skier von " + player.getName() + " stehen still", e);
            takeOff(player);
        }
    }

    private boolean maySki(Player player) {
        return isSki(player.getInventory().getBoots()) && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR
            && !player.isInsideVehicle() && !player.isFlying() && !player.isGliding() && !player.isSleeping()
            && !player.isInWater() && !player.isInLava() && !player.isClimbing() && !busy.test(player)
            && player.hasPermission("ski.fahren");
    }

    private void takeOff(Player player) {
        Skier skier = skiers.remove(player.getUniqueId());
        if (skier != null) {
            skier.end();
        }
    }

    // -------------------------------------------------------- Ereignisse

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        takeOff(event.getPlayer());
    }

    /** Hinter dem Portal kämen sonst Kopien der Bretter an. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPortal(PlayerPortalEvent event) {
        takeOff(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        halt(event.getPlayer());
    }

    /** Viele Befehle bringen woandershin, und das geht nicht mit Passagieren. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        halt(event.getPlayer());
    }

    /** Jemand anderes hat die Bretter abgesetzt, um den Spieler zu teleportieren. */
    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (event.getDismounted() instanceof Player player) {
            Skier skier = skiers.get(player.getUniqueId());
            if (skier != null) {
                skier.dropped(event.getEntity());
            }
        }
    }

    private void halt(Player player) {
        Skier skier = skiers.get(player.getUniqueId());
        if (skier != null) {
            skier.halt();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && event.getEntity() instanceof Player player
            && event.getDamage() <= SOFT_DAMAGE && skiers.containsKey(player.getUniqueId())
            && Slope.surface(player.getLocation()) == SkiPhysics.Surface.SNOW) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------- Befehl

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Das geht nur im Spiel."));
            return true;
        }
        if (busy.test(player)) {
            tell(player, "Das geht erst nach dem Spiel.");
        } else if (isSki(player.getInventory().getBoots())) {
            tell(player, "Du hast deine Skier schon an. W schiebt an, bergab geht es von allein.");
        } else if (Arrays.stream(player.getInventory().getContents()).anyMatch(this::isSki)) {
            tell(player, "Die Skier hast du schon im Inventar. Nimm sie in die Hand und zieh sie mit Rechtsklick an.");
        } else if (player.getInventory().getBoots() == null || player.getInventory().getBoots().isEmpty()) {
            player.getInventory().setBoots(item());
            tell(player, "Skier sind an! W schiebt an, Maus lenkt, S bremst, Sprinten ist die Schusshocke, Leertaste springt.");
        } else if (!player.getInventory().addItem(item()).isEmpty()) {
            tell(player, "Dein Inventar ist voll.");
        } else {
            tell(player, "Nimm die Skier in die Hand und zieh sie mit Rechtsklick an. Deine Schuhe landen in der Hand.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }

    private ItemStack item() {
        ItemStack item = Items.named(new ItemStack(Material.LEATHER_BOOTS), "Skier", "Anziehen und ab in den Schnee",
            "W: anschieben, S: bremsen", "Maus, A und D: lenken", "Sprinten: Schusshocke", "Leertaste: springen");
        item.editMeta(LeatherArmorMeta.class, meta -> {
            meta.setColor(Color.fromRGB(0x2F6FD0));
            meta.setUnbreakable(true);
            meta.addItemFlags(ItemFlag.HIDE_DYE, ItemFlag.HIDE_UNBREAKABLE);
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.BOOLEAN, true);
        });
        return item;
    }

    private boolean isSki(ItemStack item) {
        return item != null && item.getPersistentDataContainer().has(itemKey);
    }

    private static void tell(Player player, String text) {
        player.sendMessage(Component.text("❄ ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE)));
    }
}
