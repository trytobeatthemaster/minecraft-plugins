package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import java.util.List;

/**
 * Ein mögliches Geschäft im Gespräch.
 *
 * @param id    steht im Knopf, enthält Ware, Menge und Preis
 * @param label Aufschrift des Knopfs
 * @param line  derselbe Inhalt als Satz fürs Sprachmodell
 * @param hint  steht da, wenn man auf den Knopf zeigt
 * @param ready es ginge sofort: Der Spieler hat alles dabei, und keine Tagesgrenze steht im Weg
 * @param words Wörter, mit denen ein Spieler danach fragt
 */
public record Bargain(String id, String label, String line, String hint, boolean ready, List<String> words, Icon icon) {

    public record Icon(String item, int amount, Offer.Kind kind, boolean fetched) {
    }

    public Bargain(String id, String label, String line, String hint, boolean ready, List<String> words) {
        this(id, label, line, hint, ready, words, null);
    }
}
