package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.List;
import java.util.Map;

/** Rund um den Beruf. Die Arbeit selbst macht Vanilla. */
final class WorkDeeds {

    private static final Show PLAIN = Show.of(null).pose(Pose.NICKEN).says("Viel zu tun. Theoretisch.");

    private static final String OWN_CRAFT = "Gehört zum Beruf";
    /** Tageszeit, ab der man sich auf den Weg macht */
    private static final int SETTING_OUT = 1200;

    /** Werkzeug, Klang und Spruch je Beruf. */
    private static final Map<String, Show> CRAFTS = Map.ofEntries(
        craft("farmer", "iron_hoe", "block.crop.break", "Wächst. Langsam."),
        craft("fisherman", "cod", "entity.fishing_bobber.splash", "Riecht frisch. Relativ."),
        craft("shepherd", "shears", "ui.loom.take_result", "Blau war aus."),
        craft("fletcher", "arrow", "block.wood.hit", "Gerade genug gerade."),
        craft("librarian", "book", "item.book.page_turn", "Psst."),
        craft("cartographer", "filled_map", "ui.cartography_table.take_result", "Norden war gestern noch da."),
        craft("cleric", "potion", "block.brewing_stand.brew", "Das soll so blubbern."),
        craft("armorer", "iron_ingot", "block.anvil.use", "Beulen gehören dazu."),
        craft("weaponsmith", "iron_sword", "block.grindstone.use", "Scharf. Autsch."),
        craft("toolsmith", "iron_pickaxe", "block.smithing_table.use", "Hält ewig. Mindestens bis Montag."),
        craft("butcher", "porkchop", "block.smoker.smoke", "Noch ein bisschen Rauch."),
        craft("leatherworker", "leather", "item.armor.equip_leather", "Das gibt noch nach."),
        craft("mason", "brick", "ui.stonecutter.take_result", "Passt. Mit Gewalt."));

    static final List<Deed> LIST = List.of(
        Deed.of("werkschau", "arbeitet").at(Where.ARBEIT).on(Section.VORMITTAG, Section.MITTAG, Section.NACHMITTAG)
            .lasts(12).feeds(Need.SPASS, 5).likes(Trait.FLEISSIG, 1).beside()
            .when((mind, now) -> now.atWork()).urge("Am Arbeitsplatz", (mind, now) -> 40)
            .show(WorkDeeds::craft),
        Deed.of("arbeitsweg", "geht zur Arbeit").at(Where.ARBEIT).on(Section.MORGEN).spontaneous().lasts(3).before(2)
            .feeds(Need.SPASS, 5).when((mind, now) -> now.employed() && !now.atWork() && now.time() > SETTING_OUT)
            .urge("Gleich fängt die Arbeit an", (mind, now) -> 40)
            .show(mind -> craft(mind).carry().says("Dann wollen wir mal.", "Die Arbeit macht sich ja nicht selbst.",
                "Einer muss es ja tun.")),
        Deed.of("feldgang", "sieht nach den Pflanzen").at(Where.FELD).before(3).on(Section.MORGEN, Section.VORMITTAG)
            .jobs("farmer").lasts(40).feeds(Need.SPASS, 15).likes(Trait.FLEISSIG, 1).urge(OWN_CRAFT, (mind, now) -> 20)
            .show(Show.of("wheat_seeds").carry().says("Diese hier ist beleidigt.", "Wächst. Glaube ich.",
                "Reden hilft. Den Pflanzen auch.")).act("feldgang"),
        Deed.of("tiere_besuchen", "zählt die Tiere").at(Where.WEIDE).before(4).jobs("shepherd", "butcher", "leatherworker")
            .lasts(12).feeds(Need.SPASS, 15).urge(OWN_CRAFT, (mind, now) -> 20).show(Show.of("wheat").carry()).act("tiere"),
        Deed.of("golem_pflegen", "flickt den Golem").at(Where.GOLEM).before(3).spontaneous()
            .jobs("armorer", "weaponsmith", "toolsmith").lasts(25).feeds(Need.SICHERHEIT, 20)
            .urge("Der Golem hat Risse", (mind, now) -> 40)
            .show(Show.of("iron_ingot").carry().says("Halt still. Das kitzelt nur.", "Wie neu. Von Weitem.",
                "Nicht wackeln!")).act("golem"),
        Deed.of("vorlesen", "liest Kindern vor").at(Where.GLOCKE).on(Section.MITTAG, Section.ABEND).jobs("librarian")
            .lasts(35).group(2, 6).forChildren().feeds(Need.SPASS, 30).feeds(Need.GESELLSCHAFT, 25)
            .urge("Kinder sind da", (mind, now) -> 20)
            .show(mind -> mind.adult() ? Show.of("book").pose(Pose.RUNTER).sound("item.book.page_turn")
                .says("Setzt euch! Heute kommt der Drache.", "Wo waren wir? Beim Schaf mit dem Hut.")
                : Show.of(null).pose(Pose.HOCH)),
        Deed.of("gegend_zeichnen", "zeichnet eine Karte").at(Where.AUSSICHT).jobs("cartographer").lasts(20)
            .feeds(Need.SPASS, 25).urge(OWN_CRAFT, (mind, now) -> 20).when((mind, now) -> !now.storm())
            .show(Show.of("spyglass").then("map").pose(Pose.UMSCHAUEN).sound("item.spyglass.use")
                .says("Der Berg war gestern noch links.", "Hier unten steht dann: Drachen.", "Norden ist da. Oder da.")),
        Deed.of("angeln", "angelt").at(Where.UFER).before(3).jobs("fisherman").lasts(30).feeds(Need.RUHE, 25)
            .feeds(Need.SPASS, 10).urge(OWN_CRAFT, (mind, now) -> 20).when((mind, now) -> !now.storm())
            .show(Show.of("fishing_rod").carry().sound("entity.fishing_bobber.splash").particle("splash")
                .says("Fast!", "Der war so groß. Mindestens.", "Psst. Er überlegt noch.")),
        Deed.of("krankenbesuch", "bringt jemandem Medizin").jobs("cleric").spontaneous().lasts(12)
            .pair((mind, other) -> other.poorly() && other.distance() < 32).feeds(Need.GESELLSCHAFT, 10)
            .likes(Trait.GROSSZUEGIG, 1).urge("Jemandem geht es schlecht", (mind, now) -> 25)
            .show(Show.of("potion").carry().particle("heart").says("Trink. Frag nicht, was drin ist.",
                "Schmeckt furchtbar. Hilft also.")).act("uebergabe"),
        Deed.of("lieferung", "liefert etwas aus").on(Section.VORMITTAG, Section.NACHMITTAG).lasts(8)
            .pair((mind, other) -> other.adult() && other.distance() < 24).feeds(Need.GESELLSCHAFT, 15)
            .likes(Trait.FLEISSIG, 1).when((mind, now) -> now.employed()).urge("Bestellung", (mind, now) -> 15)
            .show(mind -> craft(mind).carry().says("Wie bestellt. Fast.", "Bezahlen kannst du später. Also gleich.",
                "Vorsicht, frisch.")).act("uebergabe"));

    private WorkDeeds() {
    }

    static Show craft(Mind mind) {
        return CRAFTS.getOrDefault(mind.profession(), PLAIN);
    }

    private static Map.Entry<String, Show> craft(String profession, String tool, String sound, String line) {
        return Map.entry(profession, Show.of(tool).pose(Pose.RUNTER).sound(sound).says(line));
    }
}
