package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.hausbau.Body.Kind;
import java.util.List;
import java.util.Set;

/** Baustoffe eines einzelnen Hauses. Der {@link Style} füllt sie aus, danach ändert sie niemand mehr. */
final class Look {

    /** Fachwerk, Blockbau oder Mauerwerk. */
    enum Wall { TIMBER, LOGS, STONE }

    /** Breite Fenster mit Läden, schmale hohe oder kleine Luken. */
    enum Window { WIDE, TALL, SMALL }

    /** Zwei Sorten Ziegel im Dach: gar nicht, in Reihen oder in Flecken. */
    enum Tiling { PLAIN, STRIPED, PATCHED }

    /** Ständer und Balken, ein Stamm. */
    String timber = "stripped_spruce_log";
    /** Holzart für Treppen, Zäune und Möbel. */
    String wood = "spruce";
    /** Holzart für Haustür und Fensterläden. */
    String accent = "dark_oak";
    String boards = "spruce_planks";
    /** Mauerwerk von Sockel und Kamin, häufige Steine mehrfach. */
    List<String> stone = List.of("cobblestone");
    /** Mauerwerk gemauerter Geschosse. */
    List<String> ashlar = List.of("stone_bricks");
    String quoin = "stone_bricks";
    /** Steinart mit Treppen und Stufen, für Schwellen und Abdeckungen. */
    String trimStone = "stone_brick";
    /** Die Wand ist bis zur Fensterbank aus dem Stein des Sockels. */
    boolean plinth;
    Wall ground = Wall.TIMBER;
    Wall upper = Wall.TIMBER;
    /** Straße, Wasser und Giebel zeigen Mauerwerk, auch wenn die übrigen Wände aus Fachwerk sind. */
    boolean front;
    /** Seiten, von denen man das Haus sieht: Straße und Wasser. */
    Set<Side> shown = Set.of(Side.SOUTH);
    /** Füllung der Gefache und der Giebel. */
    String plaster = "white_terracotta";
    String gable = "white_terracotta";
    /** Dachdeckung, zu jeder gibt es Treppen, Stufen und volle Blöcke. */
    String roof = "dark_oak";
    String roof2 = "dark_oak";
    Tiling tiling = Tiling.PLAIN;
    /** Kante des Dachs am Giebel. */
    String verge = "spruce";
    boolean steep;
    /** Treppengiebel statt überstehendem Dach. */
    boolean stepped;
    /** Knaggen unter der Traufe. */
    boolean corbels;
    Window window = Window.WIDE;
    boolean shutters = true;
    String pane = "glass_pane";
    /** Farbe für Stoffe und Betten. */
    String cloth = "red";
    List<String> path = List.of("gravel", "gravel", "cobblestone", "andesite", "coarse_dirt");
    String chimney = "stone_bricks";
    String chimneyTop = "stone_brick";

    String post() {
        return timber + "[axis=y]";
    }

    /** Pfosten vor der Haustür, bei gemauerten Häusern aus Stein. */
    String column() {
        return ground == Wall.STONE && upper == Wall.STONE || front ? quoin : post();
    }

    Wall wall(Body body, int storey, Side side) {
        if (body.kind() == Kind.CELLAR) {
            return Wall.STONE;
        }
        if (front && (body.kind() == Kind.GABLE || body.kind() == Kind.MAIN && body.isGable(side) || body.kind() != Kind.ORIEL && shown.contains(side))) {
            return Wall.STONE;
        }
        return storey == 0 && body.kind() != Kind.ORIEL ? ground : upper;
    }

    /** Was an der Straße die Farbe des Hauses ausmacht. */
    String facade(Body main) {
        return switch (wall(main, main.storeys() - 1, Side.SOUTH)) {
            case STONE -> ashlar.getFirst();
            case LOGS -> timber;
            case TIMBER -> plaster;
        };
    }

    /** Endet das Dach hier an einem Treppengiebel? */
    boolean isStepped(Body body, Side end) {
        return stepped && (body.kind() == Kind.MAIN || body.kind() == Kind.WING || body.kind() == Kind.GABLE || body.kind() == Kind.ORIEL)
            && wall(body, Math.max(0, body.storeys() - 1), end) == Wall.STONE;
    }

    /** Balken entlang der Wand. */
    String beam(Side wall) {
        return timber + (wall.wallAlongX() ? "[axis=x]" : "[axis=z]");
    }

    String stairs(String kind, Side up) {
        return kind + "_stairs[facing=" + up.key() + ",half=bottom]";
    }

    /** Umgedrehte Stufe, die volle Seite zeigt nach back. */
    String corbel(String kind, Side back) {
        return kind + "_stairs[facing=" + back.key() + ",half=top]";
    }

    /** Steinart mit Mauern, die zu den Schwellen passt. */
    String wallStone() {
        return switch (trimStone) {
            case "smooth_sandstone" -> "sandstone";
            case "polished_diorite" -> "diorite";
            default -> trimStone;
        };
    }

    String slab(String kind, boolean top) {
        return kind + "_slab[type=" + (top ? "top" : "bottom") + "]";
    }

    /** Aufgeklappt flach an der Wand, die Wand liegt outer gegenüber. */
    String shutter(Side outer) {
        return accent + "_trapdoor[facing=" + outer.key() + ",half=bottom,open=true]";
    }

    /** Waagerechtes Brett oben in seinem Block. */
    String ledge(Side outer) {
        return wood + "_trapdoor[facing=" + outer.key() + ",half=top,open=false]";
    }

    /** Stein des Sockels, in ruhigen Flächen: unten die dunklen vom Ende der Liste, oben die hellen vom Anfang. */
    String footing(Dice dice, int x, int y, int z) {
        if (y < -1 && Math.floorMod(y, 4) == 0) {
            return quoin;
        }
        double patch = dice.of("sockel").patch(x + z, 2 * y, 2.8) * 0.55 + dice.of("stein", x, y, z).next() * 0.25;
        double deep = y >= 0 ? 0 : Math.min(0.4, -0.08 * y);
        return stone.get(Math.min(stone.size() - 1, (int) ((patch + deep) * stone.size())));
    }

    /** Stein gemauerter Wände, in ruhigen Flächen statt gesprenkelt. */
    String masonry(Dice dice, int x, int y, int z) {
        double patch = dice.of("quader").patch(x + z, 2 * y, 2.4) * 0.7 + dice.of("quader", x, y, z).next() * 0.3;
        return ashlar.get(Math.min(ashlar.size() - 1, (int) (patch * ashlar.size())));
    }

    /** Welche Deckung an dieser Stelle liegt, level zählt vom Dachrand nach oben. */
    String tile(Dice dice, int level, int x, int z) {
        return switch (tiling) {
            case PLAIN -> roof;
            case STRIPED -> level % 2 == 0 ? roof : roof2;
            case PATCHED -> dice.of("ziegel").patch(x * 2, z * 2 + level, 5) * 0.65 + dice.of("ziegel", x, z).next() * 0.35 > 0.65 ? roof2 : roof;
        };
    }

    /** Voller Block der Dachdeckung, für Schalung und Lücken. */
    String tiles() {
        return Blocks.full(roof);
    }

    /** Höhe der Dachfläche über der Traufe, away Blöcke vom Rand des Überstands. */
    int rise(int away) {
        return steep ? away + away / 2 : away;
    }
}
