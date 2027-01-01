package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Die Pflichtwerte des Plans mit wenigen Welten. Den vollen Umfang rechnet {@link SettlementSimulation}. */
class TargetsTest {

    private static final int WORLDS = 20;
    /** Bei so wenigen Welten schwankt dieser Anteil zu stark, ihn misst der volle Lauf */
    private static final String CITIES = "Welten mit Stadt nach 288 Tagen";

    private static Report alone;

    @BeforeAll
    static void run() {
        alone = SettlementSimulation.many(setting(Player.ABWESEND, null), WORLDS, null);
    }

    private static SettlementSimulation.Setting setting(Player player, PretendMaster.Mode mode) {
        return SettlementSimulation.SETTINGS.stream().filter(setting -> setting.player() == player && setting.mode() == mode)
            .findFirst().orElseThrow();
    }

    private static List<String> missed(Report report) {
        return report.lines().stream().filter(line -> line.duty() && !line.reached() && !line.name().equals(CITIES))
            .map(line -> line.name() + ": " + line.value() + ", Ziel " + line.target()).toList();
    }

    @Test
    void reachesEveryDutyTargetWithoutAi() {
        assertEquals(List.of(), missed(alone));
        assertTrue(alone.cityShare() >= 0.4, "Welten mit Stadt: " + alone.cityShare());
    }

    @Test
    void buildsEveryWorkAndTellsEveryStrand() {
        Set<String> works = Catalog.standard().all().stream()
            .filter(work -> !work.natures().contains(Growth.ONLY_THERE) && !work.staked()).map(Work::id).collect(Collectors.toSet());
        works.removeAll(alone.works());
        assertEquals(Set.of(), works);
        assertEquals(Strands.ALL.stream().map(Strand::id).collect(Collectors.toSet()), alone.strands());
    }

    /** Kai, Wall und Tor braucht niemand, der keinen Stadtplan hat. */
    @Test
    void stakesPartsOnlyWhereThePlanWantsThem() {
        assertEquals(List.of(), Catalog.standard().all().stream().filter(Work::staked).map(Work::id).filter(alone.works()::contains).toList());
    }

    @Test
    void growsWithoutPlayersAlmostAsWellAsWithGenerousOnes() {
        Report generous = SettlementSimulation.many(setting(Player.GROSSZUEGIG, null), WORLDS, null);
        for (String value : List.of("bauten", "leute", "stufe")) {
            assertTrue(alone.mean(value) >= 0.8 * generous.mean(value),
                value + ": " + alone.mean(value) + " gegen " + generous.mean(value));
        }
    }

    @Test
    void holdsWhateverTheMasterDoes() {
        List<String> problems = new ArrayList<>();
        for (PretendMaster.Mode mode : PretendMaster.Mode.values()) {
            Report report = SettlementSimulation.many(setting(Player.ABWESEND, mode), WORLDS, null);
            missed(report).forEach(line -> problems.add(mode + " " + line));
            double change = report.mean("bauten") / alone.mean("bauten");
            if (Math.abs(change - 1) > 0.05) {
                problems.add(mode + " verändert die Zahl der Bauten auf " + change);
            }
        }
        assertEquals(List.of(), problems);
    }
}
