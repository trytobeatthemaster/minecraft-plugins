package io.github.trytobeatthemaster.serverplugin;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommandYamlParser;
import org.bukkit.command.TabExecutor;
import org.bukkit.plugin.java.JavaPlugin;

/** Befehl /serverplugin: zeigt, dass das Plugin läuft, in welcher Version und seit wann. */
final class StatusCommand implements TabExecutor {

    private final JavaPlugin plugin;
    private final Instant loaded = Instant.now();

    StatusCommand(JavaPlugin plugin) {
        this.plugin = plugin;
        var command = plugin.getCommand("serverplugin");
        command.setExecutor(this);
        command.setTabCompleter(this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String commands = String.join(", ", PluginCommandYamlParser.parse(plugin).stream()
            .map(entry -> "/" + entry.getName()).sorted().toList());
        sender.sendMessage(Component.text("✔ ServerPlugin ist aktiv", NamedTextColor.GREEN));
        sender.sendMessage(line("Version", plugin.getPluginMeta().getVersion()));
        sender.sendMessage(line("Geladen vor", age(Duration.between(loaded, Instant.now()))));
        sender.sendMessage(line("Minecraft", plugin.getServer().getMinecraftVersion()));
        sender.sendMessage(line("Befehle", commands));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }

    private static Component line(String name, String value) {
        return Component.text(name + ": ", NamedTextColor.GRAY).append(Component.text(value, NamedTextColor.WHITE));
    }

    private static String age(Duration age) {
        if (age.toMinutes() == 0) {
            return age.toSeconds() + " s";
        }
        return age.toHours() == 0 ? age.toMinutes() + " min" : age.toHours() + " h " + age.toMinutesPart() + " min";
    }
}
