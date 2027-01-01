package io.github.trytobeatthemaster.serverplugin.punkte;

import io.github.trytobeatthemaster.serverplugin.Menu;
import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.punkte.CheckpointStore.Checkpoint;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** Befehl /check: eigene Punkte setzen und über ein Menü dorthin zurückkehren. */
public final class CheckpointModule implements TabExecutor {

    private static final int MAX_POINTS = 45;
    private static final int MAX_NAME = 24;
    private static final int ROW = 9;

    private final JavaPlugin plugin;
    private final Predicate<Player> busy;
    private final CheckpointStore store;

    public CheckpointModule(JavaPlugin plugin, Predicate<Player> busy) {
        this.plugin = plugin;
        this.busy = busy;
        store = new CheckpointStore(plugin.getDataFolder().toPath().resolve("punkte"));
        var command = plugin.getCommand("check");
        command.setExecutor(this);
        command.setTabCompleter(this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Das geht nur im Spiel."));
            return true;
        }
        String name = String.join(" ", args).strip();
        if (name.isEmpty()) {
            openMenu(player);
            return true;
        }
        List<Checkpoint> points = load(player);
        if (points == null) {
            return true;
        }
        Checkpoint existing = CheckpointStore.find(points, name);
        if (existing != null) {
            travel(player, existing);
        } else {
            add(player, name);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            return List.of();
        }
        // Namen dürfen Leerzeichen haben, ergänzt wird immer nur das letzte Wort
        String typed = String.join(" ", args).toLowerCase(Locale.ROOT);
        int done = typed.lastIndexOf(' ') + 1;
        try {
            return store.load(player.getUniqueId()).stream().map(Checkpoint::name)
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed)).map(name -> name.substring(done)).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    // ------------------------------------------------------------------- Menü

    private void openMenu(Player player) {
        List<Checkpoint> points = load(player);
        if (points == null) {
            return;
        }
        int shown = Math.min(points.size(), MAX_POINTS);
        int rows = Math.max(1, (shown + ROW - 1) / ROW);
        Menu menu = new Menu(Component.text("⚑ Meine Punkte", NamedTextColor.DARK_GREEN), rows + 1);
        for (int i = 0; i < shown; i++) {
            Checkpoint point = points.get(i);
            menu.button(i, new ItemStack(icon(point)), Component.text(point.name(), NamedTextColor.GOLD),
                List.of(Component.text(place(point), NamedTextColor.GRAY),
                    Component.text("Linksklick: hinteleportieren", NamedTextColor.YELLOW),
                    Component.text("Rechtsklick: löschen", NamedTextColor.RED)), false,
                clicker -> {
                    clicker.closeInventory();
                    travel(clicker, point);
                }, clicker -> confirmDelete(clicker, point));
        }
        menu.button(rows * ROW + 4, new ItemStack(Material.LIME_DYE),
            Component.text("Neuer Punkt hier", NamedTextColor.GREEN),
            List.of(Component.text("Mit eigenem Namen: /check Weihnachtsmarkt", NamedTextColor.GRAY),
                Component.text("Das Bild ist der Gegenstand in deiner Hand", NamedTextColor.GRAY)), false,
            clicker -> {
                List<Checkpoint> current = load(clicker);
                if (current != null && add(clicker, CheckpointStore.freeName(current))) {
                    openMenu(clicker);
                }
            });
        menu.open(player);
    }

    private void confirmDelete(Player player, Checkpoint point) {
        Menu menu = new Menu(Component.text(point.name() + " löschen?", NamedTextColor.DARK_RED), 1);
        menu.button(3, new ItemStack(Material.RED_CONCRETE), Component.text("Löschen", NamedTextColor.RED), List.of(),
            false, clicker -> {
                List<Checkpoint> points = load(clicker);
                if (points != null && points.remove(point) && save(clicker, points)) {
                    tell(clicker, point.name() + " ist gelöscht.");
                }
                openMenu(clicker);
            });
        menu.button(5, new ItemStack(Material.LIME_CONCRETE), Component.text("Behalten", NamedTextColor.GREEN), List.of(),
            false, this::openMenu);
        menu.open(player);
    }

