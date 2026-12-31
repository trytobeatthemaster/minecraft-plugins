package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import io.github.trytobeatthemaster.serverplugin.geld.Taler;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Ein Geschäft, so wie es auf dem Knopf steht.
 *
 * @param ware  was der Spieler bekommt, null beim Abgeben
 * @param raw   was er dafür hergibt, null beim Kaufen
 * @param packs so viele Pakete davon
 * @param price in Talern, 0 beim Tausch
 */
record Offer(Kind kind, Wares.Ware ware, Wares.Raw raw, int packs, int price) {

    enum Kind { KAUF, ABGABE, TAUSCH }

    static Offer sale(Wares.Ware ware, int price) {
        return new Offer(Kind.KAUF, ware, null, 0, price);
    }

    static Offer purchase(Wares.Raw raw, int price) {
        return new Offer(Kind.ABGABE, null, raw, 1, price);
    }

    static Offer barter(Wares.Ware ware, Wares.Raw raw, int packs) {
        return new Offer(Kind.TAUSCH, ware, raw, packs, 0);
    }

    int rawAmount() {
        return raw == null ? 0 : raw.amount() * packs;
    }

    String rawPack() {
        return rawAmount() + " " + raw.label();
    }

    /** Enthält alles, was vereinbart wird. Ändert sich etwas davon, ist es ein anderes Geschäft. */
    String id() {
        return thing() + "." + switch (kind) {
            case KAUF -> ware.amount() + "." + price;
            case ABGABE -> rawAmount() + "." + price;
            case TAUSCH -> ware.amount() + "." + rawAmount();
        };
    }

    /** Worum es geht, ohne Menge und Preis. */
    String thing() {
        return kind.name().toLowerCase(Locale.ROOT) + "." + switch (kind) {
            case KAUF -> ware.item();
            case ABGABE -> raw.good().name().toLowerCase(Locale.ROOT);
            case TAUSCH -> ware.item() + "." + raw.good().name().toLowerCase(Locale.ROOT);
        };
    }

    /** Womit ein Spieler danach fragt. */
    List<String> words() {
        return Stream.of(ware == null ? List.<String>of() : ware.words(), raw == null ? List.<String>of() : raw.words())
            .flatMap(List::stream).toList();
    }

    String label() {
        return switch (kind) {
            case KAUF -> ware.pack() + " für " + Taler.format(price);
            case ABGABE -> rawPack() + " abgeben, " + Taler.format(price);
            case TAUSCH -> ware.pack() + " gegen " + rawPack();
        };
    }

    /** Aus Sicht des Villagers, für das Sprachmodell. */
    String line() {
        return switch (kind) {
            case KAUF -> "Du verkaufst " + label() + ".";
            case ABGABE -> "Du kaufst " + rawPack() + " für " + Taler.format(price) + ".";
            case TAUSCH -> "Du tauschst " + label() + ".";
        };
    }
}
