package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.List;

/** Alltag allein. */
final class DailyDeeds {

    static final List<Deed> LIST = List.of(
        Deed.of("strecken", "streckt sich vor der Tür").at(Where.EIGENE_TUER).on(Section.MORGEN).lasts(8)
            .feeds(Need.RUHE, 10).likes(Trait.FLEISSIG, 1)
            .when((mind, now) -> now.time() < 1500).urge("Aufgewacht", (mind, now) -> 40)
            .show(Show.of(null).pose(Pose.HOCH).sound("entity.villager.ambient")
                .says("Schon wieder Morgen.", "Gut geschlafen. Glaube ich.", "Die Sonne war schneller.")),
        Deed.of("essen", "isst etwas").lasts(8).feeds(Need.SATT, 50)
            .when((mind, now) -> mind.needs().get(Need.SATT) < 45)
            .show(mind -> Show.of(mind.traits().get(Trait.ALBERN) > 0 ? "cookie" : "bread").pose(Pose.RUNTER)
                .sound("entity.generic.eat").particle("item")
                .says("Nur ein Bissen. Oder zwei.", "Selbst gebacken. Fast nicht verbrannt.", "Mit Suppe wäre es besser.")),
        Deed.of("ausruhen", "ruht sich aus").at(Where.EIGENE_TUER).lasts(20).feeds(Need.RUHE, 35)
            .likes(Trait.FLEISSIG, -2).when((mind, now) -> mind.needs().get(Need.RUHE) < 65)
            .show(Show.of(null).pose(Pose.RUNTER).sound("entity.villager.no")
                .says("Fünf Minuten.", "Ich denke nur nach. Mit den Augen zu.")),
        Deed.of("aufwaermen", "wärmt sich am Feuer").at(Where.FEUER).before(2.6).lasts(15).feeds(Need.WARM, 60)
            .when((mind, now) -> mind.needs().get(Need.WARM) < 55)
            .show(Show.of(null).pose(Pose.RUNTER).particle("smoke")
                .says("Meine Zehen sind wieder da.", "Nur noch eine Minute. Und noch eine.")),
        Deed.of("fegen", "fegt vor der Tür").at(Where.EIGENE_TUER).lasts(14).feeds(Need.RUHE, -5).feeds(Need.SPASS, 5)
            .likes(Trait.FLEISSIG, 2).urge("Schnee", (mind, now) -> now.snowing() ? 25 : 0)
            .show(Show.of("brush").pose(Pose.WISCHEN).sound("block.snow.step").particle("snowflake")
                .says("Wo kommt das nur immer her?", "So. Jetzt darf niemand mehr hier laufen.", "Eben war das noch sauber.")),
        Deed.of("wetter", "schaut nach dem Wetter").spontaneous().lasts(6).feeds(Need.SPASS, 5)
            .when((mind, now) -> now.openSky() && now.precipitation() && now.weatherSince() < 60 * 20)
            .urge("Wetter", (mind, now) -> 35)
            .show(Show.of(null).pose(Pose.HOCH)
                .says("Von oben kommt auch nichts Gutes.", "Das hört heute nicht mehr auf.")),
        Deed.of("unterstellen", "geht ins Warme").at(Where.ZUHAUSE).before(2).spontaneous().lasts(20).feeds(Need.WARM, 30)
            .when((mind, now) -> now.openSky() && (now.storm() || mind.needs().get(Need.WARM) < 40))
            .urge("Sauwetter", (mind, now) -> now.storm() ? 40 : 10)
            .show(Show.of(null).pose(Pose.UMSCHAUEN)
                .says("Drinnen ist es am schönsten.", "Bei dem Wetter? Ohne mich.")),
        // Einzige Handlung der Nacht, steht deshalb bei jedem im Plan
        Deed.of("heimweg", "geht mit der Laterne nach Hause").at(Where.EIGENE_TUER).on(Section.NACHT).lasts(5)
            .when((mind, now) -> now.time() < Section.BEDTIME).urge("Es wird dunkel", (mind, now) -> 40)
            .show(Show.of("lantern").carry().pose(Pose.UMSCHAUEN).sound("entity.villager.ambient")
                .says("Gute Nacht, ihr alle.", "Wer zuletzt schläft, macht das Licht aus.", "Morgen ist auch noch ein Tag. Leider.")),
        Deed.of("spazieren", "geht zum Lieblingsplatz").at(Where.LIEBLINGSPLATZ).lasts(18).feeds(Need.RUHE, 20)
            .feeds(Need.SPASS, 25).likes(Trait.GESELLIG, -1).when((mind, now) -> !now.storm())
            .show(Show.of(null).pose(Pose.UMSCHAUEN)
                .says("Hier ist es am schönsten.", "Ruhig. Endlich.")));

    private DailyDeeds() {
    }
}
