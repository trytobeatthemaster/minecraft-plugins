package io.github.trytobeatthemaster.serverplugin.siedlung;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Etwas zum Ansehen und Anklicken, das kein Block ist: Lager, Aushang, Pflöcke. Nichts davon wird gespeichert, lässt sich abbauen oder
 * ausräumen, und kein Spieler verliert dafür einen Block.
 */
public final class Props {

    private final NamespacedKey key;
    private final List<Entity> parts = new ArrayList<>();
    private String looks = "";

    /** @param key Markierung, daran erkennt man die Teile */
    public Props(NamespacedKey key) {
        this.key = key;
    }

    /**
     * Baut neu auf, wenn sich etwas geändert hat oder Teile fehlen, etwa weil der Chunk weg war.
     *
     * @param looks alles, wovon das Aussehen abhängt
     */
    public void show(String looks, Runnable build) {
        if (looks.equals(this.looks) && !parts.isEmpty() && parts.stream().allMatch(Entity::isValid)) {
            return;
        }
        clear();
        this.looks = looks;
        build.run();
    }

    public void clear() {
        parts.forEach(Entity::remove);
        parts.clear();
        looks = "";
    }

    public boolean has(Entity entity) {
        return parts.contains(entity);
    }

    public Collection<Entity> parts() {
        return List.copyOf(parts);
    }

    /** @param corner kleinste Ecke */
    public void block(Location corner, BlockData block, double width, double height, double depth) {
        parts.add(corner.getWorld().spawn(corner, BlockDisplay.class, display -> {
            prepare(display);
            display.setBlock(block);
            display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f((float) width, (float) height, (float) depth), new AxisAngle4f()));
        }));
    }

    public void text(Location spot, Component text, double size) {
        parts.add(spot.getWorld().spawn(spot, TextDisplay.class, display -> {
            prepare(display);
            display.text(text);
            display.setBillboard(Display.Billboard.VERTICAL);
            display.setBackgroundColor(Color.fromARGB(110, 20, 20, 30));
            display.setLineWidth(180);
            display.setViewRange(0.3f);
            display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f((float) size),
                new AxisAngle4f()));
        }));
    }

    /** Fläche zum Anklicken. */
    public Entity button(Location foot, double width, double height) {
        Interaction button = foot.getWorld().spawn(foot, Interaction.class, interaction -> {
            mark(interaction);
            interaction.setInteractionWidth((float) width);
            interaction.setInteractionHeight((float) height);
            interaction.setResponsive(true);
        });
        parts.add(button);
        return button;
    }

    private void prepare(Display display) {
        mark(display);
        display.setViewRange(0.6f);
    }

    private void mark(Entity entity) {
        entity.setPersistent(false);
        entity.getPersistentDataContainer().set(key, PersistentDataType.BOOLEAN, true);
    }
}
