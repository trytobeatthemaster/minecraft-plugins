package io.github.trytobeatthemaster.serverplugin.schneeball;

import io.github.trytobeatthemaster.serverplugin.AbortCommand;
import io.github.trytobeatthemaster.serverplugin.GameMenu;
import io.github.trytobeatthemaster.serverplugin.HomeFlight;
import io.github.trytobeatthemaster.serverplugin.musik.MusicPlayer;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Verbindet das Minispiel mit dem Plugin und stellt den Befehl /schneeball bereit. */
public final class SnowballModule implements TabExecutor {

    private static final String STOP_PERMISSION = "schneeball.stop";

    private final Arena arena;
    private final SnowballGame game;

    public SnowballModule(JavaPlugin plugin, SnapshotStore snapshots, MusicPlayer music, HomeFlight homeFlight) {
        arena = new Arena(plugin);
        game = new SnowballGame(plugin, arena, snapshots, music, homeFlight);
        plugin.getServer().getPluginManager().registerEvents(new SnowballListener(game, arena, snapshots), plugin);
        PluginCommand command = plugin.getCommand("schneeball");
        if (command == null) {
            throw new IllegalStateException("Befehl schneeball fehlt in plugin.yml");
        }
        command.setExecutor(this);
        command.setTabCompleter(this);
    }

    /** Erst aufrufen, wenn alle Welten geladen sind: Gespielt wird in der Kreativwelt. */
    public void removeLeftovers() {
        arena.removeLeftovers();
    }

    public GameMenu.Entry entry() {
        return new GameMenu.Entry("Schneeballschlacht", "Mit Bogen, Flinte und 5 Leben auf der Schneeinsel",
            Material.SNOWBALL, "schneeball.play", "/sb verlassen", game::problem, game::isPlaying, game::join, game::startWith);
    }

    public AbortCommand.Game game() {
        return new AbortCommand.Game("Schneeballschlacht", game::isPlaying, game::isActive, game::stop);
    }

    public void setBusyElsewhere(Predicate<Player> busyElsewhere) {
        game.setBusyElsewhere(busyElsewhere);
    }

    public void setMayPlay(Predicate<Player> mayPlay) {
        game.setMayPlay(mayPlay);
    }

    /** Spielt mit oder hat sich gerade angemeldet. */
    public boolean isPlaying(Player player) {
        return game.isPlaying(player);
    }

    public void disable() {
        game.stop();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (action.equals("stop")) {
            if (sender.hasPermission(STOP_PERMISSION)) {
                game.stop();
                sender.sendMessage(SnowballGame.info("Schneeballschlacht beendet."));
            } else {
                sender.sendMessage(SnowballGame.info("Nur Admins können die Runde für alle beenden."));
            }
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(SnowballGame.info("Das geht nur im Spiel."));
            return true;
        }
        switch (action) {
            case "" -> game.join(player);
            case "verlassen" -> game.leave(player);
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        return List.of("verlassen", "stop").stream()
            .filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT)))
            .filter(option -> !option.equals("stop") || sender.hasPermission(STOP_PERMISSION))
            .toList();
    }
}
