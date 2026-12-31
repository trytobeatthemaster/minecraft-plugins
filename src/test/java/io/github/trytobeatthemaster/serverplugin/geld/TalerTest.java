package io.github.trytobeatthemaster.serverplugin.geld;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class TalerTest {

    @Test
    void formatsGerman() {
        assertEquals("1 Taler", Taler.format(1));
        assertEquals("1.234.567 Taler", Taler.format(1_234_567));
        assertEquals("-1.250 Taler", Taler.signed(-1250));
        assertEquals("+5 Taler", Taler.signed(5));
    }

    @Test
    void parsesOnlyWholeAmounts() {
        assertEquals(1250, Taler.parse("1250").orElseThrow());
        assertEquals(1250, Taler.parse("1.250").orElseThrow());
        assertEquals(Taler.MAX, Taler.parse("1.000.000.000").orElseThrow());
        for (String wrong : List.of("", "-5", "1.5", "1,5", "abc", "1.2500", "1000000001", "99999999999999999999", "+3")) {
            assertTrue(Taler.parse(wrong).isEmpty(), wrong);
        }
    }

    @Test
    void tellsHowLongAgo() {
        assertEquals("gerade eben", Taler.ago(59_000));
        assertEquals("vor 5 min", Taler.ago(5 * 60_000));
        assertEquals("vor 23 h", Taler.ago(24 * 3_600_000L - 1));
        assertEquals("vor 1 Tag", Taler.ago(24 * 3_600_000L));
        assertEquals("vor 3 Tagen", Taler.ago(3 * 24 * 3_600_000L));
    }
}
