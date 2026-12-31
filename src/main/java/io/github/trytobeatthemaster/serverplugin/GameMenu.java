package io.github.trytobeatthemaster.serverplugin;

import io.github.trytobeatthemaster.serverplugin.welten.WorldModule;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;

/** Befehl /spiel: alle Spiele in einem Menü, Mitspieler lassen sich direkt hinzufügen. */
public final class GameMenu implements TabExecutor {

    private static final String ADD_PERMISSION = "spiele.hinzufuegen";
    private static final int MAX_HEADS = 27;

    /**
     * problem: warum es gerade nicht startet, sonst null. invite: normale Einladung.
     * start: nimmt alle ohne Nachfrage auf und legt gleich los.
     */
    public record Entry(String title, String blurb, Material icon, String permission, String leaveCommand,
                        Supplier<String> problem, Predicate<Player> plays, Consumer<Player> invite,
                        Consumer<List<Player>> start) {
    }

    private final List<Entry> entries;
    private final Predicate<Player> busy;
    private final Predicate<Player> mayPlay;

    GameMenu(JavaPlugin plugin, List<Entry> entries, Predicate<Player> busy, Predicate<Player> mayPlay) {
        this.entries = entries;
        this.busy = busy;
        this.mayPlay = mayPlay;
        var command = plugin.getCommand("spiel");
        command.setExecutor(this);
        command.setTabCompleter(this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(info("Das geht nur im Spiel."));
        } else if (busy.test(player)) {
            player.sendMessage(info("Du bist gerade in einem Spiel. Mit /abbrechen beendest du es."));
        } else if (!mayPlay.test(player)) {
            player.sendMessage(WorldModule.creativeOnly());
        } else {
            openGames(player);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }

    private void openGames(Player player) {
        Menu menu = new Menu(Component.text("Welches Spiel?", NamedTextColor.DARK_AQUA), 3);
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            String problem = entry.problem().get();
            menu.button(10 + i * 2, new ItemStack(entry.icon()), Component.text(entry.title(), NamedTextColor.GOLD), List.of(
                Component.text(entry.blurb(), NamedTextColor.GRAY),
                problem == null ? Component.text("Klick zum Starten", NamedTextColor.GREEN)
                    : Component.text(problem, NamedTextColor.RED)), false, clicker -> choose(clicker, entry));
        }
        menu.open(player);
    }

    private void choose(Player player, Entry entry) {
        String problem = player.hasPermission(entry.permission()) ? entry.problem().get() : "Das darfst du nicht spielen.";
        if (problem != null) {
            player.closeInventory();
            player.sendMessage(info(problem));
        } else if (player.hasPermission(ADD_PERMISSION)) {
            openPlayers(player, entry);
        } else {
            player.closeInventory();
            entry.invite().accept(player);
        }
    }

    /** Am Anfang sind alle ausgewählt, die Zeit haben. Ein Klick auf einen Kopf nimmt ihn heraus. */
    private void openPlayers(Player starter, Entry entry) {
        Menu menu = new Menu(Component.text(entry.title() + ": Wer spielt mit?", NamedTextColor.DARK_AQUA), 5);
        Set<UUID> chosen = new HashSet<>();
        int slot = 0;
        for (Player player : starterFirst(starter)) {
            if (slot == MAX_HEADS) {
                break;
            }
            if (isFree(player)) {
                chosen.add(player.getUniqueId());
            }
            head(menu, slot++, player, chosen);
        }
        menu.button(38, new ItemStack(Material.BELL), Component.text("Nur einladen", NamedTextColor.YELLOW),
            List.of(Component.text("Jeder entscheidet selbst", NamedTextColor.GRAY)), false, clicker -> {
                clicker.closeInventory();
                entry.invite().accept(clicker);
            });
        menu.button(42, new ItemStack(Material.LIME_CONCRETE), Component.text("LOS!", NamedTextColor.GREEN),
            List.of(Component.text("Startet sofort mit allen Ausgewählten", NamedTextColor.GRAY)), true, clicker -> {
                clicker.closeInventory();
                start(clicker, entry, chosen);
            });
        menu.open(starter);
    }

    private void head(Menu menu, int slot, Player player, Set<UUID> chosen) {
        boolean in = chosen.contains(player.getUniqueId());
        ItemStack icon = new ItemStack(Material.PLAYER_HEAD);
        icon.editMeta(SkullMeta.class, meta -> meta.setPlayerProfile(player.getPlayerProfile()));
        Component state = !mayPlay.test(player) ? Component.text("Ist nicht in der Kreativwelt", NamedTextColor.RED)
            : !isFree(player) ? Component.text("Kann gerade nicht", NamedTextColor.RED)
            : in ? Component.text("✔ Spielt mit, Klick nimmt ihn raus", NamedTextColor.GREEN)
            : Component.text("✖ Spielt nicht mit, Klick holt ihn rein", NamedTextColor.GRAY);
        menu.button(slot, icon, Component.text(player.getName(), in ? NamedTextColor.GREEN : NamedTextColor.GRAY),
            List.of(state), in, clicker -> {
                if (!chosen.remove(player.getUniqueId()) && isFree(player)) {
                    chosen.add(player.getUniqueId());
                }
                head(menu, slot, player, chosen);
            });
    }

    private void start(Player starter, Entry entry, Set<UUID> chosen) {
        String problem = entry.problem().get();
        List<Player> players = starterFirst(starter).stream()
            .filter(player -> chosen.contains(player.getUniqueId()) && isFree(player)).toList();
        if (problem != null || players.isEmpty()) {
            starter.sendMessage(info(problem != null ? problem : "Es ist niemand ausgewählt, der gerade Zeit hat."));
            return;
        }
        entry.start().accept(players);
        List<Player> added = players.stream().filter(entry.plays()).toList();
        if (added.isEmpty() && !players.contains(starter)) {
            starter.sendMessage(info("Das Spiel konnte nicht starten."));
        }
        for (Player player : added) {
            if (!player.equals(starter)) {
                player.sendMessage(info(starter.getName() + " hat dich zu " + entry.title()
                    + " hinzugefügt. Aussteigen: " + entry.leaveCommand()));
            }
        }
    }

    private boolean isFree(Player player) {
        return player.isOnline() && !player.isDead() && !busy.test(player) && mayPlay.test(player);
    }

    private static List<Player> starterFirst(Player starter) {
        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
        players.remove(starter);
        players.addFirst(starter);
        return players;
    }

    private static Component info(String text) {
        return Component.text("❄ ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE));
    }
}
