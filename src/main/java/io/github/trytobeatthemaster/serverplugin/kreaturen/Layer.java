package io.github.trytobeatthemaster.serverplugin.kreaturen;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

/**
 * Zu welcher Ebene ein Text gehört. Spieler sollen auf einen Blick sehen, ob gerade die Geschichte weitergeht
 * oder nur jemand plaudert. Der Rang entspricht der Reihenfolge: Niedrigere Ebenen unterbrechen höhere nie.
 */
public enum Layer {
    /** Kapitel und ihre Figuren */
    STORY("❄ ", 0xFFAA00, 0xFFAA00),
    /** Mehrstufige Vorhaben für mehrere, etwa das Lichterfest */
    EVENT("✦ ", 0x55FFFF, 0x55FFFF),
    /** Was Bewohner so reden und tun */
    EVERYDAY("", 0xAAAAAA, 0xFFFFFF);

    private final String mark;
    private final int nameColor;
    private final int textColor;

    Layer(String mark, int nameColor, int textColor) {
        this.mark = mark;
        this.nameColor = nameColor;
        this.textColor = textColor;
    }

    /** Name einer Figur oder Titel, mit dem Zeichen der Ebene. */
    public Component title(String name) {
        return Component.text(mark + name, TextColor.color(nameColor));
    }

    public Component text(String text) {
        return Component.text(text, TextColor.color(textColor));
    }

    /** Zeile für den Chat, mit Zeichen, aber ohne Namen. */
    public Component line(String text) {
        return Component.text(mark, TextColor.color(nameColor)).append(text(text));
    }
}
