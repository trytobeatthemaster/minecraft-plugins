package io.github.trytobeatthemaster.serverplugin.pokern.spiel;

import java.util.random.RandomGenerator;

/** Wie jemand spielt. Alle sehen nur ihre {@link View}, sie machen nur Verschiedenes daraus. */
public enum Nature {
    /** Tut in vielen Händen so, als hätte er etwas */
    BLUFFER {
        @Override
        Move choose(View view, double worth, double chance, RandomGenerator random) {
            return view.whim() < BLUFFS ? Move.ERHOEHEN : RUHIGER.choose(view, worth, chance, random);
        }
    },
    /** Steigt aus, sobald es etwas kostet, außer er hat wirklich etwas */
    ANGSTHASE {
        @Override
        Move choose(View view, double worth, double chance, RandomGenerator random) {
            // Vor den ersten Karten in der Mitte traut er sich ab und zu
            boolean peeks = view.board().isEmpty() && view.whim() < 0.4 && view.toCall() <= Round.BET;
            return worth > 2.8 ? Move.ERHOEHEN : worth > 1.7 || peeks ? Move.MITGEHEN : Move.PASSEN;
        }
    },
    /** Kennt die Regeln vom Hörensagen und entscheidet nach Farbe und Gefühl */
    AHNUNGSLOSER {
        @Override
        Move choose(View view, double worth, double chance, RandomGenerator random) {
            boolean pretty = view.hand().stream().allMatch(card -> card.suit().red());
            double feeling = random.nextDouble();
            return feeling < 0.12 ? Move.PASSEN : feeling > (pretty ? 0.5 : 0.8) ? Move.ERHOEHEN : Move.MITGEHEN;
        }
    },
    /** Spielt vernünftig, bis er verliert. Danach will er alles zurück, und zwar sofort */
    SCHLECHTER_VERLIERER {
        @Override
        Move choose(View view, double worth, double chance, RandomGenerator random) {
            if (!view.behind()) {
                return RUHIGER.choose(view, worth, chance, random);
            }
            return worth > 0.9 || view.whim() < 0.25 ? Move.ERHOEHEN : worth > 0.3 ? Move.MITGEHEN : Move.PASSEN;
        }
    },
    RUHIGER {
        @Override
        Move choose(View view, double worth, double chance, RandomGenerator random) {
            return worth > 1.6 ? Move.ERHOEHEN
                : chance * (view.pot() + view.toCall()) >= view.toCall() ? Move.MITGEHEN : Move.PASSEN;
        }
    };

    /** In so vielen Händen erhöht der Bluffer, egal was er hat */
    private static final double BLUFFS = 0.4;

    /**
     * Wer als was am Tisch sitzt, steht mit seinem Wesen fest.
     *
     * @param brave    ängstlich unter 0, mutig darüber
     * @param generous sparsam unter 0, großzügig darüber
     * @param silly    ernst unter 0, albern darüber
     */
    public static Nature of(int brave, int generous, int silly) {
        int most = Math.max(Math.abs(brave), Math.max(silly, -generous));
        if (most == 0) {
            return RUHIGER;
        }
        return silly == most ? AHNUNGSLOSER : -generous == most ? SCHLECHTER_VERLIERER : brave > 0 ? BLUFFER : ANGSTHASE;
    }

    /**
     * @param worth  Aussicht im Vergleich zu einer durchschnittlichen Hand, die hat 1
     * @param chance geschätzter Anteil am Topf
     */
    abstract Move choose(View view, double worth, double chance, RandomGenerator random);

    /** Immer ein erlaubter Zug. */
    public Move decide(View view, RandomGenerator random) {
        double chance = view.chance(random);
        Move move = choose(view, chance * (view.opponents() + 1), chance, random);
        if (move == Move.ERHOEHEN && !view.mayRaise()) {
            return Move.MITGEHEN;
        }
        // Wer nichts bezahlen muss, bleibt dabei. Nur der Ahnungslose weiß das nicht
        return move == Move.PASSEN && view.toCall() == 0 && this != AHNUNGSLOSER ? Move.MITGEHEN : move;
    }
}
