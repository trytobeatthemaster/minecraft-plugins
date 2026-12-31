package io.github.trytobeatthemaster.serverplugin.hausbau;

/**
 * Ein Baukörper: ein Rechteck mit Geschossen und eigenem Dach. Benachbarte teilen sich eine Wand.
 *
 * @param ground  Außenwände im Erdgeschoss
 * @param floor   Höhe des Fußbodens
 * @param storeys Geschosse, bei Gauben 0
 * @param top     oberste Lage der Wand, darauf liegt das Dach
 * @param jetty   Obergeschosse ragen zur Straße einen Block vor
 * @param alongX  der First läuft in x-Richtung
 * @param parent  Baukörper, an den dieser angebaut ist, -1 beim Haupthaus
 * @param side    Seite des anderen, an der er steht
 */
record Body(int id, Kind kind, Area ground, int floor, int storeys, int top, boolean jetty, boolean alongX, Form form,
            int parent, Side side) {

    /** Vom Boden eines Geschosses bis zum nächsten. */
    static final int STOREY = 4;

    /** CELLAR liegt unter dem Haupthaus, VERANDA ist eine offene Laube davor, SHED ein offener Unterstand zum Arbeiten. */
    enum Kind { MAIN, WING, ANNEX, TOWER, PORCH, ORIEL, GABLE, DORMER, CELLAR, VERANDA, SHED }

    /** Satteldach, Krüppelwalm, Zeltdach und Pultdach. */
    enum Form { GABLED, HALF_HIPPED, SPIRE, LEAN }

    Area area(int storey) {
        return jetty && storey > 0 ? ground.grow(Side.SOUTH, 1) : ground;
    }

    /** Was das Dach überdeckt, ohne Überstand. */
    Area roofed() {
        return area(Math.max(0, storeys - 1));
    }

    int floor(int storey) {
        return floor + STOREY * storey;
    }

    /** Hat Räume, in denen man sich aufhält. */
    boolean hasRooms() {
        return kind == Kind.MAIN || kind == Kind.WING || kind == Kind.ANNEX || kind == Kind.TOWER
            || kind == Kind.CELLAR;
    }

    /** Vordach, Laube oder Unterstand, nur Pfosten und keine Wände. */
    boolean isOpen() {
        return isEntrance() || kind == Kind.SHED;
    }

    /** Steht vor der Haustür, die Stufen beginnen erst davor. */
    boolean isEntrance() {
        return kind == Kind.PORCH || kind == Kind.VERANDA;
    }

    /** Liegt die Stelle im Inneren, ohne die Wände? */
    boolean encloses(int x, int y, int z) {
        return y > floor && y <= top && area(Math.clamp((y - floor - 1) / STOREY, 0, Math.max(0, storeys - 1))).encloses(x, z);
    }

    /** Giebelseite: hier endet der First. */
    boolean isGable(Side wall) {
        return form == Form.LEAN ? wall != side && wall != side.opposite() : form != Form.SPIRE && wall.wallAlongX() != alongX;
    }

    /** Blöcke quer zum First. */
    int span() {
        return alongX ? roofed().depth() : roofed().width();
    }

    Body raised(boolean withJetty) {
        return new Body(id, kind, ground, floor, storeys + 1, top + STOREY, jetty || withJetty, alongX, form, parent, side);
    }
}
