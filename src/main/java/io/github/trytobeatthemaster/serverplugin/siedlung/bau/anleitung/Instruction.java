package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

/**
 * Bauanleitung für ein kleines Bauwerk. Zeichnet den ganzen Bau in der verlangten Stufe. Gewürfelt wird nur nach Ort, nie nach
 * Reihenfolge, damit ein Ausbau das Alte stehen lässt.
 */
@FunctionalInterface
public interface Instruction {

    /** Die Straße liegt im Süden. Was nicht mehr auf den Platz passt, lässt das {@link Sheet} weg. */
    void draw(Sheet sheet, int stage);
}
