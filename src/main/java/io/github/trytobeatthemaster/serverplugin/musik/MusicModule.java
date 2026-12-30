package io.github.trytobeatthemaster.serverplugin.musik;

import io.github.trytobeatthemaster.serverplugin.Menu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** Befehl /musik mit Auswahlmenü. */
public final class MusicModule implements TabExecutor, Listener {

    private static final Material[] ICONS = {
        Material.BELL, Material.SPRUCE_SAPLING, Material.CAKE, Material.LANTERN,
        Material.SPRUCE_LEAVES, Material.GOLD_BLOCK, Material.RED_WOOL};

    private final MusicPlayer music;

    public MusicModule(JavaPlugin plugin) {
        music = new MusicPlayer(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        var command = plugin.getCommand("musik");
        command.setExecutor(this);
        command.setTabCompleter(this);
    }

    public MusicPlayer player() {
        return music;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        music.forget(event.getPlayer());
    }

    private void openMenu(Player player) {
        String current = music.choice(player);
        Menu menu = new Menu(Component.text("♪ Weihnachtsmusik", NamedTextColor.DARK_RED), 3);
        option(menu, 4, Material.JUKEBOX, "Alle Lieder im Wechsel", MusicPlayer.MIX, current);
        for (int i = 0; i < Songs.ALL.size(); i++) {
            option(menu, 10 + i, ICONS[i], Songs.ALL.get(i).title(), Songs.ALL.get(i).id(), current);
        }
        option(menu, 22, Material.BARRIER, "Musik aus", MusicPlayer.OFF, current);
        menu.open(player);
    }

    private void option(Menu menu, int slot, Material icon, String title, String choice, String current) {
        boolean active = choice.equals(current);
        menu.button(slot, new ItemStack(icon), Component.text(title, active ? NamedTextColor.GREEN : NamedTextColor.GOLD),
            List.of(Component.text(active ? "Läuft gerade" : "Klicken zum Auswählen", NamedTextColor.GRAY)), active,
            player -> {
                select(player, choice, title);
                openMenu(player);
            });
    }

    private void select(Player player, String choice, String title) {
        music.choose(player, choice);
        boolean afterGame = choice.equals(MusicPlayer.OFF) && music.isInGame(player);
        player.sendActionBar(Component.text("♪ " + (afterGame ? "Musik geht nach dem Spiel aus" : title), NamedTextColor.AQUA));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Das geht nur im Spiel."));
            return true;
        }
        if (args.length == 0) {
            openMenu(player);
            return true;
        }
        String choice = args[0].toLowerCase(Locale.ROOT);
        if (!choices().contains(choice)) {
            return false;
        }
        select(player, choice, Songs.ALL.stream().filter(song -> song.id().equals(choice))
            .map(Songs.Song::title).findFirst().orElse(choice.equals(MusicPlayer.OFF) ? "Musik aus" : "Alle Lieder im Wechsel"));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length == 1
            ? choices().stream().filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT))).toList()
            : List.of();
    }

    private static List<String> choices() {
        List<String> choices = new ArrayList<>(List.of(MusicPlayer.MIX, MusicPlayer.OFF));
        Songs.ALL.forEach(song -> choices.add(song.id()));
        return choices;
    }
}
