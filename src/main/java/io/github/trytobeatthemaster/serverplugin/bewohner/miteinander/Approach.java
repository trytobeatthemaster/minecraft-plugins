package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Memory;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.UUID;
import java.util.random.RandomGenerator;

/** Entscheidet, ob ein Bewohner von sich aus auf einen Spieler zugeht, und wie. Höchstens eins davon. */
final class Approach {

    enum Move {
        /** Dank und Lohn für eine erledigte Bitte vorbeibringen */
        LOHN,
        /** Misstrauisch oder gekränkt: ein paar Schritte weg */
        AUSWEICHEN,
        /** Grüßen, Freunde von weitem */
        GRUSS,
        /** Freunden etwas schenken */
        KLEINIGKEIT,
        /** Winkt, weil er eine Bitte hat. Erzählt sie erst, wenn man ihn anspricht */
        BITTE,
        /** Albern und ohne Folgen */
        STREICH,
        NICHTS
    }

    /**
     * @param distance  bis zum Spieler
     * @param real      spielt wirklich, sonst gibt es nur einen Gruß
     * @param busy      kämpft, handelt, baut oder hat gerade erst Besuch gehabt
     * @param greeted   heute schon begrüßt
     * @param reward    eine Bitte dieses Spielers ist erledigt
     * @param favor     er hat eine Bitte, die noch niemand übernommen hat
     * @param presents  der Spieler darf heute noch etwas geschenkt bekommen
     * @param prankster heute noch kein Streich
     */
    record Scene(double distance, boolean real, boolean busy, boolean greeted, boolean reward, boolean favor, boolean presents,
                 boolean prankster) {
    }

    static final double GREET = 8;
    static final double WAVE = 14;
    private static final double AVOID = 5;
    private static final double VISIT = 10;
    private static final double SORE_DAYS = 2;
    /** So viele Dorftage liegen zwischen zwei Kleinigkeiten desselben Bewohners */
    private static final int PRESENT_DAYS = 3;
    private static final double PRANK_CHANCE = 0.02;
    private static final double ASK_CHANCE = 0.12;
    private static final double GIVE_CHANCE = 0.1;

    private Approach() {
    }

    /** @param day Dorftag */
    static Move choose(Mind mind, UUID player, Scene scene, long now, int day, RandomGenerator random) {
        Standing standing = mind.bonds().standing(player);
        boolean sore = mind.memories().strongest(now, memory -> memory.topic() == Topic.SCHLAG && memory.hearsay() == 0
            && player.equals(memory.who()) && memory.days(now) < SORE_DAYS && !apologized(memory)).isPresent();
        if (scene.reward() && scene.real() && !scene.busy() && scene.distance() <= VISIT) {
            return Move.LOHN;
        }
        if (!standing.atLeast(Standing.FREMD) || sore) {
            return scene.distance() <= AVOID ? Move.AUSWEICHEN : Move.NICHTS;
        }
        boolean friend = standing.atLeast(Standing.BEFREUNDET);
        boolean close = !scene.busy() && scene.distance() <= VISIT;
        if (close && scene.real() && friend && scene.presents() && (mind.bonds().presentDay(player) < 0
            || day - mind.bonds().presentDay(player) >= PRESENT_DAYS) && random.nextDouble() < GIVE_CHANCE) {
            return Move.KLEINIGKEIT;
        }
        if (close && scene.real() && scene.favor() && random.nextDouble() < ASK_CHANCE) {
            return Move.BITTE;
        }
        if (!scene.greeted()) {
            // Fremde grüßt nur, wer gern unter Leuten ist. Sonst ruft im großen Dorf ständig jemand
            boolean willing = standing.atLeast(Standing.BEKANNT) || mind.traits().get(Trait.GESELLIG) > 0;
            return willing && !scene.busy() && scene.distance() <= (friend ? WAVE : GREET) ? Move.GRUSS : Move.NICHTS;
        }
        return close && scene.prankster() && mind.traits().get(Trait.ALBERN) > 0 && standing.atLeast(Standing.BEKANNT)
            && random.nextDouble() < PRANK_CHANCE ? Move.STREICH : Move.NICHTS;
    }

    private static boolean apologized(Memory memory) {
        return !memory.note().isEmpty();
    }
}
