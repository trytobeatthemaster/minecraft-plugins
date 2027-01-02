package io.github.trytobeatthemaster.serverplugin.ki;

import io.github.trytobeatthemaster.serverplugin.siedlung.planer.PlanningBudget;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Level;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.plugin.java.JavaPlugin;

/** Schlüssel und Modell für alles, was ein Sprachmodell nutzt. Befehl /ki für Admins. */
public final class AiModule implements TabExecutor {

    private static final String LEADING = "ki.leitung.";
    private static final String PLANNING = "ki.stadtplanung.";
    private static final String TALKS = "ki.gespraeche.";
    private static final List<String> SWITCH = List.of("an", "aus");
    private static final String TALKS_ON = TALKS + "aktiv";

    private final JavaPlugin plugin;
    private final AiKey key = AiKey.load();
    private final Path file;
    private final AiPlanner planner;
    private final AiLeader leader;
    private final AiChat chat;
    private final AiTalks talks;
    /** Eine Verbindung für alles, entsteht erst bei der ersten Frage */
    private AiClient client;
    private volatile AiModel model;

    public AiModule(JavaPlugin plugin, PlanningBudget budget, PlanningBudget leading) {
        this.plugin = plugin;
        file = plugin.getDataPath().resolve("ki-modell.txt");
        model = load();
        chat = new AiChat(plugin, key, this::model, this::client);
        var config = plugin.getConfig();
        leader = new AiLeader(leading, this::client, key,
            AiModel.find(config.getString(LEADING + "modell", "sonnet")).orElse(AiModel.SONNET),
            config.getDouble(LEADING + "hoechstens-dollar", 1), config.getBoolean(LEADING + "aktiv", true),
            task -> Bukkit.getScheduler().runTaskAsynchronously(plugin, task));
        planner = new AiPlanner(budget, this::client, key,
            AiModel.find(config.getString(PLANNING + "modell", "sonnet")).orElse(AiModel.SONNET),
            config.getDouble(PLANNING + "hoechstens-dollar", 1), config.getBoolean(PLANNING + "aktiv", true));
        talks = new AiTalks(plugin, key, this::model, this::client, new AiBudget(plugin.getDataPath().resolve("ki-verbrauch.json"),
            new AiBudget.Limits(config.getInt(TALKS + "antworten-je-spieler"), config.getInt(TALKS + "antworten-je-server"),
                config.getDouble(TALKS + "hoechstens-dollar")), LocalDate::now, plugin.getLogger()),
            () -> plugin.getConfig().getBoolean(TALKS_ON));
        var command = plugin.getCommand("ki");
        command.setExecutor(this);
        command.setTabCompleter(this);
        // Erst wenn der Server steht
        Bukkit.getScheduler().runTaskLater(plugin, talks::prepare, 100);
        plugin.getLogger().info("Sprachmodell: " + key.status() + ", Modell " + model.id());
    }

    public void disable() {
        leader.switchOn(false);
        planner.switchOn(false);
        talks.close();
        synchronized (this) {
            if (client != null) {
                client.close();
            }
        }
    }

    private synchronized AiClient client() {
        if (client == null) {
            client = new AiClient(key.value().orElseThrow());
        }
        return client;
    }

    public AiLeader leader() {
        return leader;
    }

    public AiPlanner planner() {
        return planner;
    }

    /** Freie Antworten für Figuren im Spiel. */
    public AiTalks talks() {
        return talks;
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
        } else if (args[0].equalsIgnoreCase("frag") && args.length > 1) {
            chat.ask(sender, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
        } else if (args[0].equalsIgnoreCase("neu") && args.length == 1) {
            chat.forget(sender);
        } else if (args[0].equalsIgnoreCase("gespräche") && args.length == 2 && SWITCH.contains(args[1].toLowerCase(Locale.ROOT))) {
            leader.reset();
            switchTalks(sender, args[1].equalsIgnoreCase("an"));
        } else if (args[0].equalsIgnoreCase("leitung") && args.length == 2 && SWITCH.contains(args[1].toLowerCase(Locale.ROOT))) {
            boolean active = args[1].equalsIgnoreCase("an");
            plugin.getConfig().set(LEADING + "aktiv", active);
            plugin.saveConfig();
            leader.switchOn(active);
            tell(sender, leader.status());
        } else if (args[0].equalsIgnoreCase("stadtplanung") && args.length == 2 && SWITCH.contains(args[1].toLowerCase(Locale.ROOT))) {
            boolean active = args[1].equalsIgnoreCase("an");
            plugin.getConfig().set(PLANNING + "aktiv", active);
            plugin.saveConfig();
            leader.reset();
            planner.switchOn(active);
            tell(sender, planner.status());
        } else if (!args[0].equalsIgnoreCase("modell") || args.length != 2) {
            tell(sender, "Nutze /ki frag <Text>, /ki neu, /ki leitung <an|aus>, /ki stadtplanung <an|aus>, /ki gespräche <an|aus> oder /ki modell <" + String.join("|", keys().toList()) + ">.");
        } else {
            AiModel.find(args[1]).ifPresentOrElse(chosen -> choose(sender, chosen),
                () -> tell(sender, "Das Modell " + args[1] + " kenne ich nicht. Zur Wahl stehen: " + String.join(", ", keys().toList()) + "."));
        }
        return true;
    }

