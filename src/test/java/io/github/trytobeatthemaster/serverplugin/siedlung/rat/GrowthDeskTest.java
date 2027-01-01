package io.github.trytobeatthemaster.serverplugin.siedlung.rat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.trytobeatthemaster.serverplugin.siedlung.Ledger;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class GrowthDeskTest {

    @Test
    void takesOnlyWholePercentInRange() {
        assertEquals(0, GrowthDesk.percent("0"));
        assertEquals(150, GrowthDesk.percent("150%"));
        assertEquals(300, GrowthDesk.percent("300"));
        for (String wrong : new String[] {"301", "-1", "1,5", "schnell", "", "%", "99999999999"}) {
            assertNull(GrowthDesk.percent(wrong), wrong);
        }
    }

    @Test
    void tellsWhenANumberHasConsequences() {
        assertEquals("", GrowthDesk.meaning(100));
        assertFalse(GrowthDesk.meaning(0).isEmpty());
        assertFalse(GrowthDesk.meaning(200).isEmpty());
    }

    @Test
    void describesTheLastChange() {
        assertEquals("seit 02.03. 04:05 von Tom, vorher 100: Fest am Samstag",
            GrowthDesk.describe(new Ledger.PaceChange("2027-03-02T04:05:00Z", "Tom", 100, 150, "Fest am Samstag"), ZoneOffset.UTC));
        assertEquals("seit 02.03. 04:05 von Konsole, vorher 0",
            GrowthDesk.describe(new Ledger.PaceChange("2027-03-02T04:05:00Z", "Konsole", 0, 100, ""), ZoneOffset.UTC));
    }

    @Test
    void reasonsStayOnOneLine() {
        assertEquals("eins zwei", GrowthDesk.reason(" eins\n\tzwei "));
        assertEquals(GrowthDesk.LONGEST_REASON, GrowthDesk.reason("x".repeat(500)).length());
    }
}
