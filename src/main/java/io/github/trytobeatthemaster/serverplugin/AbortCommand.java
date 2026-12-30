package io.github.trytobeatthemaster.serverplugin;

import java.util.List;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Befehl /abbrechen: Jeder Mitspieler darf sein Spiel für alle beenden, Admins jedes. */
public final class AbortCommand implements TabExecutor {

    private static final String ANY_GAME = "spiele.abbrechen";

    /** running: läuft oder lädt gerade ein. stop muss jeden zurückbringen und alles aufräumen. */
    public record Game(String title, Predicate<Player> plays, java.util.function.BooleanSupplier running, Runnable stop) {
    }

    private final List<Game> games;

    AbortCommand(JavaPlugin plugin, List<Game> games) {
        this.games = games;
        var command = plugin.getCommand("abbrechen");
        command.setExecutor(this);
        command.setTabCompleter(this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        List<Game> chosen = sender instanceof Player player
            ? games.stream().filter(game -> game.plays().test(player)).toList() : List.of();
        if (chosen.isEmpty() && sender.hasPermission(ANY_GAME)) {
            chosen = games.stream().filter(game -> game.running().getAsBoolean()).toList();
        }
        if (chosen.isEmpty()) {
            sender.sendMessage(text("Du spielst gerade nichts, das man abbrechen könnte."));
            return true;
        }
        for (Game game : chosen) {
            game.stop().run();
            Bukkit.broadcast(text(sender.getName() + " hat das Spiel abgebrochen: " + game.title()));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }

    /** Hinweis zum Spielstart mit anklickbarem Knopf. */
    public static Component hint() {
        return text("Keine Lust mehr? ").append(Component.text("[SPIEL ABBRECHEN]", NamedTextColor.RED, TextDecoration.BOLD)
            .clickEvent(ClickEvent.runCommand("/abbrechen"))).append(Component.text(" beendet es für alle.", NamedTextColor.WHITE));
    }

    private static Component text(String text) {
        return Component.text("✖ ", NamedTextColor.RED).append(Component.text(text, NamedTextColor.WHITE));
    }
}
