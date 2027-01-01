package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** Sprechblasen über Figuren. Jeder Spieler sieht nur wenige, damit es nicht nervt. */
public final class Bubbles {

    private static final int RANGE = 12;
    private static final int VISIBLE_TICKS = 60;
    /** Abstand zwischen Sprüchen, die ein Spieler nicht selbst ausgelöst hat. */
    private static final int AMBIENT_PAUSE = 20 * 20;
    private static final int ANSWER_PAUSE = 2 * 20;
    /** So nah steht jemand dabei und hört einer Unterhaltung auf jeden Fall zu, höchstens einer zugleich */
    private static final double BESIDE = 7;
    private static final int BESIDE_PAUSE = 5 * 20;

    private final Stage stage;
    private final Cooldowns<UUID> ambient = new Cooldowns<>();
    private final Cooldowns<UUID> answers = new Cooldowns<>();
    private final Cooldowns<UUID> beside = new Cooldowns<>();
    private final Map<Line, String> last = new HashMap<>();
    private final Map<UUID, TextDisplay> shown = new HashMap<>();

    Bubbles(Stage stage) {
        this.stage = stage;
    }

    /** Beiläufiger Spruch für alle in der Nähe, die länger keinen gehört haben. */
    void say(Entity speaker, Line line) {
        List<Player> listeners = audience(speaker);
        if (!listeners.isEmpty()) {
            show(speaker, Layer.EVERYDAY, null, pick(line), listeners);
        }
    }

    /** Antwort auf etwas, das der Spieler selbst getan hat. */
    void answer(Entity speaker, String name, Line line, Player player) {
        answer(speaker, name, pick(line), player);
    }

    void answer(Entity speaker, String name, String text, Player player) {
        if (stage.present(player) && answers.use(player.getUniqueId(), Stage.now(), ANSWER_PAUSE)) {
            show(speaker, Layer.EVERYDAY, name, text, List.of(player));
        }
    }

    /** Wichtige Ansage für alle in der Nähe, auch wenn sie gerade erst etwas gehört haben. */
    public void announce(Entity speaker, Layer layer, String name, String text) {
        announce(speaker, layer, name, text, readingTicks(text));
    }

    /** Bei gesprochenen Ansagen gibt die Aufnahme die Dauer vor. */
    public void announce(Entity speaker, Layer layer, String name, String text, int ticks) {
        Collection<Player> listeners = listeners(speaker);
        if (!listeners.isEmpty()) {
            show(speaker, layer, name, text, listeners, ticks);
        }
    }

    void announce(Entity speaker, Layer layer, String name, Line line) {
        announce(speaker, layer, name, pick(line));
    }

    /** Wer in der Nähe gerade offen für etwas Beiläufiges ist. Eine ganze Unterhaltung behält dieselben Zuhörer. */
    public List<Player> audience(Entity speaker) {
        int now = Stage.now();
        return listeners(speaker).stream().filter(player -> ambient.ready(player.getUniqueId(), now)).toList();
    }

    /** Wer eine Unterhaltung mitbekommt: alle, die offen dafür sind, und wer direkt danebensteht. */
    public List<Player> overhearing(Entity speaker) {
        int now = Stage.now();
        return listeners(speaker).stream().filter(player -> ambient.ready(player.getUniqueId(), now)
            || beside.ready(player.getUniqueId(), now) && player.getLocation().distance(speaker.getLocation()) <= BESIDE).toList();
    }

    /** So lange braucht man zum Lesen, so lange ist eine Blase zu sehen. */
    public static int readingTicks(String text) {
        return Math.clamp(20 + text.length() * 2, VISIBLE_TICKS, 200);
    }

    /** Eigener Text, nur für diese Zuhörer. */
    public void speak(Entity speaker, Layer layer, String name, String text, Collection<Player> audience) {
        List<Player> present = audience.stream().filter(player -> player.isValid() && player.getWorld() == speaker.getWorld())
            .toList();
        if (!present.isEmpty()) {
            show(speaker, layer, name, text, present);
        }
    }

    boolean quiet(Player player) {
        return ambient.ready(player.getUniqueId(), Stage.now());
    }

    private Collection<Player> listeners(Entity speaker) {
        return stage.playersNear(speaker.getLocation(), RANGE);
    }

    private String pick(Line line) {
        String text = line.pick(last.get(line), ThreadLocalRandom.current());
        last.put(line, text);
        return text;
    }

    private void show(Entity speaker, Layer layer, String name, String text, Collection<Player> players) {
        show(speaker, layer, name, text, players, readingTicks(text));
    }

    private void show(Entity speaker, Layer layer, String name, String text, Collection<Player> players, int ticks) {
        if (!stage.settings.bubbles() || !speaker.isValid()) {
            return;
        }
        Component content = layer.text(text);
        if (name != null) {
            content = layer.title(name).appendNewline().append(content);
        }
        TextDisplay bubble = overhead(speaker, content, 0.45f, ticks);
        bubble.setVisibleByDefault(false);
        int now = Stage.now();
        for (Player player : players) {
            player.showEntity(stage.plugin, bubble);
            ambient.block(player.getUniqueId(), now, AMBIENT_PAUSE);
            beside.block(player.getUniqueId(), now, BESIDE_PAUSE);
        }
        TextDisplay before = shown.put(speaker.getUniqueId(), bubble);
        if (before != null) {
            before.remove();
        }
        Bukkit.getScheduler().runTaskLater(stage.plugin, () -> shown.remove(speaker.getUniqueId(), bubble), ticks);
    }

    /** Ausrufezeichen, für alle sichtbar. */
    void alert(Entity speaker, int ticks) {
        overhead(speaker, Component.text("❗", NamedTextColor.RED), 0.9f, ticks);
    }

    private TextDisplay overhead(Entity speaker, Component text, float height, int ticks) {
        TextDisplay display = stage.helper(speaker.getLocation(), TextDisplay.class, bubble -> {
            bubble.text(text);
            bubble.setBillboard(Display.Billboard.CENTER);
            bubble.setBackgroundColor(Color.fromARGB(170, 16, 24, 40));
            bubble.setLineWidth(170);
            bubble.setViewRange(0.25f);
            bubble.setTransformation(new Transformation(new Vector3f(0, height, 0), new AxisAngle4f(),
                new Vector3f(0.9f), new AxisAngle4f()));
        });
        speaker.addPassenger(display);
        Bukkit.getScheduler().runTaskLater(stage.plugin, display::remove, ticks);
        return display;
    }

    void prune() {
        int now = Stage.now();
        ambient.prune(now);
        answers.prune(now);
        beside.prune(now);
    }
}
