package io.github.trytobeatthemaster.serverplugin.wald;

import java.util.List;

/** Holzarten, aus deren Setzlingen eigene Bäume wachsen. */
public enum Wood {
    OAK("oak", "Eiche"),
    SPRUCE("spruce", "Fichte"),
    BIRCH("birch", "Birke"),
    JUNGLE("jungle", "Tropenbaum"),
    ACACIA("acacia", "Akazie"),
    DARK_OAK("dark_oak", "Schwarzeiche"),
    MANGROVE("mangrove", "Mangrove"),
    CHERRY("cherry", "Kirsche"),
    PALE_OAK("pale_oak", "Blasseiche"),
    POPLAR("poplar", "Pappel");

    private final String id;
    private final String title;

    Wood(String id, String title) {
        this.id = id;
        this.title = title;
    }

    public String title() {
        return title;
    }

    String log() {
        return id + "_log";
    }

    /** Rinde auf allen Seiten. */
    String bark() {
        return id + "_wood";
    }

    /** Laubsorten dieser Holzart. Ein Baum trägt immer nur eine davon. */
    List<String> leaves() {
        return this == POPLAR ? List.of("yellow_poplar_leaves", "orange_poplar_leaves", "red_poplar_leaves")
            : List.of(id + "_leaves");
    }

    public String sapling() {
        return this == MANGROVE ? "mangrove_propagule" : id + "_sapling";
    }

    /** Aus einem einzelnen Setzling wird bei dieser Art nichts. */
    boolean needsFour() {
        return this == DARK_OAK || this == PALE_OAK;
    }

    /** Holzart zu einem Stammblock oder einer Mangrovenwurzel, null wenn es keiner ist. */
    static Wood ofLog(String block) {
        for (Wood wood : values()) {
            if (block.equals(wood.log()) || block.equals(wood.bark()) || wood == MANGROVE && block.equals("mangrove_roots")) {
                return wood;
            }
        }
        return null;
    }

    /** Holzart zu einem Setzling, null wenn daraus nichts Eigenes wächst. */
    public static Wood ofSapling(String block) {
        for (Wood wood : values()) {
            if (wood.sapling().equals(block)) {
                return wood;
            }
        }
        return null;
    }
}
