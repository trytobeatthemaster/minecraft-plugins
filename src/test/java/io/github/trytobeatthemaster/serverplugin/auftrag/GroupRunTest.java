package io.github.trytobeatthemaster.serverplugin.auftrag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.auftrag.GroupAssignment.Part;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GroupRunTest {

    private final Map<String, Puppet> figures = new LinkedHashMap<>();
    private final List<Report> reports = new ArrayList<>();
    private final Notation notation = new Notation(name -> null, Set.of("bote", "wache"));

    private Puppet figure(String id) {
        return figures.computeIfAbsent(id, Puppet::new).done(Skill.GO, Skill.SAY);
    }

    private Part part(String role, List<String> candidates, boolean required, String... lines) {
        return new Part(role, candidates, required, notation.steps(List.of(lines)));
    }

    private GroupRun run(Part... parts) {
        return new GroupRun(new GroupAssignment("g", "probe", "Test", Rank.EVENT, false, 600, List.of(parts)),
            figures::get, reports::add);
    }

    private void seconds(int seconds) {
        figures.values().forEach(figure -> figure.run(seconds, null));
    }

    @Test
    void waitsForEveryoneAndEndsOnce() {
        figure("ida");
        figure("otto").outcome.remove(Skill.GO);
        GroupRun run = run(part("bote", List.of("ida"), true, "geh zuhause", "melde da", "warte | bis alle da", "sag Los!"),
            part("Wache", List.of("otto"), true, "geh zuhause", "melde da", "folge rolle:bote | bis marke fertig"));
        assertNull(run.start());
        assertEquals(Map.of("bote", "ida", "wache", "otto"), run.cast());
        seconds(3);
        assertEquals(List.of("geh", "warte"), figures.get("ida").played);
        figures.get("otto").done(Skill.GO);
        seconds(1);
        seconds(1);
        assertEquals(List.of("geh", "warte", "sag"), figures.get("ida").played);
        assertEquals("folge ida", figures.get("otto").played.getLast());
        run.signal("fertig");
        seconds(1);
        assertTrue(run.closed());
        assertEquals(1, reports.stream().filter(report -> report.figure().isEmpty()).count());
        assertEquals(Report.Kind.DONE, reports.getLast().kind());
    }

    @Test
    void someoneElseTakesOverWhereTheOtherStopped() {
        figure("ida");
        figure("otto");
        GroupRun run = run(part("bote", List.of("ida", "otto"), true, "geh zuhause", "warte | bis marke los", "sag Los!"));
        assertNull(run.start());
        seconds(2);
        figures.get("ida").agenda.close(Reason.DIED);
        assertEquals(Map.of("bote", "otto"), run.cast());
        run.signal("los");
        seconds(2);
        assertEquals(List.of("sag"), figures.get("otto").played);
        assertEquals("ida (bote) fällt aus, otto übernimmt: ist tot",
            reports.stream().filter(report -> report.kind() == Report.Kind.RECAST).findFirst().orElseThrow().sentence());
        assertEquals(Report.Kind.DONE, reports.getLast().kind());
    }

    @Test
    void startsOnlyWhenRequiredRolesAreTaken() {
        figure("ida");
        GroupRun run = run(part("bote", List.of("ida"), true, "warte"), part("wache", List.of("ida", "kuno"), true, "warte"));
        assertEquals("Niemand übernimmt die Rolle wache. ida hat schon eine Rolle. kuno ist nicht da.", run.start().text());
        assertNull(figures.get("ida").agenda.current());
        assertTrue(reports.isEmpty());
    }

    @Test
    void failsWhenNobodyIsLeft() {
        figure("ida");
        GroupRun run = run(part("bote", List.of("ida"), false, "warte"));
        assertNull(run.start());
        figures.get("ida").agenda.close(Reason.LOST);
        assertTrue(run.closed());
        assertEquals(Report.Kind.FAILED, reports.getLast().kind());
        assertEquals(Reason.LOST, reports.getLast().reason());
    }

    @Test
    void cancelFreesEveryone() {
        figure("ida");
        figure("otto");
        GroupRun run = run(part("bote", List.of("ida"), true, "warte"), part("wache", List.of("otto"), false, "warte"));
        assertNull(run.start());
        run.cancel(Reason.CANCELLED);
        run.cancel(Reason.CANCELLED);
        assertNull(figures.get("ida").agenda.current());
        assertNull(figures.get("otto").agenda.current());
        assertEquals(1, reports.size());
    }
}
