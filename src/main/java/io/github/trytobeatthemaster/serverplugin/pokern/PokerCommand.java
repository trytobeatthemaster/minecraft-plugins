package io.github.trytobeatthemaster.serverplugin.pokern;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Den;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** /pokern für Admins: eine Runde ansehen, ohne auf den Abend zu warten. */
final class PokerCommand implements TabExecutor {

    private static final double RANGE = 128;
    private static final List<String> OPTIONS = List.of("start", "ende", "wo");

    private final PokerModule module;
    private final boolean active;

    PokerCommand(PokerModule module, boolean active) {
        this.module = module;
        this.active = active;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "wo" : args[0].toLowerCase(Locale.ROOT);
        if (!active) {
            say(sender, "Das Pokern ist in der config.yml abgeschaltet.");
        } else if (action.equals("ende")) {
            say(sender, module.stopAll() == 0 ? "Gerade spielt niemand." : "Schluss, alle Karten weg.");
        } else if (!(sender instanceof Player player)) {
            say(sender, "Das geht nur als Spieler.");
        } else if (!SurvivalWorld.is(player.getWorld())) {
            say(player, "Die Dorfbewohner pokern nur in der Survival-Welt: /survival");
        } else if (!OPTIONS.contains(action)) {
            return false;
        } else {
            List<Den> dens = module.near(player.getLocation(), RANGE);
            if (dens.isEmpty()) {
                say(player, "In der Nähe gibt es keinen Pokerraum. Ein Haus mit einem baut /haus sofort raureifhafen gasthaus pokerraum");
            } else if (action.equals("start") && module.describe(dens.getFirst()) != null) {
                say(player, "Dort wird schon gespielt. " + where(player, dens.getFirst()));
            } else if (action.equals("wo")) {
                dens.forEach(den -> say(player, where(player, den)));
            } else {
                say(player, module.start(player.getWorld(), dens.getFirst()) ? "Sie machen sich auf den Weg. " + where(player, dens.getFirst())
                    : module.isWaking(player.getLocation(), dens.getFirst()) ? "Die Bewohner wachen gerade erst auf, versuch es gleich noch einmal."
                    : "Gerade geht das nicht. Es braucht mindestens drei freie, erwachsene Bewohner in der Nähe des Raums, "
                        + "und zur Schlafenszeit spielt niemand.");
            }
        }
        return true;
    }

    private String where(Player player, Den den) {
        Pos table = den.table().getFirst();
        String state = module.describe(den);
        return "Pokerraum bei " + table.x() + " " + table.y() + " " + table.z() + ", "
            + Math.round(player.getLocation().toVector().distance(new Vector(table.x(), table.y(), table.z())))
            + " Blöcke entfernt. " + (state == null ? "Gerade spielt dort niemand." : state);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        String typed = args.length == 1 ? args[0].toLowerCase(Locale.ROOT) : "";
        return args.length == 1 ? OPTIONS.stream().filter(option -> option.startsWith(typed)).toList() : List.of();
    }

    private static void say(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.AQUA));
    }
}
