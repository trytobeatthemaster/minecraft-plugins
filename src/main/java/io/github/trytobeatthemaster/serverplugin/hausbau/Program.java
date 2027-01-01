package io.github.trytobeatthemaster.serverplugin.hausbau;

import static io.github.trytobeatthemaster.serverplugin.hausbau.Furniture.middle;
import static io.github.trytobeatthemaster.serverplugin.hausbau.Furniture.wall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Welche Möbel in welchen Raum gehören: das Nötige zuerst, danach füllt sich der Raum mit dem, was dazu passt. */
final class Program {

    // Wohnen
    private static final Furniture BED = wall("{c}_bed[facing={b},part=head] | @{c}_bed[facing={b},part=foot]");
    private static final Furniture BED_TABLE = wall("{c}_bed[facing={b},part=head] $barrel[facing=up]/candle[candles=2,lit=true]"
        + " | @{c}_bed[facing={b},part=foot] -");
    private static final Furniture TWIN_BEDS = wall("{c}_bed[facing={b},part=head] barrel[facing=up]/lantern {c}_bed[facing={b},part=head]"
        + " | @{c}_bed[facing={b},part=foot] - @{c}_bed[facing={b},part=foot]");
    private static final Furniture WARDROBE = wall("$barrel[facing={f}]/barrel[facing={f}] $barrel[facing={f}]/barrel[facing={f}]");
    private static final Furniture CHEST = wall("$barrel[facing=up]");
    private static final Furniture BOOKS = wall("bookshelf/bookshelf bookshelf/bookshelf");
    private static final Furniture BOOK = wall("bookshelf/bookshelf");
    private static final Furniture DESK = wall("bookshelf/candle[candles=1,lit=true] {w}_slab[type=top] | - {w}_stairs[facing={f}]");
    private static final Furniture KITCHEN = wall("$barrel[facing=up] *smoker[facing={f},lit=false]/{w}_slab[type=bottom] *crafting_table/{w}_shelf[facing={f}]");
    private static final Furniture STOVE = wall("*crafting_table/{w}_shelf[facing={f}] *smoker[facing={f},lit=false]");
    private static final Furniture NOOK = wall("{w}_stairs[facing={l}] {w}_slab[type=top]/candle[candles=3,lit=true] {w}_stairs[facing={r}]");
    private static final Furniture BENCH = wall("{w}_stairs[facing={b}] {w}_stairs[facing={b}] {w}_stairs[facing={b}]");
    private static final Furniture PLANT = wall("{w}_planks/potted_spruce_sapling");
    private static final Furniture FLAG = wall("_/{c}_wall_banner[facing={f}]");
    private static final Furniture TABLE = middle("- {w}_stairs[facing={b}] - | {w}_stairs[facing={l}] {w}_slab[type=top]/candle[candles=3,lit=true]"
        + " {w}_stairs[facing={r}] | - {w}_stairs[facing={f}] -");
    private static final Furniture LONG_TABLE = middle("{w}_stairs[facing={b}] {w}_stairs[facing={b}] {w}_stairs[facing={b}]"
        + " | {w}_slab[type=top] {w}_slab[type=top]/candle[candles=3,lit=true] {w}_slab[type=top]"
        + " | {w}_stairs[facing={f}] {w}_stairs[facing={f}] {w}_stairs[facing={f}]");
    private static final Furniture COUNCIL = middle("{w}_stairs[facing={b}] {w}_stairs[facing={b}] {w}_stairs[facing={b}] {w}_stairs[facing={b}] {w}_stairs[facing={b}]"
        + " | {w}_slab[type=top] {w}_slab[type=top]/candle[candles=3,lit=true] {w}_slab[type=top] {w}_slab[type=top]/candle[candles=3,lit=true] {w}_slab[type=top]"
        + " | {w}_stairs[facing={f}] {w}_stairs[facing={f}] {w}_stairs[facing={f}] {w}_stairs[facing={f}] {w}_stairs[facing={f}]");

    // Verkaufen und Ausschenken
    private static final Furniture COUNTER = wall("$barrel[facing={f}]/{w}_shelf[facing={f}] bookshelf/{w}_shelf[facing={f}] $barrel[facing={f}]/{w}_shelf[facing={f}]"
        + " | . . . | - {w}_slab[type=top]/candle[candles=2,lit=true] {w}_slab[type=top]");
    private static final Furniture BAR = wall("$barrel[facing={f}]/barrel[facing={f}] $barrel[facing={f}]/barrel[facing={f}] $barrel[facing={f}]/barrel[facing={f}] $barrel[facing={f}]/{w}_shelf[facing={f}]"
        + " | . . . . | - {w}_slab[type=top] {w}_slab[type=top]/candle[candles=3,lit=true] {w}_slab[type=top]");
    private static final Furniture GOODS = wall("white_wool/{c}_carpet {c}_wool/white_wool hay_block");
    private static final Furniture MAPS = wall("*cartography_table {w}_slab[type=top]/candle[candles=2,lit=true]");

