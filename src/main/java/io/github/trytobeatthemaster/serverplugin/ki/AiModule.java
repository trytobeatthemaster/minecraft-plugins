package io.github.trytobeatthemaster.serverplugin.ki;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.plugin.java.JavaPlugin;

/** Schlüssel und Modell für alles, was ein Sprachmodell nutzt. Befehl /ki für Admins. */
public final class AiModule implements TabExecutor {

    private final JavaPlugin plugin;
    private final AiKey key = AiKey.load();
    private final Path file;
    private volatile AiModel model;

    public AiModule(JavaPlugin plugin) {
        this.plugin = plugin;
        file = plugin.getDataPath().resolve("ki-modell.txt");
        model = load();
        var command = plugin.getCommand("ki");
        command.setExecutor(this);
        command.setTabCompleter(this);
        plugin.getLogger().info("Sprachmodell: " + key.status() + ", Modell " + model.id());
    }

    public AiKey key() {
        return key;
    }

    /** Vor jeder Anfrage neu holen, denn /ki ändert es im laufenden Betrieb. */
    public AiModel model() {
        return model;
    }

    private AiModel load() {
        if (!Files.exists(file)) {
            return AiModel.DEFAULT;
        }
        try {
            return AiModel.find(Files.readString(file).strip()).orElse(AiModel.DEFAULT);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Gewähltes Sprachmodell nicht lesbar", e);
            return AiModel.DEFAULT;
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            overview(sender);
        } else if (!args[0].equalsIgnoreCase("modell") || args.length != 2) {
            tell(sender, "Nutze /ki oder /ki modell <" + String.join("|", keys().toList()) + ">.");
        } else {
            AiModel.find(args[1]).ifPresentOrElse(chosen -> choose(sender, chosen),
                () -> tell(sender, "Das Modell " + args[1] + " kenne ich nicht. Zur Wahl stehen: " + String.join(", ", keys().toList()) + "."));
        }
        return true;
    }

    private void overview(CommandSender sender) {
        tell(sender, "Schlüssel: " + key.status());
        for (AiModel option : AiModel.values()) {
            boolean active = option == model;
            sender.sendMessage(Component.text((active ? "  ● " : "  ○ ") + option.key(), active ? NamedTextColor.GREEN : NamedTextColor.YELLOW)
                .append(Component.text(" (" + option.id() + "), " + option.note(), NamedTextColor.GRAY))
                .clickEvent(ClickEvent.suggestCommand("/ki modell " + option.key())));
        }
    }

    private void choose(CommandSender sender, AiModel chosen) {
        try {
            Path temporary = file.resolveSibling(file.getFileName() + ".neu");
            Files.createDirectories(file.getParent());
            Files.writeString(temporary, chosen.key());
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            model = chosen;
            tell(sender, "Ab jetzt gilt " + chosen.key() + " (" + chosen.id() + "), auch nach einem Neustart.");
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Gewähltes Sprachmodell nicht gespeichert", e);
            tell(sender, "Das konnte nicht gespeichert werden, es bleibt bei " + model.key() + ".");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        Stream<String> options = args.length == 1 ? Stream.of("modell")
            : args.length == 2 && args[0].equalsIgnoreCase("modell") ? keys() : Stream.empty();
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(option -> option.startsWith(typed)).toList();
    }

    private static Stream<String> keys() {
        return Arrays.stream(AiModel.values()).map(AiModel::key);
    }

    private static void tell(CommandSender sender, String text) {
        sender.sendMessage(Component.text("KI: ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE)));
    }
}
