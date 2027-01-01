package io.github.trytobeatthemaster.serverplugin.hausbau;

import static io.github.trytobeatthemaster.serverplugin.hausbau.Furniture.middle;
import static io.github.trytobeatthemaster.serverplugin.hausbau.Furniture.wall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Was in einem Garten steht, geschrieben wie {@link Furniture Möbel}. Wandstücke lehnen am Zaun. Dazu kommen {e} Erde, {p} Pflanze,
 * {g} Busch, {t} Laub der Bäume, {k} Mauerstein und {q} die Achse quer zur Wand. Mit "=" davor ersetzt der unterste Block den Boden.
 *
 * <p>Nichts davon darf etwas abwerfen, das nachwächst, und nichts ein Arbeitsplatz sein, sonst zöge ein Beruf in den Garten.
 */
final class GardenProgram {

    private static final String LEFT = "{w}_trapdoor[facing={l},half=bottom,open=true]";
    private static final String RIGHT = "{w}_trapdoor[facing={r},half=bottom,open=true]";
    private static final String FRONT = "{w}_trapdoor[facing={f},half=bottom,open=true]";
    private static final String SEAT = "{w}_stairs[facing={b}]";
    private static final String TRUNK = "{w}_log[axis=y]";
    private static final String BILLET = "{w}_log[axis={q}]";
    private static final String LID = "{w}_slab[type=bottom]";
    private static final String POST = "{w}_fence/{w}_fence";

    static final Furniture LAMP = middle(POST + "/lantern");
    private static final Furniture BENCH = wall(LEFT + " " + SEAT + " " + SEAT + " " + RIGHT + " | - . . -");
    private static final Furniture SMALL_BENCH = wall(SEAT + " " + SEAT + " | . .");
    private static final Furniture RAISED_BED = wall(LEFT + " {e}/{p} {e}/{p} {e}/{p} " + RIGHT + " | - " + FRONT + " " + FRONT + " " + FRONT + " -");
    private static final Furniture SMALL_RAISED_BED = wall("{e}/{p} {e}/{p} " + RIGHT + " | " + FRONT + " " + FRONT + " -");
    private static final Furniture BED = wall("={e}/{p} ={e}/{p} ={e}/{p} ={e}/{p} | ={e}/{p} ={e}/{p} ={e}/{p} ={e}/{p}");
    private static final Furniture BORDER = wall("={e}/{p} ={e}/{p} ={e}/{p}");
    private static final Furniture HEDGE = wall("{g} {g} {g}");
    private static final Furniture WOODPILE = wall(BILLET + "/" + BILLET + "/" + LID + " " + BILLET + "/" + BILLET + "/" + LID + " " + BILLET + "/" + LID);
    private static final Furniture CHOPPING = wall(BILLET + "/" + BILLET + "/" + LID + " " + BILLET + "/" + LID + " | . " + TRUNK);
    private static final Furniture BIRDHOUSE = middle("{w}_fence/beehive[facing={f},honey_level=0]/" + LID);
    private static final Furniture SNOWMAN = middle("snow_block/snow_block/black_carpet | _/{w}_button[face=wall,facing={f},powered=false]");
    private static final Furniture SCARECROW = middle("_/{w}_fence {w}_fence/{c}_wool/white_wool/brown_carpet _/{w}_fence");
    private static final Furniture TOPIARY = middle("{w}_fence/{g}");
    private static final Furniture STONE_LAMP = middle("{k}_wall/lantern");
    private static final Furniture TABLE = middle("{w}_stairs[facing={l}] {w}_slab[type=top] {w}_stairs[facing={r}]");
    private static final Furniture LONG_TABLE = middle(SEAT + " " + SEAT + " " + SEAT + " | {w}_slab[type=top] {w}_slab[type=top]/lantern {w}_slab[type=top]"
        + " | {w}_stairs[facing={f}] {w}_stairs[facing={f}] {w}_stairs[facing={f}]");
    private static final Furniture FIR = middle("- _/{t}/{t} - | _/{t}/{t} " + TRUNK + "/" + TRUNK + "/" + TRUNK + "/{t}/{t} _/{t}/{t} | - _/{t}/{t} -");
    private static final Furniture TREE = middle("_/_/{t} _/_/{t}/{t} _/_/{t} | _/_/{t}/{t} " + TRUNK + "/" + TRUNK + "/" + TRUNK + "/{t}/{t} _/_/{t}/{t}"
        + " | _/_/{t} _/_/{t}/{t} _/_/{t}");
    private static final Furniture ARBOUR = wall(POST + "/{g} " + SEAT + "/_/{g} " + POST + "/{g} | _/_/{w}_fence _/_/{w}_fence _/_/{w}_fence | "
        + POST + "/{g} _/_/{g} " + POST + "/{g}");
    private static final Furniture PLANKS = wall("{w}_planks/" + LID + " {w}_planks/" + LID + " {w}_planks");
    private static final Furniture STONES = wall("cobblestone/cobblestone_slab[type=bottom] cobblestone");
    private static final Furniture PEAT = wall("packed_mud/mud_brick_slab[type=bottom] packed_mud/mud_brick_slab[type=bottom] packed_mud");
    private static final Furniture RACK = middle(POST + "/" + LID + " _/pointed_dripstone[thickness=tip,vertical_direction=down]/" + LID
        + " _/pointed_dripstone[thickness=tip,vertical_direction=down]/" + LID + " " + POST + "/" + LID);

    private GardenProgram() {
    }

    /** Wonach ein Garten von diesem Haus aussieht, das Wichtige zuerst. Was nicht passt, fällt weg. */
    static List<Furniture> of(Commission order, Dice pick) {
        Habit habit = order.style().habit;
        boolean winter = habit.isWintry();
        List<Furniture> first = new ArrayList<>(switch (order.purpose()) {
            case GASTHAUS -> List.of(LONG_TABLE, TABLE, TABLE);
            case SCHMIEDE -> List.of(WOODPILE, STONES);
            case WERKSTATT -> List.of(WOODPILE, PLANKS);
            case BAECKEREI -> List.of(WOODPILE, RAISED_BED);
            case LAGER, HAFENHAUS -> List.of(PLANKS, CHOPPING);
            case RATHAUS, KAPELLE -> List.of(winter ? FIR : TREE, BENCH, TOPIARY, TOPIARY);
            default -> List.of(winter || pick.chance(0.5) ? RAISED_BED : BED);
        });
        if (habit.racks > 0 && !order.purpose().isHall() && pick.chance(habit.racks / 2)) {
            first.add(RACK);
        }
        List<Furniture> more = new ArrayList<>(List.of(BENCH, RAISED_BED, CHOPPING, BIRDHOUSE));
        if (winter) {
            more.addAll(List.of(FIR, SNOWMAN, WOODPILE));
        } else {
            more.addAll(List.of(BED, BED, TREE, HEDGE, order.style() == Style.NACHSEND ? PEAT : SCARECROW));
        }
        if (order.wealth() > 2) {
            more.addAll(List.of(ARBOUR, TOPIARY, STONE_LAMP));
        }
        for (int i = more.size() - 1; i > 0; i--) {
            Collections.swap(more, i, pick.next(i + 1));
        }
        first.addAll(more);
        // Kleines für die Lücken
        first.addAll(List.of(SMALL_BENCH, SMALL_RAISED_BED, winter ? TOPIARY : BORDER, TOPIARY));
        return first;
    }

    /** Mancher kümmert sich nicht um seinen Garten. */
    static List<Furniture> plain(Dice pick) {
        return List.of(pick.pick(List.of(WOODPILE, CHOPPING, SMALL_BENCH)));
    }
}
