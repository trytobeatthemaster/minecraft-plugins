package io.github.trytobeatthemaster.serverplugin.rennen;

import io.github.trytobeatthemaster.serverplugin.AbortCommand;
import io.github.trytobeatthemaster.serverplugin.GameMenu;
import io.github.trytobeatthemaster.serverplugin.HomeFlight;
import io.github.trytobeatthemaster.serverplugin.musik.MusicPlayer;
import io.github.trytobeatthemaster.serverplugin.schneeball.SnapshotStore;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Verbindet Schlittenrennen und Rentierreiten mit dem Plugin: /schlitten und /rentier. */
public final class RaceModule {

    private static final String STOP_PERMISSION = "rennen.stop";

    private final RaceWorld world;
    private final List<Race<?>> races;

    public RaceModule(JavaPlugin plugin, SnapshotStore snapshots, MusicPlayer music, Predicate<Player> playsElsewhere,
                      HomeFlight homeFlight) {
        world = new RaceWorld(plugin);
        Records records = new Records(plugin);
        races = List.of(new SledRace(plugin, world, snapshots, music, records),
            new ReindeerRace(plugin, world, snapshots, music, records));
        plugin.getServer().getPluginManager().registerEvents(new RaceListener(world, races), plugin);
        for (Race<?> race : races) {
            race.setHomeFlight(homeFlight);
            race.setBusyElsewhere(player -> playsElsewhere.test(player)
                || races.stream().anyMatch(other -> other != race && other.isPlaying(player)));
            PluginCommand command = plugin.getCommand(race.command);
            if (command == null) {
                throw new IllegalStateException("Befehl " + race.command + " fehlt in plugin.yml");
            }
            Commands commands = new Commands(race);
            command.setExecutor(commands);
            command.setTabCompleter(commands);
        }
    }

    public void setMayPlay(Predicate<Player> mayPlay) {
        races.forEach(race -> race.setMayPlay(mayPlay));
    }

    /** Spielt mit oder hat sich gerade angemeldet. */
    public boolean isPlaying(Player player) {
        return races.stream().anyMatch(race -> race.isPlaying(player));
    }

    public List<GameMenu.Entry> entries() {
        return races.stream().flatMap(race -> race.entries().stream()).toList();
    }

    public List<AbortCommand.Game> games() {
        return races.stream().map(race -> new AbortCommand.Game(race.title(), race::isPlaying, race::isActive, race::stop)).toList();
    }

    public void disable() {
        races.forEach(Race::stop);
        world.close();
    }

    private record Commands(Race<?> race) implements TabExecutor {

        @Override
        public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
            String action = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            if (action.equals("stop")) {
                if (sender.hasPermission(STOP_PERMISSION)) {
                    race.stop();
                    sender.sendMessage(Race.info("Rennen beendet."));
                } else {
                    sender.sendMessage(Race.info("Nur Admins können das Rennen für alle beenden."));
                }
                return true;
            }
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Race.info("Das geht nur im Spiel."));
                return true;
            }
            switch (action) {
                case "" -> race.open(player);
                case "verlassen" -> race.leave(player);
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
}
