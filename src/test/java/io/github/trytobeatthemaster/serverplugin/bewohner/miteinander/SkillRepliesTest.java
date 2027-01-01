package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import static org.junit.jupiter.api.Assertions.*;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Traits;
import io.github.trytobeatthemaster.serverplugin.koennen.Field;
import io.github.trytobeatthemaster.serverplugin.koennen.Talent;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class SkillRepliesTest {
    @Test
    void onlyTalkAboutWhatThisVisitorKnows() {
        var random = new SplittableRandom(42);
        var book = Phrasebook.load(random);
        var lines = book.topics().get("koennen");
        for (Field field : Field.values()) {
            assertTrue(lines.stream().filter(p -> p.tags().contains(Tags.skill(field))).map(Phrasebook.Phrase::text)
                .distinct().count() >= 3, field.id());
        }
        var fishing = lines.stream().filter(p -> p.tags().contains(Tags.skill(Field.ANGELN)))
            .map(Phrasebook.Phrase::text).collect(Collectors.toSet());
        var all = lines.stream().map(Phrasebook.Phrase::text).collect(Collectors.toSet());
        UUID fisher = new UUID(1, 0);
        UUID visitor = new UUID(2, 0);
        Mind mind = new Mind(new UUID(3, 0), "berta", "Berta", true, Traits.of(0, 0, 0, 0, 0));
        Replies replies = new Replies(new Words(book, id -> "Kim", speaker -> Set.of(), () -> 0), random);
        replies.setSkills(id -> id.equals(fisher) ? Set.of(Talent.GESPUER) : Set.of(), (id, topic) -> { });
        int comments = 0;
        for (int i = 0; i < 200; i++) {
            assertFalse(all.contains(replies.greeting(mind, visitor)));
            String line = replies.greeting(mind, fisher);
            if (fishing.contains(line)) {
                comments++;
            } else {
                assertTrue(lines.stream().noneMatch(p -> p.text().equals(line) && !p.tags().isEmpty()));
            }
        }
        assertTrue(comments > 0 && comments < 100);
    }
}