    private void overview(CommandSender sender) {
        tell(sender, "Schlüssel: " + key.status());
        if (key.isUsable()) {
            sender.sendMessage(Component.text("  [Etwas fragen]", NamedTextColor.GREEN)
                .append(Component.text(" /ki frag <Text>, prüft auch, ob der Schlüssel funktioniert", NamedTextColor.GRAY))
                .clickEvent(ClickEvent.suggestCommand("/ki frag ")));
        }
        for (AiModel option : AiModel.values()) {
            boolean active = option == model;
            sender.sendMessage(Component.text((active ? "  ● " : "  ○ ") + option.key(), active ? NamedTextColor.GREEN : NamedTextColor.YELLOW)
                .append(Component.text(" (" + option.id() + "), " + option.note(), NamedTextColor.GRAY))
                .clickEvent(ClickEvent.suggestCommand("/ki modell " + option.key())));
        }
        talks(sender);
        note(sender, planner.status());
        note(sender, leader.status());
    }

    /** Gespräche mit Dorfbewohnern: an oder aus, Verbrauch von heute und ob gerade etwas klemmt. */
    private void talks(CommandSender sender) {
        boolean on = plugin.getConfig().getBoolean(TALKS_ON);
        AiBudget budget = talks.budget();
        AiBudget.Limits limits = budget.limits();
        sender.sendMessage(Component.text("  Gespräche mit Bewohnern: ", NamedTextColor.WHITE)
            .append(Component.text(on ? "an " : "aus ", on ? NamedTextColor.GREEN : NamedTextColor.RED))
            .append(Component.text(on ? "[Ausschalten]" : "[Einschalten]", NamedTextColor.YELLOW)
                .clickEvent(ClickEvent.runCommand("/ki gespräche " + (on ? "aus" : "an")))));
        String players = budget.players().entrySet().stream().sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed())
            .map(entry -> Objects.requireNonNullElse(Bukkit.getOfflinePlayer(entry.getKey()).getName(), "?") + " " + entry.getValue()
                + (entry.getValue() >= limits.perPlayer() ? " (Grenze)" : "")).collect(Collectors.joining(", "));
        note(sender, "Heute " + budget.answers() + " von " + limits.perServer() + " Antworten, " + AiChat.cents(budget.dollars()) + " von "
            + AiChat.cents(limits.dollars()) + (budget.dollars() >= limits.dollars() ? " (Grenze)" : "") + ". Je Spieler höchstens "
            + limits.perPlayer() + (players.isEmpty() ? "." : ": " + players + "."));
        if (!budget.refused().isEmpty()) {
            note(sender, "Verworfen und aus dem Buch beantwortet: " + budget.refused().entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(entry -> entry.getKey() + " " + entry.getValue()).collect(Collectors.joining(", ")) + ".");
        }
        String trouble = talks.health().describe(System.currentTimeMillis());
        if (trouble != null) {
            sender.sendMessage(Component.text("    " + trouble + " ", NamedTextColor.GRAY).append(on
                ? Component.text("[Jetzt wieder versuchen]", NamedTextColor.YELLOW).clickEvent(ClickEvent.runCommand("/ki gespräche an"))
                : Component.empty()));
        }
    }

    private static void note(CommandSender sender, String text) {
        sender.sendMessage(Component.text("    " + text, NamedTextColor.GRAY));
    }

    private void switchTalks(CommandSender sender, boolean on) {
        plugin.getConfig().set(TALKS_ON, on);
        plugin.saveConfig();
        talks.health().worked();
        tell(sender, !on ? "Bewohner antworten jetzt nur noch aus ihrem Antwortbuch." : key.isUsable()
            ? "Bewohner antworten wieder mit eigenen Worten."
            : "Eingeschaltet, aber es fehlt noch der Schlüssel: " + key.status() + ".");
    }

    private void choose(CommandSender sender, AiModel chosen) {
        try {
            Path temporary = file.resolveSibling(file.getFileName() + ".neu");
            Files.createDirectories(file.getParent());
            Files.writeString(temporary, chosen.key());
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            leader.reset();
            model = chosen;
            talks.health().worked();
            tell(sender, "Ab jetzt gilt " + chosen.key() + " (" + chosen.id() + "), auch nach einem Neustart.");
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Gewähltes Sprachmodell nicht gespeichert", e);
            tell(sender, "Das konnte nicht gespeichert werden, es bleibt bei " + model.key() + ".");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        Stream<String> options = args.length == 1 ? Stream.of("frag", "neu", "modell", "gespräche", "stadtplanung", "leitung")
            : args.length == 2 && args[0].equalsIgnoreCase("modell") ? keys()
            : args.length == 2 && (args[0].equalsIgnoreCase("gespräche") || args[0].equalsIgnoreCase("stadtplanung")
                || args[0].equalsIgnoreCase("leitung")) ? SWITCH.stream() : Stream.empty();
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(option -> option.startsWith(typed)).toList();
    }

    private static Stream<String> keys() {
        return Arrays.stream(AiModel.values()).map(AiModel::key);
    }

    static void tell(CommandSender sender, String text) {
        sender.sendMessage(Component.text("KI: ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE)));
    }
}
