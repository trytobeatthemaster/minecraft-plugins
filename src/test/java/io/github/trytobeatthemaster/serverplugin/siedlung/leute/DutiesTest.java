package io.github.trytobeatthemaster.serverplugin.siedlung.leute;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.trytobeatthemaster.serverplugin.siedlung.Works.Site;
import io.github.trytobeatthemaster.serverplugin.siedlung.Works.State;
import java.util.List;
import org.junit.jupiter.api.Test;

class DutiesTest {

    private static final List<Site> SITES = List.of(new Site(3, State.RUHT, 0, 0), new Site(5, State.SAMMELT, 0, 0),
        new Site(7, State.WARTET, 0.5, 0), new Site(8, State.BAUT, 0, 0), new Site(9, State.BAUT, 0, 0));

    @Test
    void someoneCatchesUpWhatNobodyBuilt() {
        assertEquals(8, Duties.leftover(SITES, 0, List.of()));
        assertEquals(8, Duties.leftover(SITES, 0, List.of(8)));
        assertEquals(9, Duties.leftover(SITES, 0, List.of(8, 8)));
        assertEquals(0, Duties.leftover(SITES, 0, List.of(8, 8, 9, 9)));
    }

    @Test
    void atTodaysSiteOneHelpsOnlyWhenTheCrewIsAway() {
        assertEquals(8, Duties.leftover(SITES, 8, List.of()));
        assertEquals(9, Duties.leftover(SITES, 8, List.of(8)));
    }
}
