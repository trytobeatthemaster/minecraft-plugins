package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Style;

/**
 * Baustoffe eines Orts, passend zu seinen Häusern.
 *
 * @param wood   Holzart für Bretter, Treppen, Zäune und Stämme
 * @param accent zweite Holzart, für Dächer und Türen
 * @param stone  Mauerwerk als voller Block
 * @param cut    dasselbe als Art mit Treppen, Stufen und Mauern
 * @param fill   Füllung im Fachwerk
 * @param cloth  Farbe für Stoffe, dazu kommt immer Weiß
 */
public record Palette(String wood, String accent, String stone, String cut, String fill, String cloth) {

    public static Palette of(Style style) {
        return switch (style) {
            case RAUREIFHAFEN -> new Palette("spruce", "dark_oak", "cobblestone", "cobblestone", "white_terracotta", "red");
            case HOHENLICHT -> new Palette("spruce", "dark_oak", "stone_bricks", "stone_brick", "smooth_sandstone", "blue");
            case NEUNFADEN -> new Palette("oak", "mangrove", "cobblestone", "cobblestone", "smooth_sandstone", "orange");
            case KANALHAFEN -> new Palette("spruce", "mangrove", "bricks", "brick", "smooth_sandstone", "red");
            case NACHSEND -> new Palette("spruce", "dark_oak", "mud_bricks", "mud_brick", "packed_mud", "light_gray");
            case FUENFLICHT -> new Palette("spruce", "mangrove", "stone_bricks", "stone_brick", "calcite", "white");
        };
    }

    String planks() {
        return wood + "_planks";
    }

    String log(String axis) {
        return wood + "_log[axis=" + axis + "]";
    }

    String beam(String axis) {
        return "stripped_" + wood + "_log[axis=" + axis + "]";
    }

    String fence() {
        return wood + "_fence";
    }

    String slab(boolean top) {
        return wood + "_slab[type=" + (top ? "top" : "bottom") + "]";
    }

    String roofSlab(boolean top) {
        return accent + "_slab[type=" + (top ? "top" : "bottom") + "]";
    }

    /** @param up die hohe Seite, etwa "north" */
    String stairs(String up) {
        return wood + "_stairs[facing=" + up + ",half=bottom]";
    }

    String roof(String up) {
        return accent + "_stairs[facing=" + up + ",half=bottom]";
    }

    String wool() {
        return cloth + "_wool";
    }

    String wall() {
        return cut + "_wall";
    }
}
