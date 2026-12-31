package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.List;

/** Nur Kinder. */
final class ChildDeeds {

    static final List<Deed> LIST = List.of(
        Deed.of("fangen", "spielt Fangen").lasts(30).group(2, 4).children().feeds(Need.SPASS, 40)
            .feeds(Need.GESELLSCHAFT, 20).likes(Trait.ALBERN, 1).when((mind, now) -> now.openSky() && !now.storm())
            .show(Show.of(null).says("Wer spielt mit?", "Fangen! Ich bin nicht dran!")).act("fangen"),
        Deed.of("verstecken", "spielt Verstecken").lasts(75).group(3, 5).children().feeds(Need.SPASS, 40)
            .feeds(Need.GESELLSCHAFT, 20).likes(Trait.MUTIG, 1).when((mind, now) -> now.openSky() && !now.storm())
            .show(Show.of(null).says("Verstecken! Und nicht wieder im Ofen!", "Ich zähle. Bis zehn kann ich.")).act("verstecken"),
        Deed.of("nachlaufen", "läuft jemandem hinterher").at(Where.BESUCH).spontaneous().lasts(20).children()
            .feeds(Need.SPASS, 20).likes(Trait.MUTIG, 1).urge("Besuch", (mind, now) -> 35)
            .show(Show.of(null).says("Was machst du da?", "Wohin gehst du?", "Ich bin gar nicht da.")).act("nachlaufen"),
        Deed.of("keks_betteln", "bettelt um einen Keks").at(Where.KEKS).spontaneous().lasts(15).children()
            .feeds(Need.SPASS, 5).urge("Keks", (mind, now) -> 40)
            .show(Show.of(null).says("Ist der übrig?", "Der sieht einsam aus, dein Keks.", "Nur mal riechen?")).act("betteln"));

    private ChildDeeds() {
    }
}