    // Handwerk
    private static final Furniture WORKBENCH = wall("*crafting_table *fletching_table/{w}_shelf[facing={f}] {w}_slab[type=top]");
    private static final Furniture LOOM = wall("*loom[facing={f}] white_wool/{c}_wool");
    private static final Furniture TIMBER = wall("{w}_log[axis={x}]/{w}_log[axis={x}] {w}_log[axis={x}]/{w}_slab[type=bottom] {w}_log[axis={x}]");
    private static final Furniture STONECUTTER = wall("*stonecutter[facing={f}] stone_bricks");
    private static final Furniture FORGE = wall("bricks/bricks/bricks *blast_furnace[facing={f},lit=true]/bricks/bricks bricks/bricks/bricks");
    private static final Furniture SMITHING = wall("*smithing_table *grindstone[face=floor,facing={f}]");
    private static final Furniture ANVIL_BLOCK = middle("smithing_table {w}_log[axis=y]");
    private static final Furniture OVEN = wall("mud_bricks/mud_bricks/mud_bricks *smoker[facing={f},lit=true]/mud_bricks/mud_bricks *smoker[facing={f},lit=true]/mud_bricks/mud_bricks mud_bricks/mud_bricks/mud_bricks");
    private static final Furniture SMALL_OVEN = wall("mud_bricks/mud_bricks/mud_bricks *smoker[facing={f},lit=true]/mud_bricks/mud_bricks");
    private static final Furniture DOUGH = middle("{w}_slab[type=top] *crafting_table {w}_slab[type=top]");
    private static final Furniture FLOUR = wall("white_wool/white_wool/white_carpet white_wool/white_carpet hay_block[axis=y]");

    // Lagern
    private static final Furniture RACK = wall("$barrel[facing={f}]/barrel[facing={f}]/barrel[facing={f}] $barrel[facing={f}]/barrel[facing={f}]/barrel[facing={f}] $barrel[facing={f}]/barrel[facing={f}]");
    private static final Furniture SACKS = wall("light_gray_wool/light_gray_wool/brown_carpet light_gray_wool/brown_carpet");
    private static final Furniture CRATES = middle("$barrel[facing=up]/barrel[facing=up] {w}_planks/{w}_slab[type=bottom] | {w}_planks light_gray_wool/brown_carpet");
    private static final Furniture BALES = wall("hay_block[axis=y]/hay_block[axis={x}] hay_block[axis={x}]");
    private static final Furniture WOOD = wall("{w}_log[axis={x}]/{w}_log[axis={x}]");

    // Hinterzimmer
    private static final Furniture SIDEBOARD = wall("{w}_planks/candle[candles=3,lit=true] {w}_planks/flower_pot bookshelf/{w}_slab[type=bottom]");

    // Rat und Andacht
    private static final Furniture LECTERN = wall("*lectern[facing={f}]");
    private static final Furniture ALTAR = wall("{w}_slab[type=top]/candle[candles=4,lit=true] *lectern[facing={f}] {w}_slab[type=top]/candle[candles=4,lit=true]");

    private Program() {
    }

