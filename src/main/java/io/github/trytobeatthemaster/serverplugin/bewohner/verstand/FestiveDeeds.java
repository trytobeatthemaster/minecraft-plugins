package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.List;

/** Rund um Weihnachten. */
final class FestiveDeeds {

    /** Zusammenkommen und bauen, in Ticks */
    private static final int LONGEST = 90 * 20;

    static final List<Deed> LIST = List.of(
        Deed.of("schmuecken", "schmückt die Haustür").at(Where.SCHMUCKPLATZ).on(Section.VORMITTAG, Section.NACHMITTAG, Section.ABEND)
            .lasts(8).feeds(Need.SPASS, 15).likes(Trait.FLEISSIG, 1).likes(Trait.ALBERN, 1)
            .urge("Kahle Tür", (mind, now) -> 15)
            .show(Show.of("lantern").carry().pose(Pose.HOCH)
                .says("Ein bisschen schief. Also perfekt.", "Jetzt sieht man auch das Unkraut.", "Fast wie auf dem Markt. Billiger."))
            .act("schmuecken"),
        Deed.of("baum_bestaunen", "bestaunt den Weihnachtsschmuck").at(Where.WEIHNACHTEN).before(2).lasts(14)
            .feeds(Need.SPASS, 25).when((mind, now) -> !now.storm())
            .show(Show.of(null).pose(Pose.HOCH).sound("block.amethyst_block.chime")
                .says("Und wer räumt das im Januar weg?", "Früher war der größer. Oder ich kleiner.", "Das glitzert ja. Alles.")),
        Deed.of("plaetzchen_verteilen", "verteilt Plätzchen").on(Section.MITTAG, Section.ABEND).lasts(45)
            .feeds(Need.GESELLSCHAFT, 25).likes(Trait.GROSSZUEGIG, 2)
            .when((mind, now) -> mind.adult() && now.neighbors().stream().filter(Situation.Neighbor::free).count() >= 2)
            .show(Show.of("cookie").carry()
                .says("Selbst gebacken. Mutige vor!", "Einer pro Nase. Pro Nase!", "Die dunklen sind extra knusprig."))
            .act("plaetzchen"),
        Deed.of("schneeballschlacht", "macht eine Schneeballschlacht").at(Where.SCHNEE)
            .on(Section.VORMITTAG, Section.NACHMITTAG, Section.ABEND).lasts(45).group(3, 8)
            .feeds(Need.SPASS, 45).feeds(Need.GESELLSCHAFT, 15).likes(Trait.ALBERN, 2)
            .when(FestiveDeeds::snowTime)
            .urge("Schnee liegt", (mind, now) -> 10)
            .show(Show.of("snowball").carry()
                .says("Schneeballschlacht! Wer trifft, hat recht!", "Schnee ist auch nur Munition.", "Links gegen rechts! Los!"))
            .act("schneebaelle"),
        Deed.of("schneemann_bauen", "baut einen Schneemann").at(Where.SCHNEEMANN)
            .on(Section.VORMITTAG, Section.NACHMITTAG, Section.ABEND).lasts(50).group(2, 4)
            .feeds(Need.SPASS, 40).feeds(Need.GESELLSCHAFT, 15).likes(Trait.FLEISSIG, 1).likes(Trait.ALBERN, 1)
            .when(FestiveDeeds::snowTime).urge("Noch kein Schneemann", (mind, now) -> 15)
            .show(Show.of("snowball").carry()
                .says("Wer hilft beim Schneemann?", "Der wird größer als ich. Also normal groß.", "Ich mache den Kopf! Ihr den Rest."))
            .act("schneemann"));

    private FestiveDeeds() {
    }

    /** Beides dauert zu lange, um dafür die Arbeit liegen zu lassen. */
    private static boolean snowTime(Mind mind, Situation now) {
        return (!now.storm() || now.snowing()) && !(now.employed() && (Section.workTime(now.time()) || Section.workTime(now.time() + LONGEST)));
    }
}
