package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Alle Anleitungen für Bauten, die der Hausgenerator nicht kennt. Eine neue Gebäudeart braucht hier eine Zeile. */
public final class Instructions {

    /**
     * @param width  so viel Platz braucht der Bau an der Straße entlang mindestens
     * @param depth  und in die Tiefe
     * @param stages so viele Stufen unterscheiden sich
     */
    public record Entry(Instruction instruction, int width, int depth, int stages) {
    }

    private static final Map<String, Entry> ALL = new LinkedHashMap<>();

    static {
        add("steg", Harbour::pier, 3, 13, 3);
        add("werft", Harbour::shipyard, 16, 12, 4);
        add("kaimauer", Quay::wall, 7, 5, 2);
        add("hafenkran", Quay::crane, 7, 12, 2);
        add("mole", Quay::mole, 5, 7, 1);
        add("netzplatz", Quay::nets, 9, 8, 1);
        add("laternenturm", Harbour::lighthouse, 7, 7, 2);
        add("brunnen", Square::well, 5, 5, 2);
        add("markt", Square::market, 13, 11, 3);
        add("wichtelpost", Square::post, 7, 7, 1);
        add("badehaus", Square::bathhouse, 10, 10, 2);
        add("palisade", Square::palisade, 15, 7, 3);
        add("wachfeuer", Rampart::beacon, 5, 5, 1);
        add("landtor", Rampart::gate, 15, 7, 3);
        add("wallstueck", Rampart::wall, 8, 5, 3);
        add("wehrturm", Rampart::tower, 7, 7, 2);
        add("holzplatz", Fields::timberyard, 10, 10, 3);
        add("feldhof", Fields::farm, 10, 11, 3);
        add("schaeferei", Fields::sheepfold, 9, 9, 2);
        add("lichterbaum", Ornaments::lightTree, 5, 5, 1);
        add("innenhof", Plaza::courtyard, 8, 8, 1);
        add("bank", Ornaments::bench, 5, 4, 1);
        add("schneemann", Ornaments::snowman, 3, 3, 1);
        add("vogelhaus", Ornaments::birdhouse, 3, 3, 1);
        add("sonnenuhr", Ornaments::sundial, 5, 5, 1);
        add("teppichleine", Ornaments::clothesline, 5, 1, 1);
        add("kraeutergarten", Ornaments::herbs, 5, 5, 1);
        add("tor", Ornaments::arch, 5, 1, 1);
    }

    private Instructions() {
    }

    private static void add(String work, Instruction instruction, int width, int depth, int stages) {
        ALL.put(work, new Entry(instruction, width, depth, stages));
    }

    public static Optional<Entry> find(String work) {
        return Optional.ofNullable(ALL.get(work));
    }

    public static Map<String, Entry> all() {
        return Map.copyOf(ALL);
    }
}
