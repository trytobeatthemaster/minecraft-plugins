package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.List;

/**
 * Bei Gefahr. Greift, bevor die Panik von Vanilla einsetzt (8 Blöcke), danach hat Vanilla Vorrang. Der Rang GEFAHR
 * verdrängt alles aus dem Alltag, Punkte entscheiden nur untereinander.
 */
final class DangerDeeds {

    static final List<Deed> LIST = List.of(
        Deed.of("kind_holen", "holt ein Kind nach Hause").at(Where.KIND_IN_GEFAHR).on(Section.values()).spontaneous()
            .priority(Priority.GEFAHR).lasts(30).when((mind, now) -> mind.adult()).urge("Kind in Gefahr", (mind, now) -> 40)
            .show(Show.NONE.says("Komm her! Schnell nach Hause!", "Rein mit dir, sofort!", "Hand geben. Wir gehen."))
            .act("kind_holen"),
        Deed.of("warnen", "schlägt Alarm").at(Where.GEFAHR).on(Section.values()).spontaneous().priority(Priority.GEFAHR)
            .lasts(20).feeds(Need.SICHERHEIT, -20).act("warnen"),
        Deed.of("entwarnung", "schaut, ob die Luft rein ist").at(Where.ENTWARNUNG).on(Section.values()).spontaneous()
            .priority(Priority.GEFAHR).lasts(6).feeds(Need.SICHERHEIT, 20)
            .show(Show.of(null).pose(Pose.UMSCHAUEN).sound("entity.villager.ambient")
                .says("Ist es weg?", "Ich hatte gar keine Angst. Fast.", "Man kann wieder atmen.")));

    private DangerDeeds() {
    }
}
