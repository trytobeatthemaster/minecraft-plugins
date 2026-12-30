package io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt;

import io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt.Blueprint.Pos;
import java.util.Map;

/** Was es an welcher Bude gibt und was dort auf Tresen (z = 2) und Regal (z = -1) steht. */
enum Goods {

    GLUEHWEIN("Glühwein", "Glühwein-Stand", "Vorsicht, heiß!", Map.of(
        new Pos(-2, 2, 2), "red_candle[candles=3,lit=true]",
        new Pos(-1, 2, 2), "water_cauldron[level=3]",
        new Pos(1, 2, 2), "potted_red_tulip",
        new Pos(2, 2, 2), "brewing_stand[has_bottle_0=true,has_bottle_1=true,has_bottle_2=true]",
        new Pos(-2, 2, -1), "barrel[facing=south]",
        new Pos(-1, 2, -1), "barrel[facing=south]",
        new Pos(1, 2, -1), "barrel[facing=south]",
        new Pos(2, 2, -1), "barrel[facing=south]")),
    BRATWURST("Bratwurst", "Bratwurst-Bude", "Frisch vom Grill!", Map.of(
        new Pos(-2, 2, 2), "campfire[lit=true]",
        new Pos(-1, 2, 2), "campfire[lit=true]",
        new Pos(1, 2, 2), "red_candle[candles=2,lit=true]",
        new Pos(2, 2, 2), "potted_fern",
        new Pos(-2, 2, -1), "smoker[facing=south,lit=true]",
        new Pos(-1, 2, -1), "smoker[facing=south,lit=true]",
        new Pos(1, 2, -1), "hay_block",
        new Pos(2, 2, -1), "barrel[facing=south]")),
    LEBKUCHEN("Lebkuchen", "Lebkuchen-Bäckerei", "Mit ganz viel Liebe gebacken!", Map.of(
        new Pos(-2, 2, 2), "cake",
        new Pos(-1, 2, 2), "candle_cake[lit=true]",
        new Pos(1, 2, 2), "cake[bites=2]",
        new Pos(2, 2, 2), "white_candle[candles=4,lit=true]",
        new Pos(-2, 2, -1), "furnace[facing=south,lit=true]",
        new Pos(-1, 2, -1), "brown_wool",
        new Pos(1, 2, -1), "chiseled_bookshelf[facing=south]",
        new Pos(2, 2, -1), "furnace[facing=south,lit=true]")),
    KAKAO("Heiße Schokolade", "Kakao-Hütte", "Mit extra Sahne!", Map.of(
        new Pos(-2, 2, 2), "potted_white_tulip",
        new Pos(-1, 2, 2), "brown_candle[candles=3,lit=true]",
        new Pos(1, 2, 2), "powder_snow_cauldron[level=3]",
        new Pos(2, 2, 2), "potted_red_tulip",
        new Pos(-2, 2, -1), "barrel[facing=south]",
        new Pos(-1, 2, -1), "brown_terracotta",
        new Pos(1, 2, -1), "brown_terracotta",
        new Pos(2, 2, -1), "barrel[facing=south]")),
    MANDELN("Gebrannte Mandeln", "Mandel-Stand", "Riechst du das auch?", Map.of(
        new Pos(-2, 2, 2), "orange_candle[candles=4,lit=true]",
        new Pos(-1, 2, 2), "decorated_pot",
        new Pos(1, 2, 2), "decorated_pot",
        new Pos(2, 2, 2), "potted_orange_tulip",
        new Pos(-2, 2, -1), "blast_furnace[facing=south,lit=true]",
        new Pos(-1, 2, -1), "barrel[facing=up]",
        new Pos(1, 2, -1), "barrel[facing=up]",
        new Pos(2, 2, -1), "blast_furnace[facing=south,lit=true]")),
    CREPES("Crêpes", "Crêpes-Wagen", "Zimt und Zucker oder Schoko?", Map.of(
        new Pos(-2, 2, 2), "heavy_weighted_pressure_plate",
        new Pos(-1, 2, 2), "yellow_candle[candles=3,lit=true]",
        new Pos(1, 2, 2), "heavy_weighted_pressure_plate",
        new Pos(2, 2, 2), "potted_dandelion",
        new Pos(-2, 2, -1), "smoker[facing=south,lit=true]",
        new Pos(-1, 2, -1), "honeycomb_block",
        new Pos(1, 2, -1), "barrel[facing=south]",
        new Pos(2, 2, -1), "smoker[facing=south,lit=true]")),
    KERZEN("Kerzen & Kugeln", "Kerzen-Werkstatt", "Alles von Hand gemacht!", Map.of(
        new Pos(-2, 2, 2), "red_candle[candles=4,lit=true]",
        new Pos(-1, 2, 2), "lime_candle[candles=3,lit=true]",
        new Pos(1, 2, 2), "yellow_candle[candles=4,lit=true]",
        new Pos(2, 2, 2), "light_blue_candle[candles=2,lit=true]",
        new Pos(-2, 2, -1), "red_stained_glass",
        new Pos(-1, 2, -1), "gold_block",
        new Pos(1, 2, -1), "blue_stained_glass",
        new Pos(2, 2, -1), "honeycomb_block")),
    WUNDERTUETE("Wundertüten", "Spielzeug-Laden", "Was da wohl drin ist?", Map.of(
        new Pos(-2, 2, 2), "red_wool",
        new Pos(-1, 2, 2), "lime_carpet",
        new Pos(1, 2, 2), "magenta_carpet",
        new Pos(2, 2, 2), "light_blue_wool",
        new Pos(-2, 2, -1), "note_block",
        new Pos(-1, 2, -1), "yellow_wool",
        new Pos(1, 2, -1), "magenta_wool",
        new Pos(2, 2, -1), "chiseled_bookshelf[facing=south]"));

    private final String title;
    private final String stallName;
    private final String call;
    private final Map<Pos, String> display;

    Goods(String title, String stallName, String call, Map<Pos, String> display) {
        this.title = title;
        this.stallName = stallName;
        this.call = call;
        this.display = display;
    }

    String title() {
        return title;
    }

    String stallName() {
        return stallName;
    }

    /** Was der Verkäufer beim Bedienen sagt. */
    String call() {
        return call;
    }

    Map<Pos, String> display() {
        return display;
    }
}
