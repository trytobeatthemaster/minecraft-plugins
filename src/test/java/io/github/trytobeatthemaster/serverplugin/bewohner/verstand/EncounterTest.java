package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Encounter.Cause;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Encounter.Claim;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Encounter.Level;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Encounter.Mode;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Encounter.Target;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Fristen und Uhrzeit prüft VillageClockTest. */
class EncounterTest {

    private record Example(int number, String what, Encounter encounter, boolean counts, Level level) {
    }

    private static Example hand(int number, String what, Mode mode, boolean counts, Level level) {
        return new Example(number, what, new Encounter(Cause.HANDELN, mode, true, false, Target.BEWOHNER, Claim.KEINER, false),
            counts, level);
    }

    private static Example command(int number, String what, Claim claim, Level level) {
        return new Example(number, what, new Encounter(Cause.BEFEHL, null, true, false, Target.BEWOHNER, claim, false), false,
            level);
    }

    private static final List<Example> TABLE = List.of(
        hand(1, "Überleben, Schleichklick auf Berta", Mode.UEBERLEBEN, true, Level.ALLTAG),
        hand(2, "Kreativ, Schleichklick auf Berta", Mode.KREATIV, false, Level.ALLTAG),
        hand(3, "Zuschauer klickt", Mode.ZUSCHAUER, false, Level.KEINE),
        new Example(4, "Kreativwelt, Villager dort", new Encounter(Cause.HANDELN, Mode.KREATIV, false, false, Target.VANILLA,
            Claim.KEINER, false), false, Level.KEINE),
        new Example(5, "Nether, mitgebrachter Bewohner", new Encounter(Cause.HANDELN, Mode.UEBERLEBEN, false, false,
            Target.VANILLA, Claim.KEINER, false), false, Level.KEINE),
        hand(6, "Kreativ, Berta geschlagen", Mode.KREATIV, false, Level.ALLTAG),
        hand(7, "Überleben, geschlagen, dann sofort Kreativ: Es zählt der Zeitpunkt", Mode.UEBERLEBEN, true, Level.ALLTAG),
        hand(8, "Bitte im Überleben angenommen, Abgabe im Kreativmodus", Mode.KREATIV, false, Level.ALLTAG),
        hand(9, "Kohle aus dem Kreativmodus im Überleben abgegeben", Mode.UEBERLEBEN, true, Level.ALLTAG),
        hand(10, "Beim Begleiten auf Kreativ gewechselt", Mode.KREATIV, false, Level.ALLTAG),
        hand(11, "Beim Begleiten wegteleportiert, danach wieder da", Mode.ABENTEUER, true, Level.ALLTAG),
        command(12, "/kill @e", Claim.KEINER, Level.KEINE),
        hand(12, "von jemandem im Kreativmodus getötet", Mode.KREATIV, false, Level.ALLTAG),
        command(13, "/kill @s beim Begleiten", Claim.KEINER, Level.KEINE),
        new Example(14, "Zombie tötet Berta", new Encounter(Cause.WELT, null, true, false, Target.BEWOHNER, Claim.KEINER,
            false), true, Level.ALLTAG),
        new Example(14, "Zombie tötet Berta, dabei sind nur Leute im Kreativmodus", new Encounter(Cause.WELT, null, true, false,
            Target.BEWOHNER, Claim.KEINER, true), false, Level.ALLTAG),
        hand(15, "Spieler heilt Berta", Mode.UEBERLEBEN, true, Level.ALLTAG),
        command(16, "Villager erscheint per Spawn-Ei im Kreativmodus", Claim.KEINER, Level.KEINE),
        new Example(17, "/summon ohne KI, danach Klick", new Encounter(Cause.HANDELN, Mode.UEBERLEBEN, true, false,
            Target.FREMD, Claim.KEINER, false), true, Level.KEINE),
        command(20, "/effect, /tp, /data", Claim.KEINER, Level.KEINE),
        command(21, "/damage ... by Tom", Claim.KEINER, Level.KEINE),
        new Example(23, "Berta ist im Lichterfest, Schleichklick", new Encounter(Cause.HANDELN, Mode.UEBERLEBEN, true, false,
            Target.BEWOHNER, Claim.EREIGNIS, false), true, Level.EREIGNIS),
        new Example(24, "Geschenkeraub als Probe", new Encounter(Cause.HANDELN, Mode.UEBERLEBEN, true, false, Target.BEWOHNER,
            Claim.EREIGNIS, true), false, Level.EREIGNIS),
        command(28, "/bewohner tu fegen", Claim.KEINER, Level.KEINE),
        new Example(0, "Klick während eines Minispiels", new Encounter(Cause.HANDELN, Mode.UEBERLEBEN, true, true,
            Target.BEWOHNER, Claim.KEINER, false), false, Level.KEINE));

    @Test
    void everyExample() {
        assertAll(TABLE.stream().map(example -> () -> {
            String name = example.number() + " " + example.what();
            assertEquals(example.counts(), example.encounter().counts(), name + ", zählt");
            assertEquals(example.level(), example.encounter().level(), name + ", Ebene");
        }));
    }
}
