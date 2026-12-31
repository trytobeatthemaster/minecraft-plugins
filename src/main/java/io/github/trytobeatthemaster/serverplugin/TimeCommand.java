package io.github.trytobeatthemaster.serverplugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Kurzform /time night und /time day. Alles andere geht unverändert an den eingebauten Befehl. */
final class TimeCommand implements TabExecutor {

    private static final String PERMISSION = "zeit.setzen";
    private static final String BUILT_IN = "minecraft:time ";
    private static final Map<String, Long> TIMES = Map.of("day", 1000L, "tag", 1000L, "night", 15_000L, "nacht", 15_000L);

    private final Predicate<Player> creative;

    /** creative: Dort darf jeder die Zeit umstellen, sonst nur mit Berechtigung. */
    TimeCommand(JavaPlugin plugin, Predicate<Player> creative) {
        this.creative = creative;
        var command = plugin.getCommand("time");
        command.setExecutor(this);
        command.setTabCompleter(this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Long time = args.length == 1 ? TIMES.get(args[0].toLowerCase(Locale.ROOT)) : null;
        if (time == null) {
            Bukkit.dispatchCommand(sender, (BUILT_IN + String.join(" ", args)).strip());
            return true;
        }
        if (!mayUse(sender)) {
            sender.sendMessage(info("In Survival dürfen nur Admins die Zeit umstellen. In der Kreativwelt darf es jeder."));
            return true;
        }
        World world = sender instanceof Player player ? player.getWorld() : Bukkit.getWorlds().getFirst();
        world.setTime(time);
        sender.sendMessage(info(time > 12_000 ? "Es ist Nacht." : "Es ist Tag."));
        return true;
    }

    private boolean mayUse(CommandSender sender) {
        return sender.hasPermission(PERMISSION) || sender instanceof Player player && creative.test(player);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1 && mayUse(sender)) {
            String typed = args[0].toLowerCase(Locale.ROOT);
            TIMES.keySet().stream().filter(name -> name.startsWith(typed)).sorted().forEach(options::add);
        }
        List<String> builtIn = Bukkit.getCommandMap().tabComplete(sender, BUILT_IN + String.join(" ", args));
        if (builtIn != null) {
            options.addAll(builtIn);
        }
        return options;
    }

    private static Component info(String text) {
        return Component.text("☾ ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE));
    }
}
