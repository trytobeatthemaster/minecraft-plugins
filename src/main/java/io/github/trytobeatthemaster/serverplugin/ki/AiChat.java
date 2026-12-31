package io.github.trytobeatthemaster.serverplugin.ki;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Einfacher Chat mit dem Sprachmodell für Admins, vor allem um den Schlüssel zu testen. Nur im Haupt-Thread. */
final class AiChat {

    private static final int REMEMBERED_TURNS = 8;
    private static final int MAX_QUESTION = 2000;
    private static final UUID CONSOLE = new UUID(0, 0);
    private static final String INSTRUCTIONS = """
        Du chattest mit einem Admin eines privaten Minecraft-Servers mit Weihnachtsthema, auf dem ein paar Freunde \
        spielen. Deine Antwort erscheint im Minecraft-Chat: höchstens fünf kurze Sätze, einfacher Text ohne Markdown. \
        Antworte in der Sprache der Frage. Du kannst die Welt nicht sehen und nichts darin tun, du hast nur diesen Text.""";

    private final JavaPlugin plugin;
    private final AiKey key;
    private final Supplier<AiModel> model;
    private final Map<UUID, Deque<AiClient.Turn>> conversations = new HashMap<>();
    private final Set<UUID> waiting = new HashSet<>();
    private AiClient client;

    AiChat(JavaPlugin plugin, AiKey key, Supplier<AiModel> model) {
        this.plugin = plugin;
        this.key = key;
        this.model = model;
    }

    void ask(CommandSender sender, String question) {
        if (!key.isUsable()) {
            AiModule.tell(sender, "Das geht noch nicht: " + key.status() + ".");
            return;
        }
        if (question.length() > MAX_QUESTION) {
            AiModule.tell(sender, "Die Frage ist zu lang, höchstens " + MAX_QUESTION + " Zeichen.");
            return;
        }
        UUID id = id(sender);
        if (!waiting.add(id)) {
            AiModule.tell(sender, "Ich denke noch über deine letzte Frage nach.");
            return;
        }
        if (client == null) {
            client = new AiClient(key.value().orElseThrow());
        }
        AiClient current = client;
        AiModel chosen = model.get();
        Deque<AiClient.Turn> conversation = conversations.computeIfAbsent(id, unused -> new ArrayDeque<>());
        List<AiClient.Turn> earlier = List.copyOf(conversation);
        sender.sendMessage(Component.text("Du: ", NamedTextColor.GRAY).append(Component.text(question, NamedTextColor.GRAY)));
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            AiClient.Answer answer = null;
            String problem = null;
            try {
                answer = current.ask(chosen, INSTRUCTIONS, earlier, question);
            } catch (AiClient.Failure e) {
                problem = e.getMessage();
            }
            AiClient.Answer result = answer;
            String failure = problem;
            if (plugin.isEnabled()) {
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    waiting.remove(id);
                    if (result == null) {
                        plugin.getLogger().warning("Sprachmodell: " + failure);
                        AiModule.tell(sender, failure);
                        return;
                    }
                    conversation.addLast(new AiClient.Turn(question, result.text()));
                    if (conversation.size() > REMEMBERED_TURNS) {
                        conversation.removeFirst();
                    }
                    AiModule.tell(sender, result.text());
                    sender.sendMessage(Component.text("  " + result.model() + ", " + cents(result.cost()),
                        NamedTextColor.DARK_GRAY));
                });
            }
        });
    }

    void forget(CommandSender sender) {
        // Eine laufende Antwort hängt noch am alten Gespräch und landet nicht im neuen
        conversations.remove(id(sender));
        AiModule.tell(sender, "Neues Gespräch, das alte ist vergessen.");
    }

    void close() {
        if (client != null) {
            client.close();
        }
    }

    /** Preise sind in Dollar, einzelne Fragen kosten oft nur Bruchteile eines Cents. */
    static String cents(double dollars) {
        double cents = dollars * 100;
        return cents < 0.01 ? "unter 0,01 US-Cent" : String.format(Locale.GERMANY, "%.2f US-Cent", cents);
    }

    private static UUID id(CommandSender sender) {
        return sender instanceof Player player ? player.getUniqueId() : CONSOLE;
    }
}
