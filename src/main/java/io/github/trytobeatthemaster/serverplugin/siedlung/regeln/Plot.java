package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/**
 * Bauplatz, gemessen von der Glocke aus, mit seiner Bewertung.
 *
 * @param lot Nummer im Stadtplan, 0 für einen Platz, den der Ort selbst gefunden hat
 */
public record Plot(int x, int z, double score, int lot) {

    public Plot(int x, int z, double score) {
        this(x, z, score, 0);
    }
}
