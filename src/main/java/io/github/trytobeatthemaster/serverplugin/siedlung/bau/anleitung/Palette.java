package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Blocks;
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
 * @param snow   so viel vom Dach liegt unter Schnee, 0 bis 1. Nur auf den Bauten, die {@link Sheet#snow} rufen
 */
public record Palette(String wood, String accent, String stone, String cut, String fill, String cloth, double snow) {

    public static Palette of(Style style) {
        return switch (style) {
            case RAUREIFHAFEN -> new Palette("spruce", "dark_oak", "cobblestone", "cobblestone", "white_terracotta", "red", 0.55);
            case HOHENLICHT -> new Palette("spruce", "dark_oak", "stone_bricks", "stone_brick", "smooth_sandstone", "blue", 0.15);
            case NEUNFADEN -> new Palette("oak", "mangrove", "cobblestone", "cobblestone", "smooth_sandstone", "orange", 0);
            case KANALHAFEN -> new Palette("spruce", "mangrove", "bricks", "brick", "smooth_sandstone", "red", 0);
            case NACHSEND -> new Palette("spruce", "dark_oak", "mud_bricks", "mud_brick", "packed_mud", "light_gray", 0);
            case FUENFLICHT -> new Palette("spruce", "mangrove", "stone_bricks", "stone_brick", "calcite", "white", 0.3);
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

    /** Behauener Stein für Kanten und Muster. Von dieser Art gibt es auch Treppen und Stufen. */
    private String dressed() {
        return stone.equals("stone_bricks") ? "polished_andesite" : "stone_brick";
    }

    String ashlar() {
        return Blocks.full(dressed());
    }

    /** Pflaster für Plätze und Kais. Ziegel sähen dort aus wie Flicken. */
    String paving() {
        return stone.contains("stone") ? stone : "cobblestone";
    }

    String ashlarStairs(String up) {
        return dressed() + "_stairs[facing=" + up + ",half=bottom]";
    }

    /** Treppe aus dem Stein der Mauern. */
    String stoneStairs(String up, boolean top) {
        return cut + "_stairs[facing=" + up + ",half=" + (top ? "top" : "bottom") + "]";
    }

    String stoneSlab(boolean top) {
        return cut + "_slab[type=" + (top ? "top" : "bottom") + "]";
    }

    /** Immergrün für Kränze und Bäume. */
    String leaves() {
        return wood.equals("spruce") ? "spruce_leaves[persistent=true]" : "azalea_leaves[persistent=true]";
    }

    /** Eine Klappe. Offen steht sie senkrecht an der Seite, die facing gegenüberliegt. */
    String flap(String facing, boolean open) {
        return wood + "_trapdoor[facing=" + facing + ",half=" + (open ? "bottom" : "top") + ",open=" + open + "]";
    }

    String wool() {
        return cloth + "_wool";
    }

    String wall() {
        return cut + "_wall";
    }
}
