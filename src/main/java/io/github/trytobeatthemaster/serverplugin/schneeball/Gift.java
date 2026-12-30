package io.github.trytobeatthemaster.serverplugin.schneeball;

import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

/** Was in einem Geschenk stecken kann. */
enum Gift {
    DREIFACHWURF("Dreifachwurf", "10 Sekunden lang drei Bälle pro Wurf", NamedTextColor.AQUA),
    LAWINE("Lawinenball", "Deine nächsten 3 Bälle treffen alle im Umkreis", NamedTextColor.WHITE),
    RENTIER("Rentier-Power", "8 Sekunden schneller und höher", NamedTextColor.GOLD),
    SPIEGEL("Eisspiegel", "Der nächste Treffer fliegt zum Werfer zurück", NamedTextColor.LIGHT_PURPLE),
    KOHLE("Kohle vom Grinch", "Deine Schneebälle sind weg und du bist kurz langsam!", NamedTextColor.DARK_GRAY);

    final String title;
    final String description;
    final TextColor color;

    Gift(String title, String description, TextColor color) {
        this.title = title;
        this.description = description;
        this.color = color;
    }
}
