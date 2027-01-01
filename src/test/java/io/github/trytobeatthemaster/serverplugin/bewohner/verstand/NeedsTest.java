package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NeedsTest {

    private static final double NIGHT = 10.5 / 24;
    private static final Traits TRAITS = Traits.of(new int[Trait.values().length]);

    private static double rest(Needs.Lodging night) {
        Needs needs = new Needs();
        for (int day = 0; day < 20; day++) {
            needs.pass(1 - NIGHT, TRAITS, Needs.Lodging.OUTDOORS);
            needs.pass(NIGHT, TRAITS, night);
        }
        needs.pass(1 - NIGHT, TRAITS, Needs.Lodging.OUTDOORS);
        return needs.get(Need.RUHE);
    }

    @Test
    void withoutABedHeStillGetsSomeRest() {
        assertTrue(rest(Needs.Lodging.COLD) == 0);
        assertTrue(rest(Needs.Lodging.DOZING) > 15, () -> "" + rest(Needs.Lodging.DOZING));
        assertTrue(rest(Needs.Lodging.ASLEEP) > rest(Needs.Lodging.DOZING) - 1);
    }
}
