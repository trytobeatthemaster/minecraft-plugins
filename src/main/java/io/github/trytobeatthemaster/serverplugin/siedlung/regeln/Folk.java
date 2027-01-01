package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Anschluss an die Bewohner. Das Regelwerk liest ihren {@code Mind} und schreibt nur hierüber, dahinter steht die
 * {@code Chronicle}. So bleibt der Verstand der einzige Schreiber.
 */
public interface Folk {

    /** Wie stark ein Vorfall im Gedächtnis bleibt. */
    enum Moment {
        RAT(30, 6, false), BAU(55, 10, false), RUECKSCHLAG(60, 12, true), FEST(50, 10, false), STREIT(35, 4, true),
        NEUIGKEIT(35, 6, false);

        private final double weight;
        private final double halfLife;
        private final boolean bad;

        Moment(double weight, double halfLife, boolean bad) {
            this.weight = weight;
            this.halfLife = halfLife;
            this.bad = bad;
        }

        public double weight() {
            return weight;
        }

        /** In Dorftagen. */
        public double halfLife() {
            return halfLife;
        }

        public boolean bad() {
            return bad;
        }
    }

    /** null, wenn es die Person nicht mehr gibt. */
    Mind mind(UUID id);

    /** Für er und sie in den Sätzen. */
    boolean female(UUID id);

    /** Dorfzeit in Ticks. */
    long now();

    /** Freundschaft in beide Richtungen. */
    void between(UUID one, UUID other, double change);

    /** Folge für ein Bedürfnis, etwa Freude am Fest oder Hunger. */
    void felt(UUID who, Need need, int change);

    /** Liefert die Nummer des Vorfalls, dieselbe steht in den Erinnerungen aller Beteiligten. */
    long remember(Moment moment, UUID doer, UUID whom, Collection<UUID> eyes, String note);

    /** Jemand Neues kommt an, vielleicht mit Kind, zusammen höchstens so viele. Leer, wenn gerade niemand kommen kann. */
    List<UUID> arrive(String place, int most);

    /** Jemand zieht um. */
    void moved(UUID who, String from, String to);
}
