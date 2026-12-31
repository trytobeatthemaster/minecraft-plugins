package io.github.trytobeatthemaster.serverplugin.siedlung.lager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.geld.Source;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Good;
import java.util.HashMap;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class HelpersTest {

    private final UUID tom = new UUID(1, 1);
    private final UUID mia = new UUID(1, 2);

    @Test
    void sixLoadsADayEach() {
        Helpers helpers = new Helpers(new HashMap<>());
        helpers.add(tom, 4, 2);
        helpers.add(tom, 4, 3);
        assertEquals(1, helpers.left(tom, 4));
        assertEquals(Load.PER_DAY, helpers.left(mia, 4));
        helpers.add(mia, 5, 1);
        assertEquals(Load.PER_DAY, helpers.left(tom, 5));
    }

    /** Wer sein Tagesmaß schafft, bekommt genau die Tagesgrenze. */
    @Test
    void theRewardFitsTheDailyLimit() {
        assertEquals(Source.HELP.perDay(), Load.PER_DAY * Load.REWARD);
    }

    @Test
    void everythingAHouseNeedsCanBeBrought() {
        assertEquals(Set.of(Good.HOLZ, Good.STEIN, Good.WOLLE, Good.METALL),
            Stream.of(Load.values()).map(Load::good).collect(Collectors.toSet()));
        for (Load load : Load.values()) {
            assertTrue(load.materials().contains(load.icon()), load.name());
        }
    }
}
