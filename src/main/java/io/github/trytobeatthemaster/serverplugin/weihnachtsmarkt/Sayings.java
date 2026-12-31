package io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt;

import io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt.Prices.Deal;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Alles, was die Verkäufer reden. Nur hier ändern, die Preise dazu stehen in {@link Goods}. */
final class Sayings {

    static final String TOO_POOR = "Dafür reicht es nicht. Anschauen kostet noch nichts.";
    static final String PLAYING = "Erst fertig spielen, dann naschen.";
    static final String CREATIVE = "Im Kreativmodus hast du doch schon alles. Komm wieder, wenn du wieder normal spielst.";
    static final String POCKETS_FULL = "Deine Taschen sind voll. Ich stelle es dir vor die Füße, das kostet nichts. Noch.";
    static final String HAGGLED_TODAY = "Heute haben wir schon gefeilscht. Morgen habe ich neue Ausreden.";
    static final String CHEAPER_THAN_FREE = "Die Stempelkarte ist voll, es ist gratis. Billiger kann ich nicht.";
    static final String CARD_FULL = "Stempelkarte voll, der nächste geht aufs Haus. Der Becher nicht.";

    private static final List<String> RENTS = List.of(
        "Der Zimt ist mit dem Flugzeug gekommen.",
        "Die Standmiete ist über Nacht gestiegen. Von allein.",
        "Heute mit Aussicht auf den Baum.",
        "Die Lichterkette will auch bezahlt werden.",
        "Der Schnee wurde einzeln angeliefert.",
        "Unser Berater hat zu diesem Preis geraten.",
        "Es gab gestern Beschwerden, es sei zu billig.");

    private Sayings() {
    }

    /** Warum es so viel kostet. */
    static String excuse(Goods goods) {
        return switch (goods) {
            case GLUEHWEIN -> "Klirr kauft alles auf, was heiß ist.";
            case BRATWURST -> "Der Grill steht in bester Lage.";
            case LEBKUCHEN -> "Die Schrift ist von Hand. Fast alles davon.";
            case KAKAO -> "Die Sahne kommt aus einem anderen Tal.";
            case MANDELN -> "Der Duft ist im Preis enthalten.";
            case CREPES -> "Dünner Teig ist mehr Arbeit.";
            case KERZEN -> "Die Bienen haben jetzt einen Betriebsrat.";
            case WUNDERTUETE -> "Man zahlt für die Spannung.";
        };
    }

    /** Was der Verkäufer nach dem Kauf sagt. */
    static String thanks(Goods goods) {
        return any(switch (goods) {
            case GLUEHWEIN -> List.of("Pfand ist drei Taler. Der Becher ist mehr wert.", "Der dritte Becher dreht sich von allein.",
                "Heiß, süß und leider vorbestellt.");
            case BRATWURST -> List.of("Senf ist gratis. Der Rest gleicht das aus.",
                "Zehn Zentimeter Wurst, zwanzig Zentimeter Brötchen.", "Früher war sie billiger. Und länger.");
            case LEBKUCHEN -> List.of("Hält bis Ostern. Garantiert bis morgen.", "Für den Liebsten? Dann kostet es das Doppelte.",
                "Krümel zählen als zweite Portion.");
            case KAKAO -> List.of("Extra Sahne? Extra Taler.", "Klirr war da. Nur zum Händewärmen, sagt er.",
                "Vorsicht, die Marshmallows schwimmen schon.");
            case MANDELN -> List.of("Handverlesen. Ich habe beide Hände benutzt.", "Riechen darfst du umsonst. Noch.",
                "Die Tüte raschelt extra festlich.");
            case CREPES -> List.of("Man spricht es, wie man es bezahlt: teuer.", "Zimt, Zucker oder nur die Rechnung?",
                "So dünn, man sieht den Gewinn durch.");
            case KERZEN -> List.of("Brennt länger als dein Taschengeld.", "Handgezogen. Die Preise auch.",
                "Zwei Stück. Eine wäre zu romantisch.");
            case WUNDERTUETE -> List.of("Umtausch? Das wäre ja kein Wunder mehr.", "In einer war mal was Gutes.",
                "Schütteln verboten. Seit neulich.");
        });
    }

    static String haggled(Deal deal) {
        return any(switch (deal) {
            case HALF -> List.of("Halber Preis, aber sag es bloß nicht meiner Mutter.",
                "Du hast so traurig geschaut. Halber Preis, und jetzt lächle wieder.");
            case QUARTER -> List.of("Na gut, ein Viertel weniger. Meine Kinder essen heute eben Schnee.",
                "Ein Viertel weniger. Ich habe mich verrechnet, aber versprochen ist versprochen.");
            case LITTLE -> List.of("Ein kleiner Rabatt, weil heute Dienstag ist. Ist nicht Dienstag? Egal.",
                "Ein bisschen weniger. Den Rest zahlst du mit deinem Gewissen.");
            case NOTHING -> List.of("Mein letztes Angebot: der volle Preis. Aber mit Zwinkern.",
                "Ich höre dich nicht, der Chor ist so laut. Also voller Preis.",
                "Feilschen? Gern. Du zahlst dasselbe, und ich bin beleidigt.");
            case FEE -> List.of("Für dieses Gespräch berechne ich einen Taler Beratungsgebühr.",
                "Mehr bieten? Das ist nett von dir, einen Taler mehr nehme ich gern.");
        });
    }

    static String deposit(String amount) {
        return amount + " Pfand. Nicht alles auf einmal ausgeben.";
    }

    /** Warum heute eine Bude noch mehr verlangt, jeden Tag ein anderer Grund. */
    static String rent(long day) {
        return RENTS.get((int) Math.floorMod(day, RENTS.size()));
    }

    private static String any(List<String> lines) {
        return lines.get(ThreadLocalRandom.current().nextInt(lines.size()));
    }
}
