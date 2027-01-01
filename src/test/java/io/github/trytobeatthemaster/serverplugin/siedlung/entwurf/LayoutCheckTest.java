package io.github.trytobeatthemaster.serverplugin.siedlung.entwurf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonPrimitive;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.DraftCheck.Finding;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Place;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Street;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Spot;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LayoutCheckTest {

    private final HarbourTown town = new HarbourTown();

    private List<Finding> check() {
        return LayoutCheck.check(town.layout(), town.town().plan(), Catalog.standard());
    }

    private void assertRefused(String why) {
        List<Finding> findings = check();
        assertFalse(LayoutCheck.accepts(findings));
        assertTrue(findings.stream().anyMatch(finding -> finding.toString().equals("Abgelehnt: " + why)), findings.toString());
    }

    private void assertHint(String hint) {
        List<Finding> findings = check();
        assertTrue(LayoutCheck.accepts(findings), findings.toString());
        assertTrue(findings.stream().anyMatch(finding -> finding.toString().equals("Hinweis: " + hint)), findings.toString());
    }

    private void move(int lot, int x, int z) {
        JsonArray area = town.place(lot).getAsJsonArray("rechteck");
        area.set(0, new JsonPrimitive(area.get(0).getAsInt() + x));
        area.set(1, new JsonPrimitive(area.get(1).getAsInt() + z));
        JsonArray door = town.place(lot).getAsJsonArray("tuer");
        door.set(0, new JsonPrimitive(door.get(0).getAsInt() + x));
        door.set(1, new JsonPrimitive(door.get(1).getAsInt() + z));
    }

    @Test
    void bothExamplesPass() {
        assertEquals(List.of("Hinweis: Quergasse wird an Bauplatz 33 schmaler", "Hinweis: Quergasse wird an Bauplatz 37 schmaler"),
            check().stream().map(Finding::toString).toList());
        TownDraft first = TownDraft.read(Example.object(Drafts.DRAFT).toString(), Example.object(Drafts.TARGET).toString());
        assertTrue(LayoutCheck.accepts(LayoutCheck.check(TownLayout.read(Example.object(Drafts.TARGET).toString()), first.plan(), Catalog.standard())));
    }

    @Test
    void everySpotBelongsToOneLot() {
        move(102, -5, 0);
        assertRefused("Bauplatz 102 und 103 überschneiden sich");
    }

    @Test
    void noHouseStandsInTheStreet() {
        move(34, -4, 0);
        assertRefused("Kaigasse führt mitten durch Bauplatz 34");
    }

    @Test
    void landForPlayersStaysFree() {
        move(60, -25, 20);
        assertRefused("Bauplatz 60 liegt auf dem Bauland für Spieler");
    }

    /** Sonst fiele erst bei der Gründung auf, dass ein Haus keinen Platz hat. */
    @Test
    void whatStandsFromTheBeginningNeedsALot() {
        town.place(10).remove("vorhaben");
        assertRefused("uferhaeuser: 3 statt 4 Bauplätze, und das soll von Anfang an stehen");
    }

    @Test
    void aMissingPartOfAWallOnlyRests() {
        town.intent("ostwall").addProperty("anzahl", 3);
        assertHint("ostwall: nur 2 von 3 Stellen im Plan, der Rest ruht");
    }

    @Test
    void aGateNeedsItsStreet() {
        move(110, 0, 2);
        move(111, 0, 2);
        move(113, 0, 2);
        move(112, 0, 2);
        move(114, 0, 2);
        assertHint("Tor 110: Landstraße geht nicht gerade durch die Mitte");
        move(110, 40, 0);
        assertRefused("Tor 110: Keine Straße führt hindurch");
    }

    @Test
    void aHoleInTheWallIsSeen() {
        move(113, 0, 3);
        assertHint("Der Wall ist offen bei Bauplatz 111");
    }

    @Test
    void aWallIsNoHouse() {
        town.place(111).addProperty("lage", "zeile");
        assertRefused("Bauplatz 111: wallstueck braucht die Lage anlage");
    }

    @Test
    void aSquareIsFramedByHouses() {
        Street ring = new Street("markt", "Markt", 3, 0, List.of(new Point(0, 0), new Point(20, 0), new Point(20, 20), new Point(0, 20), new Point(0, 0)));
        Place north = new Place(1, Area.of(0, -12, 20, 10), Side.SOUTH, new Point(10, -2), Spot.PLATZFRONT, "");
        Place east = new Place(2, Area.of(23, 0, 10, 10), Side.WEST, new Point(22, 5), Spot.PLATZFRONT, "");
        Place south = new Place(3, Area.of(-1, 22, 22, 10), Side.NORTH, new Point(10, 21), Spot.PLATZFRONT, "");
        TownLayout layout = new TownLayout(60, 60, List.of(ring), List.of(north, east, south), List.of(), List.of());
        assertEquals(Set.of(Side.NORTH, Side.SOUTH), LayoutCheck.framed(layout, ring));
    }
}
