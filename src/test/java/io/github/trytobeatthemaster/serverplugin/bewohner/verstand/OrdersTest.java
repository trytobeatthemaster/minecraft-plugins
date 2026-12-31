package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.auftrag.Rank;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Was Wesen, Freundschaft und Sicherheit an einem Auftrag ändern. */
class OrdersTest {

    private static final long NOW = 5L * VillageClock.DAY;
    private final UUID tom = UUID.randomUUID();
    private final UUID otto = UUID.randomUUID();

    /** Reihenfolge: gesellig, mutig, fleißig, großzügig, albern */
    private static Mind mind(int... traits) {
        Mind mind = new Mind(UUID.randomUUID(), "berta", "Berta", true, Traits.of(traits));
        mind.observe("farmer", true, null);
        return mind;
    }

    private static Request request(Rank rank, double distance, UUID... company) {
        return new Request(rank, Set.of(Skill.GO, Skill.LEAD), distance, null, false, false, 1, List.of(company));
    }

    private Optional<String> objection(Request request, Mind mind) {
        return Objections.to(request, mind, NOW, id -> id.equals(tom) ? "Tom" : null);
    }

    @Test
    void anOrdinaryOrderIsFine() {
        for (Rank rank : Rank.values()) {
            assertTrue(objection(request(rank, 40, tom), mind(0, 0, 0, 0, 0)).isEmpty());
        }
    }

    @Test
    void safetyComesBeforeEverythingEvenWhenUrgent() {
        Mind berta = mind(0, 1, 0, 0, 0);
        assertTrue(objection(request(Rank.URGENT, 140), berta).orElseThrow().contains("höchstens 96"));
        assertTrue(objection(new Request(Rank.URGENT, Set.of(Skill.SAY), 0, null, false, false, 0.2, List.of()), berta)
            .orElseThrow().contains("verletzt"));
        assertTrue(objection(new Request(Rank.URGENT, Set.of(Skill.GO), 10, "ein Gegner", false, false, 1, List.of()), berta)
            .orElseThrow().contains("ein Gegner"));
    }

    /** Wer schon halb tot ist, nimmt nichts an, denn er bräche es gleich wieder ab. */
    @Test
    void theWoundedStayAtHome() {
        Mind berta = mind(0, 1, 0, 0, 0);
        assertFalse(objection(new Request(Rank.EVENT, Set.of(Skill.SAY), 0, null, false, false, Objections.WEAK - 0.01, List.of()),
            berta).isEmpty());
        assertTrue(objection(new Request(Rank.EVENT, Set.of(Skill.SAY), 0, null, false, false, Objections.WEAK, List.of()),
            berta).isEmpty());
        assertTrue(Section.dark(14_000) && !Section.dark(11_000) && !Section.dark(23_500));
    }

    @Test
    void onlyTheBraveGoWhereEnemiesAreAndNobodyIntoLava() {
        Mind brave = mind(0, 2, 0, 0, 0);
        assertTrue(objection(new Request(Rank.EVENT, Set.of(Skill.GO), 10, "ein Gegner", false, false, 1, List.of()), brave).isEmpty());
        assertFalse(objection(new Request(Rank.EVENT, Set.of(Skill.GO), 10, "Lava", true, false, 1, List.of()), brave).isEmpty());
    }

    @Test
    void theTimidStayHomeAtNight() {
        Request night = new Request(Rank.EVENT, Set.of(Skill.GO), 40, null, false, true, 1, List.of());
        assertFalse(objection(night, mind(0, -2, 0, 0, 0)).isEmpty());
        assertTrue(objection(night, mind(0, -1, 0, 0, 0)).isEmpty());
    }

    @Test
    void childrenStayCloseAndDoNotGuard() {
        Mind child = mind(0, 2, 0, 0, 0);
        child.observe("none", false, null);
        assertFalse(objection(request(Rank.EVENT, 40), child).isEmpty());
        assertTrue(objection(request(Rank.EVENT, 20), child).isEmpty());
        assertFalse(objection(new Request(Rank.EVENT, Set.of(Skill.GUARD), 5, null, false, false, 1, List.of()), child).isEmpty());
    }

    @Test
    void grudgesCountUnlessItIsUrgent() {
        Mind berta = mind(0, 0, 0, 0, 0);
        berta.bonds().change(tom, true, -50, BondReason.VERBRECHEN, 5);
        assertTrue(objection(request(Rank.EVENT, 10, tom), berta).orElseThrow().contains("Tom"));
        assertTrue(objection(request(Rank.EVENT, 10), berta).isEmpty());
        assertTrue(objection(request(Rank.URGENT, 10, tom), berta).isEmpty());
    }

    @Test
    void natureColoursHowItIsDone() {
        assertTrue(Manner.of(mind(0, 0, 2, 0, 0)).pace() > Manner.of(mind(0, 0, -2, 0, 0)).pace());
        assertTrue(Manner.of(mind(0, -2, 0, 0, 0)).flight() > Manner.of(mind(0, 2, 0, 0, 0)).flight());
        assertEquals(0, Manner.of(mind(0, 1, 0, 0, 0)).alarm());
        assertTrue(Manner.company(Standing.BEFREUNDET) < Manner.company(Standing.MISSTRAUISCH));
        // Auch der Gemütlichste kommt an, auch der Eiligste rennt nicht davon
        for (int brave = -2; brave <= 2; brave++) {
            for (int busy = -2; busy <= 2; busy++) {
                Manner manner = Manner.of(mind(0, brave, busy, 0, 0));
                assertTrue(manner.pace() >= 0.75 && manner.pace() <= 1.25 && manner.calming() > 0);
            }
        }
    }

    @Test
    void thePortraitHasEverythingButNoIds() {
        Mind berta = mind(2, -2, 0, 0, 0);
        berta.bonds().change(tom, true, 30, BondReason.RETTUNG, 5);
        berta.bonds().relate(otto, 60);
        berta.memories().add(new Memory(1, Topic.HILFE, tom, true, berta.id(), null, NOW, 55, 0, null, 1, ""), NOW);
        Map<UUID, String> names = Map.of(tom, "Tom", otto, "Otto <b>\"Chef\"");
        List<String> lines = Portrait.of(berta, NOW, names::get, memory -> names.get(memory.who()) + " hat geholfen");
        String text = String.join(". ", lines);
        assertTrue(lines.getFirst().startsWith("gesellig, ängstlich. Marotte: "), text);
        assertEquals("Tom hat geholfen", lines.get(1));
        assertTrue(text.contains("Zu Tom: bekannt"), text);
        assertTrue(text.contains("Mag Otto bChef"), text);
        assertTrue(text.contains("nachts nicht weit weg"), text);
        for (UUID id : List.of(tom, otto, berta.id())) {
            assertFalse(text.contains(id.toString()));
        }
    }

    @Test
    void strangersFromTheFileDoNotAppear() {
        Mind berta = mind(0, 0, 0, 0, 0);
        berta.bonds().change(tom, true, 30, BondReason.RETTUNG, 5);
        assertFalse(String.join(" ", Portrait.of(berta, NOW, id -> null, memory -> "?")).contains("null"));
    }

    @Test
    void remarksFitIntoABubble() {
        for (Remark remark : Remark.values()) {
            remark.all().forEach(line -> assertTrue(line.length() <= 60, line));
        }
    }
}
