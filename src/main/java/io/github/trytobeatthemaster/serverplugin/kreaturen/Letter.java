package io.github.trytobeatthemaster.serverplugin.kreaturen;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;

/** Drohbrief über der Glocke. Bringt der Bote ihn nicht rechtzeitig, flattert er von allein herbei. */
final class Letter extends EventPart {

    private static final int LATEST = 20;

    private ItemDisplay paper;
    private TextDisplay text;

    Letter(Stage stage, GroupEvent event) {
        super(stage, event);
    }

    @Override
    void second(int seconds) {
        if (seconds >= LATEST) {
            deliver();
        }
    }

    void deliver() {
        if (paper != null) {
            return;
        }
        Location spot = event.center().clone().add(0, 1.7, 0);
        paper = stage.helper(spot, ItemDisplay.class, display -> {
            display.setItemStack(new ItemStack(Material.PAPER));
            display.setBillboard(Display.Billboard.VERTICAL);
        });
        text = stage.helper(spot.clone().add(0, 0.6, 0), TextDisplay.class, display -> {
            display.text(Component.text("Wir kommen, sobald ihr läutet. Bitte aufräumen.", NamedTextColor.WHITE).appendNewline()
                .append(Component.text("gez. Hauptmann Griesgram, Frostbande", NamedTextColor.GRAY)).appendNewline()
                .append(Component.text("Läutet die Glocke, wenn ihr euch traut.", NamedTextColor.AQUA)));
            display.setBillboard(Display.Billboard.CENTER);
            display.setBackgroundColor(Color.fromARGB(190, 40, 20, 20));
            display.setLineWidth(260);
        });
        Stage.sound(spot, Sound.ITEM_BOOK_PAGE_TURN, 0.6f, 0.8f);
    }

    @Override
    void stop(boolean finished) {
        if (paper != null) {
            paper.remove();
            text.remove();
        }
    }
}
