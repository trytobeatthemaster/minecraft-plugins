package io.github.trytobeatthemaster.serverplugin.bewohner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.auftrag.Action;
import io.github.trytobeatthemaster.serverplugin.auftrag.GroupAssignment;
import io.github.trytobeatthemaster.serverplugin.auftrag.GroupAssignment.Part;
import io.github.trytobeatthemaster.serverplugin.auftrag.Rank;
import io.github.trytobeatthemaster.serverplugin.auftrag.Spot;
import io.github.trytobeatthemaster.serverplugin.auftrag.Target;
import java.util.List;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class OrderLineTest {

    private static List<Part> parse(String text) {
        return OrderLine.parse(text, name -> name.equals("tor") ? new Target.Place(name, new Spot("welt", 0, 0, 0)) : null);
    }

    @Test
    void oneFigure() {
        Part part = parse("Berta: geh tor ; sag zu spieler: Also: hallo!").getFirst();
        assertEquals("berta", part.role());
        assertEquals(List.of("berta"), part.candidates());
        assertTrue(part.required());
        assertEquals("Also: hallo!", ((Action.Say) part.steps().get(1).action()).text());
    }

    @Test
    void rolesWithSubstitutes() {
        List<Part> parts = parse("botin=berta, otto: melde da // wache?=kuno: folge rolle:botin | bis marke da");
        assertEquals(List.of("berta", "otto"), parts.getFirst().candidates());
        assertEquals("wache", parts.get(1).role());
        assertFalse(parts.get(1).required());
        assertEquals(new Action.Follow(new Target.InRole("botin")), parts.get(1).steps().getFirst().action());
    }

    @Test
    void mistakesExplainThemselves() {
        for (String text : List.of("geh tor", "berta:", ": geh tor", "a=x: warte // a=y: warte", "berta: geh nirgendwo", "berta: fliege tor")) {
            String problem = assertThrows(IllegalArgumentException.class, () -> parse(text), text).getMessage();
            assertTrue(problem.length() > 15, problem);
        }
    }

    /** Ein Tippfehler in einem Beispiel fiele sonst erst im Spiel auf. */
    @Test
    void samplesAreValid() {
        List<String> cast = List.of("eins", "zwei", "drei");
        for (Sample sample : Sample.values()) {
            List<Part> parts = parse(sample.text(cast));
            new GroupAssignment("t", "probe", "", Rank.EVENT, true, 900, parts);
            for (Part part : parts) {
                assertTrue(cast.containsAll(part.candidates()), sample + " " + part.candidates());
                part.steps().forEach(step -> {
                    if (step.action() instanceof Action.Show(String item)) {
                        assertTrue(Material.matchMaterial(item) != null, item);
                    }
                    assertTrue(step.action().skill() == io.github.trytobeatthemaster.serverplugin.auftrag.Skill.MARK
                        || OrderBody.SKILLS.contains(step.action().skill()));
                });
            }
        }
    }
}
