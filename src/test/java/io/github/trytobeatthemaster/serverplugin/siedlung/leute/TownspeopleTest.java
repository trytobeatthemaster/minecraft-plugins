package io.github.trytobeatthemaster.serverplugin.siedlung.leute;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.LooseMinds;
import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.Words;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Cradle;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Folk;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TownspeopleTest {

    @TempDir
    private Path folder;
    private LooseMinds loose;

    @BeforeEach
    void start() {
        loose = new LooseMinds(folder, 1);
    }

    @AfterEach
    void stop() {
        loose.close();
    }

    private Mind settler() {
        return loose.people.mind(loose.people.settler("hafen", true));
    }

    /** Das Regelwerk rechnet mit eigenen Zahlen, im Gedächtnis müssen dieselben gelten. */
    @Test
    void momentsWeighTheSameInMemory() {
        for (Folk.Moment moment : Folk.Moment.values()) {
            Topic topic = Topic.valueOf(moment.name());
            assertEquals(moment.weight(), topic.weight(), moment.name());
            assertEquals(moment.halfLife(), topic.halfLife(), moment.name());
            assertEquals(moment.bad(), topic.bad(), moment.name());
        }
    }

    @Test
    void everyoneRemembersTheSameIncident() {
        Mind one = settler();
        Mind other = settler();
        long number = loose.people.remember(Folk.Moment.BAU, one.id(), other.id(), List.of(one.id(), other.id(), UUID.randomUUID()),
            "das Backhaus");
        for (Mind mind : List.of(one, other)) {
            assertTrue(mind.memories().all().stream().anyMatch(memory -> memory.incident() == number && memory.topic() == Topic.BAU
                && Words.fact(memory, id -> "Jemand").orElseThrow().equals("Fertig geworden: das Backhaus.")));
        }
    }

    @Test
    void childrenKnowTheirParents() {
        Mind mother = settler();
        Mind father = settler();
        Mind child = loose.people.mind(loose.people.born("hafen", new Cradle.Parents(mother.id(), father.id())));
        assertFalse(child.adult());
        assertEquals(mother.id(), child.mother());
        assertTrue(child.bonds().standing(father.id()).atLeast(Standing.BEFREUNDET));
        assertTrue(loose.minds.isCitizen(child.id()));
    }

    @Test
    void nobodyArrivesWhereThereIsNoRoom() {
        assertEquals(List.of(), loose.people.arrive("hafen", 0));
        for (int i = 0; i < 30; i++) {
            assertEquals(1, loose.people.arrive("hafen", 1).size());
        }
        boolean family = false;
        for (int i = 0; i < 30; i++) {
            List<UUID> arrived = loose.people.arrive("hafen", 5);
            assertTrue(loose.people.mind(arrived.getFirst()).adult());
            family |= arrived.size() == 2;
        }
        assertTrue(family);
    }

    @Test
    void someoneWhoIsGoneIsJustLeftOut() {
        Mind one = settler();
        UUID gone = UUID.randomUUID();
        loose.people.between(one.id(), gone, 5);
        assertFalse(loose.people.lives(gone));
        assertFalse(loose.people.female(gone));
    }
}
