package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.List;
import java.util.UUID;

/** Miteinander. */
final class SocialDeeds {

    private static final double HOT_NEWS = 40;
    private static final double FRESH_DAYS = 2;
    private static final double MOURNING_DAYS = 3;
    private static final double ANNOYED = -1.7;
    private static final double CLOSE = 15;
    private static final double DANGER_DAYS = 2;

    static final List<Deed> LIST = List.of(
        Deed.of("gruessen", "grüßt").spontaneous().lasts(3).feeds(Need.GESELLSCHAFT, 5).likes(Trait.GESELLIG, 2)
            .pair((mind, other) -> other.distance() < 6 && !mind.metToday(other.id())
                && mind.bonds().value(other.id()) > -15)
            .urge("Heute noch nicht gesehen", (mind, now) -> 35)
            .show(Show.of(null).pose(Pose.NICKEN).sound("entity.villager.yes")
                .says("Morgen!", "Auch schon wach?", "Na, alles heil?")),
        Deed.of("plaudern", "plaudert").lasts(16).feeds(Need.GESELLSCHAFT, 30).feeds(Need.SPASS, 10)
            .likes(Trait.GESELLIG, 2).gossip()
            .pair((mind, other) -> other.distance() < 24 && mind.bonds().value(other.id()) > -15)
            .show(Show.of(null).pose(Pose.NICKEN).sound("entity.villager.ambient")),
        Deed.of("mittagsrunde", "isst mit den anderen").at(Where.GLOCKE).on(Section.MITTAG).lasts(30).group(3, 6)
            .feeds(Need.SATT, 40).feeds(Need.GESELLSCHAFT, 30).likes(Trait.GESELLIG, 1).gossip()
            // Wer später einlädt, hält die anderen von der Arbeit ab
            .when((mind, now) -> now.time() < 6300).urge("Mittag", (mind, now) -> 25)
            .show(Show.of("bread").pose(Pose.RUNTER).sound("entity.generic.eat")
                .says("Mittag! Wer hat das Brot?")),
        Deed.of("klatschrunde", "erzählt Neuigkeiten").at(Where.GLOCKE).on(Section.VORMITTAG, Section.ABEND).lasts(24)
            .group(3, 5).feeds(Need.GESELLSCHAFT, 30).feeds(Need.SPASS, 25).likes(Trait.GESELLIG, 2).gossip()
            .when((mind, now) -> mind.memories().strongest(now.villageTime(), memory -> memory.isNews(now.villageTime())
                && memory.days(now.villageTime()) < FRESH_DAYS)
                .filter(memory -> memory.strength(now.villageTime()) >= HOT_NEWS).isPresent())
            .urge("Hat etwas zu erzählen", (mind, now) -> 30)
            .show(Show.of(null).pose(Pose.UMSCHAUEN).sound("entity.villager.ambient")
                .says("Kommt her, das glaubt ihr nicht!")),
        Deed.of("streit", "streitet").spontaneous().lasts(10).feeds(Need.GESELLSCHAFT, -5).bonds(-4)
            .leaves(Topic.STREIT, "{a} und {b} haben sich gestritten.")
            .pair((mind, other) -> other.distance() < 8 && mind.bonds().value(other.id()) < ANNOYED
                && !recently(mind, Topic.STREIT, null, 3) && !recently(mind, Topic.VERSOEHNUNG, other.id(), 3))
            .urge("Schon wieder der", (mind, now) -> 40)
            .show(Show.of(null).pose(Pose.NICKEN).sound("entity.villager.no").particle("angry_villager")),
        Deed.of("versoehnen", "verträgt sich wieder").spontaneous().lasts(12).feeds(Need.GESELLSCHAFT, 15).bonds(18)
            .leaves(Topic.VERSOEHNUNG, "{a} und {b} haben sich vertragen.").likes(Trait.GROSSZUEGIG, 2)
            .pair((mind, other) -> other.distance() < 24 && !recently(mind, Topic.VERSOEHNUNG, other.id(), 3)
                && recently(mind, Topic.STREIT, other.id(), 5) && !recently(mind, Topic.STREIT, other.id(), 0.6))
            .urge("Schlechtes Gewissen", (mind, now) -> 35)
            .show(Show.of("cookie").pose(Pose.RUNTER).sound("entity.villager.yes").particle("heart")),
        Deed.of("gabe", "bringt etwas zu essen vorbei").lasts(8).feeds(Need.SATT, 20).feeds(Need.GESELLSCHAFT, 10).bonds(3)
            .on(Section.VORMITTAG, Section.NACHMITTAG, Section.ABEND).likes(Trait.GROSSZUEGIG, 2)
            .pair((mind, other) -> other.distance() < 24 && mind.traits().get(Trait.GROSSZUEGIG) > 0
                && mind.bonds().value(other.id()) >= CLOSE)
            .urge("Teilt gern", (mind, now) -> 20)
            .show(Show.of("bread").pose(Pose.NICKEN).sound("entity.villager.yes").particle("heart")),
        Deed.of("singen", "singt mit den anderen").at(Where.GLOCKE).on(Section.ABEND).lasts(30).group(3, 6)
            .feeds(Need.SPASS, 40).feeds(Need.GESELLSCHAFT, 25).likes(Trait.ALBERN, 1).likes(Trait.GESELLIG, 1)
            .urge("Feierabend", (mind, now) -> 10)
            .show(Show.of(null).pose(Pose.HOCH).sound("block.note_block.bell").particle("note")
                .says("Alle zusammen! Ungefähr gleichzeitig.", "Wer singt die zweite Stimme? Keiner? Gut.")),
        Deed.of("abendwache", "hält Wache").at(Where.GLOCKE).on(Section.ABEND).lasts(35).group(2, 3)
            .feeds(Need.SICHERHEIT, 40).likes(Trait.MUTIG, 2).when(SocialDeeds::uneasy)
            .urge("Unruhige Zeiten", (mind, now) -> 25)
            .show(Show.of("lantern").pose(Pose.UMSCHAUEN).sound("block.lantern.place")
                .says("Heute kommt hier nichts durch.", "Zu zweit sieht man doppelt so wenig Gespenster.")),
        Deed.of("schippen", "fegt mit den anderen den Platz").at(Where.GLOCKE)
            .on(Section.VORMITTAG, Section.NACHMITTAG).lasts(22).group(2, 4).feeds(Need.SPASS, 20)
            .feeds(Need.GESELLSCHAFT, 20).likes(Trait.FLEISSIG, 2).when((mind, now) -> now.precipitation())
            .urge("Der Platz schneit zu", (mind, now) -> 20)
            .show(Show.of("brush").pose(Pose.WISCHEN).sound("block.snow.step").particle("snowflake")
                .says("Der Platz fegt sich nicht von allein.", "Zu viert ist es gleich viel Schnee.")),
        Deed.of("trauern", "trauert").spontaneous().at(Where.GLOCKE).on(Section.ABEND).lasts(25).feeds(Need.GESELLSCHAFT, 10)
            .likes(Trait.ALBERN, -1).when(SocialDeeds::mourns).urge("Trauer", (mind, now) -> 40)
            .show(Show.of("white_candle").pose(Pose.RUNTER).says("(schweigt)")));