    /** Das Nötige für diesen Raum, in der Reihenfolge, in der es Platz bekommt. */
    static List<Furniture> of(Purpose purpose, Room room, int wealth, boolean sleep) {
        List<Furniture> list = new ArrayList<>();
        int size = room.size();
        boolean rich = wealth > 2;
        switch (room.role) {
            case STUBE -> {
                switch (purpose) {
                    case WOHNHAUS, TURMHAUS -> list.addAll(List.of(size > 24 ? KITCHEN : STOVE, size > 40 ? LONG_TABLE : NOOK, rich ? BOOKS : CHEST));
                    case LADEN -> list.addAll(List.of(COUNTER, MAPS, GOODS, STOVE));
                    case WERKSTATT -> list.addAll(List.of(WORKBENCH, LOOM, TIMBER, STONECUTTER));
                    case SCHMIEDE -> list.addAll(List.of(FORGE, SMITHING, ANVIL_BLOCK, CHEST, WOOD));
                    case BAECKEREI -> list.addAll(List.of(size > 30 ? OVEN : SMALL_OVEN, DOUGH, FLOUR, COUNTER));
                    case GASTHAUS -> list.addAll(List.of(BAR, STOVE, size > 60 ? LONG_TABLE : TABLE, TABLE, NOOK, TABLE, NOOK));
                    case LAGER -> list.addAll(List.of(RACK, MAPS, CRATES, SACKS, CRATES, RACK));
                    case HAFENHAUS -> list.addAll(List.of(MAPS, RACK, NOOK, SACKS, CRATES));
                    case RATHAUS -> list.addAll(List.of(LECTERN, size > 70 ? COUNCIL : LONG_TABLE, BOOKS, FLAG, FLAG, BENCH, BOOKS));
                    case KAPELLE -> list.add(FLAG);
                }
                if (sleep && (!purpose.isHall() || purpose == Purpose.GASTHAUS) && purpose != Purpose.LAGER) {
                    list.add(1, size > 40 ? BED_TABLE : BED);
                }
            }
            case KAMMER -> {
                switch (purpose) {
                    case SCHMIEDE, WERKSTATT, LADEN, BAECKEREI -> list.addAll(List.of(RACK, SACKS, CHEST));
                    default -> list.addAll(List.of(BED_TABLE, WARDROBE, DESK));
                }
                if (sleep && purpose != Purpose.LAGER) {
                    list.addFirst(BED);
                }
            }
            case OBEN -> {
                if (purpose == Purpose.LAGER) {
                    list.addAll(List.of(RACK, BALES, CRATES, SACKS, SACKS, CRATES));
                } else if (purpose == Purpose.RATHAUS) {
                    list.addAll(List.of(DESK, BOOKS, MAPS, DESK, BOOKS, TABLE));
                } else {
                    list.add(size > 20 ? TWIN_BEDS : BED_TABLE);
                    list.add(WARDROBE);
                    if (purpose == Purpose.GASTHAUS) {
                        Collections.addAll(list, BED_TABLE, BED_TABLE, CHEST, BED);
                    } else {
                        Collections.addAll(list, size > 34 ? BED_TABLE : CHEST, rich ? DESK : NOOK);
                    }
                }
            }
            case FLUEGEL -> {
                switch (purpose) {
                    case LAGER, HAFENHAUS -> list.addAll(List.of(RACK, SACKS, CRATES));
                    case SCHMIEDE, WERKSTATT -> list.addAll(List.of(TIMBER, WORKBENCH, RACK));
                    case BAECKEREI -> list.addAll(List.of(FLOUR, RACK, NOOK));
                    case GASTHAUS -> list.addAll(List.of(TABLE, NOOK, BENCH));
                    case RATHAUS, KAPELLE -> list.addAll(List.of(DESK, BOOKS, WARDROBE));
                    default -> list.addAll(List.of(BED_TABLE, WARDROBE, DESK, BED));
                }
                if (sleep && purpose == Purpose.GASTHAUS) {
                    list.addAll(0, List.of(BED_TABLE, BED_TABLE, WARDROBE));
                } else if (sleep && !purpose.isHall() && purpose != Purpose.LAGER) {
                    list.addFirst(BED);
                }
            }
            case ANBAU -> list.addAll(purpose.isHall() ? List.of(RACK, CHEST) : List.of(WOOD, SACKS, CHEST));
            case KELLER -> list.addAll(List.of(RACK, SACKS, RACK, WOOD, CRATES));
            // Nichts, woran jemand arbeitet, schläft oder etwas lagert, sonst zieht hier ein Bewohner ein
            case HINTERZIMMER -> list.addAll(List.of(SIDEBOARD, BENCH, PLANT));
            case TURM -> {
            }
        }
        return list;
    }

    /** Womit ein noch leerer Raum weiter gefüllt wird. */
    static List<Furniture> fillers(Purpose purpose, Room room, int wealth) {
        return switch (room.role) {
            case KELLER, ANBAU -> List.of(CHEST, WOOD, SACKS, BALES);
            case STUBE -> switch (purpose) {
                case LAGER, HAFENHAUS -> List.of(CRATES, SACKS, RACK, BALES);
                case SCHMIEDE, WERKSTATT -> List.of(CHEST, WOOD, TIMBER);
                case BAECKEREI, LADEN -> List.of(CHEST, GOODS, PLANT, NOOK);
                case KAPELLE -> List.of(FLAG, PLANT);
                default -> wealth > 2 ? List.of(BOOK, NOOK, PLANT, FLAG, BENCH) : List.of(CHEST, BENCH, WOOD);
            };
            case TURM, HINTERZIMMER -> List.of();
            default -> purpose == Purpose.LAGER ? List.of(CRATES, SACKS, BALES)
                : wealth > 2 ? List.of(PLANT, BOOK, BENCH, FLAG) : List.of(CHEST, BENCH);
        };
    }

    static Furniture altar() {
        return ALTAR;
    }

    static Furniture lamp() {
        return wall("$barrel[facing=up]/lantern");
    }
}
