package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/**
 * Hauptwort mit Artikel, damit Sätze aus Vorlagen stimmen.
 *
 * @param article der, die oder das
 * @param word    Nominativ
 * @param dative  Dativ, wenn er anders lautet als der Nominativ
 */
public record Noun(String article, String word, String dative) {

    public static Noun of(String text) {
        String[] parts = text.split(" ", 2);
        String[] words = parts[1].split("/");
        return new Noun(parts[0], words[0], words.length > 1 ? words[1] : words[0]);
    }

    /** Mit Zusatz, etwa "das Haus von Gerda". */
    Noun with(String addition) {
        return addition.isEmpty() ? this : new Noun(article, word + " " + addition, dative + " " + addition);
    }

    /** "das Backhaus". */
    public String the() {
        return article + " " + word;
    }

    /** "den Brunnen". */
    public String accusative() {
        return (masculine() ? "den" : article) + " " + accusativeWord();
    }

    /** "einen Brunnen". */
    public String a() {
        return switch (article) {
            case "der" -> "einen ";
            case "die" -> "eine ";
            default -> "ein ";
        } + (article.equals("das") ? strong(word) : accusativeWord());
    }

    /** "dem Brunnen". */
    public String to() {
        return (article.equals("die") ? "der " : "dem ") + dative;
    }

    /** "im Backhaus" oder "in der Schmiede". */
    public String in() {
        return (article.equals("die") ? "in der " : "im ") + dative;
    }

    /** "vom Backhaus" oder "von der Schmiede". */
    public String from() {
        return (article.equals("die") ? "von der " : "vom ") + dative;
    }

    // "das zweite Tor", aber "ein zweites Tor"
    private static String strong(String word) {
        int end = word.indexOf(' ');
        return end > 0 && Character.isLowerCase(word.charAt(0)) && word.charAt(end - 1) == 'e'
            ? word.substring(0, end) + "s" + word.substring(end) : word;
    }

    private boolean masculine() {
        return article.equals("der");
    }

    // "Großer Stollen" beugt sich wie im Dativ, einfache Wörter bleiben gleich
    private String accusativeWord() {
        return masculine() ? dative : word;
    }
}