    private SocialDeeds() {
    }

    /** @param other null: egal mit wem */
    private static boolean recently(Mind mind, Topic topic, UUID other, double days) {
        return mind.memories().all().stream().anyMatch(memory -> memory.topic() == topic
            && (other == null || other.equals(memory.who()) || other.equals(memory.whom())) && memory.hearsay() == 0
            && memory.days(mind.passedAt()) < days);
    }

    /** Es ist etwas passiert, oder ihm ist einfach mulmig. */
    static boolean uneasy(Mind mind, Situation now) {
        return uneasy(mind, now.villageTime());
    }

    static boolean uneasy(Mind mind, long villageTime) {
        return mind.needs().get(Need.SICHERHEIT) < 60 || mind.memories().strongest(villageTime, memory ->
            (memory.topic() == Topic.HILFE || memory.topic() == Topic.TOD || memory.topic() == Topic.RETTUNG)
                && memory.days(villageTime) < DANGER_DAYS).isPresent();
    }

    private static boolean mourns(Mind mind, Situation now) {
        return mind.memories().strongest(now.villageTime(), memory ->
            (memory.topic() == Topic.TOD || memory.topic() == Topic.TOETUNG) && memory.whom() != null
                && memory.days(now.villageTime()) < MOURNING_DAYS
                && mind.bonds().standing(memory.whom()).atLeast(Standing.BEFREUNDET)).isPresent();
    }
}
