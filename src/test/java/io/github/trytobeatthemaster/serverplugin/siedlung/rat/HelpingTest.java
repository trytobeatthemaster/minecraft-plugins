package io.github.trytobeatthemaster.serverplugin.siedlung.rat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HelpingTest {

    @Test
    void theMenuPromisesOnlyWhatIsPaid() {
        assertTrue(Helping.rest(6, 24).contains("je "));
        assertTrue(Helping.rest(6, 12).contains("12"), "Nur noch das, was die Quelle hergibt");
        assertFalse(Helping.rest(6, 12).contains("je "));
        assertTrue(Helping.rest(6, 0).contains("keine Taler"));
        assertTrue(Helping.rest(0, 24).contains("genug geholfen"));
    }
}