    private static Material icon(Checkpoint point) {
        Material material = point.icon() == null ? null : Material.getMaterial(point.icon());
        return material == null || !material.isItem() || material.isAir() ? Material.COMPASS : material;
    }

    private static String place(Checkpoint point) {
        World world = Bukkit.getWorld(point.world());
        String name = world == null ? point.worldName() + " (nicht geladen)" : switch (world.getEnvironment()) {
            case NETHER -> "Nether";
            case THE_END -> "Ende";
            default -> world.equals(SurvivalWorld.world()) ? "Survival"
                : world.getName().equals("kreativ") ? "Kreativ" : world.getName();
        };
        return name + ": " + Math.round(point.x()) + ", " + Math.round(point.y()) + ", " + Math.round(point.z());
    }

    // --------------------------------------------------------------- Aktionen

    private boolean add(Player player, String name) {
        if (isBusy(player)) {
            return false;
        }
        if (name.length() > MAX_NAME) {
            tell(player, "Der Name darf höchstens " + MAX_NAME + " Zeichen haben.");
            return false;
        }
        List<Checkpoint> points = load(player);
        if (points == null) {
            return false;
        }
        if (points.size() >= MAX_POINTS) {
            tell(player, "Mehr als " + MAX_POINTS + " Punkte gehen nicht. Lösche erst einen im Menü.");
            return false;
        }
        Location at = player.getLocation();
        Material held = player.getInventory().getItemInMainHand().getType();
        points.add(new Checkpoint(name, (held.isAir() ? Material.COMPASS : held).name(), at.getWorld().getUID(),
            at.getWorld().getName(), at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch()));
        if (!save(player, points)) {
            return false;
        }
        tell(player, "Punkt " + name + " gesetzt. Zurück kommst du mit /check");
        player.playSound(player, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.5f);
        return true;
    }

    private void travel(Player player, Checkpoint point) {
        if (isBusy(player)) {
            return;
        }
        World world = Bukkit.getWorld(point.world());
        if (world == null) {
            tell(player, "Die Welt von " + point.name() + " ist gerade nicht geladen.");
            return;
        }
        player.leaveVehicle();
        player.eject();
        player.teleportAsync(new Location(world, point.x(), point.y(), point.z(), point.yaw(), point.pitch()))
            .thenAccept(done -> {
                if (!done) {
                    tell(player, "Der Teleport wurde verhindert.");
                    return;
                }
                player.setFallDistance(0);
                player.sendActionBar(info(point.name()));
                world.spawnParticle(Particle.SNOWFLAKE, player.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.05);
                world.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.4f);
            });
    }

    private boolean isBusy(Player player) {
        if (busy.test(player)) {
            tell(player, "Während eines Spiels geht das nicht.");
            return true;
        }
        return player.isDead();
    }

    /** null, wenn die Datei kaputt ist. Dann wird auch nichts überschrieben. */
    private List<Checkpoint> load(Player player) {
        try {
            return store.load(player.getUniqueId());
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Punkte von " + player.getName() + " nicht lesbar", e);
            tell(player, "Deine Punkte sind gerade nicht lesbar. Der Grund steht im Server-Log.");
            return null;
        }
    }

    private boolean save(Player player, List<Checkpoint> points) {
        try {
            store.save(player.getUniqueId(), points);
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Punkte von " + player.getName() + " nicht gespeichert", e);
            tell(player, "Das konnte nicht gespeichert werden.");
            return false;
        }
    }

    private static void tell(Player player, String text) {
        player.sendMessage(info(text));
    }

    private static Component info(String text) {
        return Component.text("⚑ ", NamedTextColor.GREEN).append(Component.text(text, NamedTextColor.WHITE));
    }
}
