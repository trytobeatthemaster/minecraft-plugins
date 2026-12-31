package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.TestActors;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ChronicleTest {

    private static final Actor TOM = TestActors.named("Tom");
    private static final Point HERE = new Point(0, 64, 0);

    private final VillageClock clock = new VillageClock(0);
    private final Chronicle chronicle = new Chronicle(clock, 1, List.of());
    private final Mind berta = mind(1);
    private final Mind otto = mind(2);
    private final Mind gerda = mind(3);

    private static Mind mind(int number) {
        return new Mind(new UUID(0, number), "b" + number, "B" + number, true, Traits.of(0, 0, 0, 0, 0));
    }

    private void days(int days) {
        for (int day = 0; day < days; day++) {
            clock.slept(VillageClock.DAY);
        }
        List.of(berta, otto, gerda).forEach(mind -> mind.pass(clock.time(), Needs.Lodging.INDOORS));
    }

    @Test
    void witnessesRememberHalfAndHearsaySpreads() {
        chronicle.witnessed(Incident.by(TOM, Topic.HILFE, berta.id()), HERE, berta, List.of(berta, otto));
        assertEquals(6, berta.bonds().value(TOM.id()));
        assertEquals(3, otto.bonds().value(TOM.id()));
        assertEquals(55, berta.memories().strength(Topic.HILFE, TOM.id(), 0), 0.01);
        assertTrue(chronicle.told(gerda, berta).isPresent());
        assertEquals(33, gerda.memories().strength(Topic.HILFE, TOM.id(), 0), 0.01);
        assertEquals(0.75, gerda.bonds().value(TOM.id()), 0.01);
        // Dieselbe Neuigkeit zählt nur einmal, egal von wem
        assertTrue(chronicle.told(gerda, otto).isEmpty());
        assertTrue(chronicle.told(gerda, berta).isEmpty());
    }

    @Test
    void dailyLimitsHold() {
        for (int i = 0; i < 10; i++) {
            chronicle.witnessed(Incident.by(TOM, Topic.HILFE, berta.id()), HERE, berta, List.of());
        }
        assertEquals(10, berta.bonds().value(TOM.id()));
        assertEquals(1, berta.memories().all().size());
        assertEquals(10, berta.memories().all().getFirst().count());
        assertFalse(chronicle.bond(berta, TOM, 3, BondReason.HILFE));
        assertTrue(chronicle.bond(berta, TOM, 3, BondReason.ALLTAG));
        days(1);
        assertTrue(chronicle.bond(berta, TOM, 3, BondReason.HILFE));
    }

    @Test
    void everythingIsForgivenInTheEnd() {
        chronicle.witnessed(Incident.by(TOM, Topic.SCHLAG, berta.id()), HERE, berta, List.of());
        berta.pass(0, Needs.Lodging.INDOORS);
        assertEquals(Standing.MISSTRAUISCH, berta.bonds().standing(TOM.id()));
        days(8);
        assertEquals(0, berta.bonds().value(TOM.id()));
        days(60);
        berta.planDay(1);
        assertTrue(berta.memories().all().isEmpty());
    }

    @Test
    void anApologyCountsOncePerDeed() {
        assertFalse(chronicle.apologized(berta, TOM));
        chronicle.witnessed(Incident.by(TOM, Topic.SCHLAG, berta.id()), HERE, berta, List.of());
        assertTrue(chronicle.apologized(berta, TOM));
        assertEquals(-7, berta.bonds().value(TOM.id()), 0.01);
        assertFalse(chronicle.apologized(berta, TOM));
        // Noch ein Schlag am selben Tag braucht eine neue Entschuldigung, die Tagesgrenze verhindert ein Plus
        chronicle.witnessed(Incident.by(TOM, Topic.SCHLAG, berta.id()), HERE, berta, List.of());
        assertTrue(chronicle.apologized(berta, TOM));
        assertTrue(berta.bonds().value(TOM.id()) < 0);
    }

    @Test
    void quarrelAndReconciliationLeaveTraces() {
        chronicle.together(Deeds.find("streit").orElseThrow(), List.of(berta, otto));
        assertEquals(-4, berta.bonds().value(otto.id()));
        assertTrue(berta.memories().strength(Topic.STREIT, otto.id(), 0) > 0);
        assertEquals("B1 und B2 haben sich gestritten.", otto.memories().all().getFirst().note());
        chronicle.reconciled(berta, otto);
        // Höchstens 20 am Tag, der Streit zählt dabei mit
        assertEquals(12, otto.bonds().value(berta.id()));
    }

    @Test
    void playerDeedsNeedProof() {
        assertThrows(IllegalArgumentException.class, () -> Incident.of(Topic.HILFE, berta.id()));
    }

    @Test
    void outcomeCountsOncePerRun() {
        Outcome outcome = new Outcome("fest-1", List.of(TOM), List.of(new Outcome.Part(berta.id(), "Wir haben gefeiert.", 50)));
        assertTrue(chronicle.outcome(outcome, id -> berta));
        assertFalse(chronicle.outcome(outcome, id -> berta));
        assertEquals(20, berta.bonds().value(TOM.id()));
        Chronicle later = new Chronicle(clock, chronicle.nextIncident(), chronicle.runs());
        assertFalse(later.outcome(outcome, id -> berta));
    }

    /** Zurückgeholt oder nach einem Absturz wieder da. Um andere trauern sie weiter. */
    @Test
    void nobodyMournsTheLiving() {
        VillageClock clock = new VillageClock(0);
        Chronicle chronicle = new Chronicle(clock, 1, List.of());
        Mind mind = new Mind(new UUID(1, 1), "gerda", "Gerda", true, Traits.of(0, 0, 0, 0, 0));
        UUID back = new UUID(2, 2);
        UUID gone = new UUID(3, 3);
        chronicle.witnessed(Incident.of(Topic.TOD, gone), new Point(0, 64, 0), null, List.of(mind));
        chronicle.witnessed(Incident.by(TOM, Topic.TOETUNG, back), new Point(0, 64, 0), null, List.of(mind));
        chronicle.lives(mind, back::equals);
        assertEquals(List.of(gone), mind.memories().all().stream().map(Memory::whom).toList());
    }

    @Test
    void friendsNeverBecomeStrangers() {
        for (int day = 0; day < 6; day++) {
            chronicle.bond(berta, TOM, 10, BondReason.HILFE);
            days(1);
        }
        assertEquals(Standing.BEFREUNDET, berta.bonds().standing(TOM.id()));
        days(100);
        assertEquals(Standing.BEKANNT, berta.bonds().standing(TOM.id()));
    }

    @Test
    void childrenTakeAfterTheirParents() {
        Mind child = new Mind(new UUID(0, 9), "c", "C", false, Traits.child(Traits.of(2, 2, 2, 2, 2), Traits.of(2, 2, 2, 2, 2),
            new UUID(0, 9)));
        chronicle.born(child, berta, otto);
        for (Trait trait : Trait.values()) {
            assertTrue(child.traits().get(trait) >= 1);
        }
        assertTrue(berta.bonds().family(child.id()) && child.bonds().family(otto.id()));
    }
}
