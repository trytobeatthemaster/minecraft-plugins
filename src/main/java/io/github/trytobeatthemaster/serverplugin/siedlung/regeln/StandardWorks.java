package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.List;

/** Die mitgelieferten Bauten. Kosten in Lasten: Holz, Stein, Wolle, Metall. */
final class StandardWorks {

    private static final Gives NONE = Gives.NOTHING;
    private static final String OWN = Portrait.OWN;
    private static final Gives TRADE = NONE.beds(1).work(Job.HANDWERK, 1);

    static final List<Work> ALL = List.of(
        Work.of("haus", Craft.HAUS, 9,
            stage("das Haus", 12, 8, 2, 0, NONE.beds(3), Rank.WEILER),
            stage("das Obergeschoss", 8, 2, 2, 0, NONE.beds(5), Rank.DORF),
            stage("der Steingiebel", 4, 16, 0, 0, NONE.beds(5).mood(1).effect(Effect.FEST, 1), Rank.DORF)),
        Work.of("feldhof", Craft.FELDHOF, 13,
            stage("der Feldhof", 8, 2, 0, 0, NONE.work(Job.BAUER, 1), Rank.WEILER),
            stage("der zweite Acker/zweiten Acker", 8, 2, 0, 0, NONE.work(Job.BAUER, 2), Rank.WEILER),
            stage("die Scheune", 8, 2, 0, 0, NONE.work(Job.BAUER, 3), Rank.WEILER)),
        Work.of("steg", Craft.STEG, 9,
            stage("der Steg", 10, 2, 1, 0, NONE.work(Job.FISCHER, 1), Rank.WEILER),
            stage("der lange Steg/langen Steg", 10, 2, 1, 0, NONE.work(Job.FISCHER, 2), Rank.WEILER),
            stage("die Räucherhütte", 10, 2, 1, 0, NONE.work(Job.FISCHER, 3), Rank.WEILER)).only(Nature.HAFEN),
        Work.of("schaeferei", Craft.SCHAEFEREI, 11,
            stage("die Schäferei", 8, 2, 0, 0, NONE.work(Job.HIRTE, 1), Rank.WEILER),
            stage("die Winterweide", 8, 2, 0, 0, NONE.work(Job.HIRTE, 2), Rank.DORF)),
        Work.of("holzplatz", Craft.HOLZPLATZ, 11,
            stage("der Holzplatz", 6, 2, 0, 0, NONE.work(Job.HOLZ, 1), Rank.WEILER),
            stage("die Sägegrube", 6, 2, 0, 0, NONE.work(Job.HOLZ, 2), Rank.WEILER),
            stage("der Trockenschuppen", 6, 2, 0, 0, NONE.work(Job.HOLZ, 3), Rank.DORF)),
        Work.of("steinbruch", Craft.STEINBRUCH, 12,
            stage("der Steinbruch", 8, 0, 0, 0, NONE.work(Job.STEIN, 1), Rank.WEILER),
            stage("die untere Sohle/unteren Sohle", 8, 0, 0, 0, NONE.work(Job.STEIN, 2), Rank.WEILER),
            stage("der Hebekran", 8, 0, 0, 0, NONE.work(Job.STEIN, 3), Rank.DORF)),
        Work.of("stollen", Craft.STOLLEN, 7,
            stage("der Stollen", 10, 4, 0, 0, NONE.work(Job.METALL, 1), Rank.WEILER),
            stage("der Seitengang", 10, 4, 0, 0, NONE.work(Job.METALL, 2), Rank.DORF)).only(Nature.BERG, Nature.BURG),
        Work.of("backhaus", Craft.BACKHAUS, 9,
            stage("das Backhaus", 8, 12, 0, 1, NONE.work(Job.BAECKER, 1), Rank.WEILER),
            stage("der Ofen mit zwei Türen", 4, 16, 0, 1,
                NONE.work(Job.BAECKER, 1).mood(1).effect(Effect.OFEN, 1).effect(Effect.FEST, 1), Rank.DORF),
            stage("der Laden mit Bänken", 10, 10, 2, 1,
                NONE.work(Job.BAECKER, 2).mood(2).effect(Effect.OFEN, 1).effect(Effect.FEST, 1), Rank.GROSSES_DORF))
            .most(1, Work.MANY),
        Work.of("schmiede", Craft.SCHMIEDE, 9,
            stage("die Schmiede", 8, 12, 0, 1, NONE.work(Job.SCHMIED, 1), Rank.WEILER),
            stage("die große Esse/großen Esse", 4, 16, 0, 1,
                NONE.work(Job.SCHMIED, 1).effect(Effect.WERKZEUGPFLEGE, 1).effect(Effect.FEST, 1), Rank.DORF))
            .most(1, Work.MANY),
        Work.of("lager", Craft.LAGER, 11,
            stage("das Lagerhaus", 14, 8, 0, 0, NONE.room(30), Rank.WEILER),
            stage("der Speicherboden", 12, 6, 0, 0, NONE.room(60), Rank.DORF),
            stage("der Keller unter dem Lager", 6, 16, 0, 0, NONE.room(90), Rank.GROSSES_DORF)).most(1, Work.MANY),
        Work.of("markt", Craft.MARKT, 13,
            stage("der Markt", 8, 2, 3, 0, NONE.work(Job.HAENDLER, 1).mood(1), Rank.WEILER),
            stage("der Karrenstall", 12, 12, 0, 1, NONE.work(Job.HAENDLER, 1).mood(1).effect(Effect.KARREN, 1), Rank.DORF),
            stage("das Waaghaus", 6, 18, 0, 2,
                NONE.work(Job.HAENDLER, 1).mood(2).effect(Effect.KARREN, 2).effect(Effect.FEST, 1), Rank.GROSSES_DORF))
            .most(1, Work.MANY),
        Work.of("stube", Craft.STUBE, 11,
            stage("die Stube", 14, 10, 4, 0, NONE.mood(5).effect(Effect.TREFFPUNKT, 1), Rank.WEILER),
            stage("die kleine Bühne/kleinen Bühne", 12, 10, 4, 0,
                NONE.mood(7).effect(Effect.TREFFPUNKT, 2).effect(Effect.FEST, 1), Rank.DORF),
            stage("die Gästekammer", 12, 14, 4, 0,
                NONE.beds(2).mood(8).effect(Effect.TREFFPUNKT, 2).effect(Effect.FEST, 1), Rank.GROSSES_DORF))
            .most(1, Work.MANY),
        Work.of("brunnen", Craft.BRUNNEN, 5,
            stage("der Brunnen", 2, 8, 0, 0, NONE.effect(Effect.WASSER, 1), Rank.WEILER),
            stage("der Löschteich", 2, 16, 0, 0, NONE.mood(1).effect(Effect.WASSER, 2), Rank.DORF)).most(1, Work.MANY),
        Work.of("laternen", Craft.LATERNEN, 0,
            stage("die Laternenreihe", 3, 2, 0, 1, NONE.effect(Effect.LICHT, 1), Rank.WEILER)).most(8, Work.MANY),
        Work.of("weg", Craft.WEG, 0,
            stage("das Wegstück", 0, 10, 0, 0, NONE.effect(Effect.WEG, 1), Rank.WEILER)).most(16, Work.MANY),
        Work.of("wachturm", Craft.WACHTURM, 7,
            stage("der Wachturm", 10, 14, 0, 0, NONE.effect(Effect.WARNUNG, 1), Rank.WEILER),
            stage("die Glockenstube", 6, 14, 0, 2, NONE.mood(1).effect(Effect.WARNUNG, 2).effect(Effect.FEST, 1),
                Rank.GROSSES_DORF)).most(1, Work.MANY),
        wall(),
        ornament("bank", "die Bank unter dem Baum", 5, 3, 0, 0),
        ornament("lichterbaum", "der Lichterbaum", 6, 2, 2, 1),
        ornament("schneemann", "der Schneemann mit Zylinder", 3, 0, 3, 0),
        ornament("vogelhaus", "das Vogelhaus", 6, 0, 1, 0),
        ornament("sonnenuhr", "die Sonnenuhr", 0, 9, 0, 1),
        ornament("teppichleine", "die Teppichleine", 3, 0, 5, 0),
        ornament("kraeutergarten", "der Kräutergarten", 6, 4, 0, 0),
        ornament("tor", "das Tor mit Tannenkranz", 6, 6, 1, 0),
        special("badehaus", 11, stage("das Badehaus", 12, 18, 3, 1, NONE.mood(4), Rank.DORF),
            stage("der Dampfraum", 8, 16, 2, 2, NONE.mood(6).effect(Effect.FEST, 1), Rank.GROSSES_DORF))
            .with("Warm werden nach der Arbeit im Schnee.", Spot.LOCKER, OWN),
        special("glockenhaus", 7, stage("das Glockenhaus", 8, 20, 0, 3,
            NONE.mood(3).effect(Effect.WARNUNG, 1).effect(Effect.FEST, 1), Rank.DORF))
            .with("Warnt bei Nebel und läutet zum Fest.", Spot.HOEHE, "turmhaus"),
        special("wichtelpost", 7, stage("die Wichtelpost", 10, 8, 3, 0, NONE.mood(2).effect(Effect.POST, 1), Rank.DORF))
            .with("Briefe annehmen und meistens zustellen.", Spot.PLATZFRONT, OWN),
        special("schlittenbahn", 13, stage("die Schlittenbahn", 16, 6, 2, 0, NONE.mood(4), Rank.DORF))
            .with("Schlittenfahren, für Kinder und solche, die es bleiben.", Spot.RAND, OWN)
            .only(Nature.BERG, Nature.WALD, Nature.BURG),
        special("laternenturm", 13, stage("das Leuchtfeuer", 10, 14, 0, 0, NONE.mood(2).effect(Effect.LICHT, 1), Rank.DORF),
            stage("der Laternenturm", 8, 22, 1, 2, NONE.mood(4).effect(Effect.LICHT, 2).effect(Effect.WARNUNG, 1),
                Rank.GROSSES_DORF)).with("Weist Booten den Weg.", Spot.WASSERKANTE, OWN).only(Nature.HAFEN),
        special("buecherstube", 9, stage("die Bücherstube", 14, 12, 3, 0, NONE.mood(3), Rank.DORF))
            .with("Lesen, vorlesen und aufschreiben.", Spot.PLATZFRONT, "turmhaus"),
        special("kapelle", 9, stage("die Kapelle der Stillen Nacht", 8, 20, 2, 1,
            NONE.mood(3).effect(Effect.FEST, 1), Rank.DORF))
            .with("Ein stiller Ort, weit zu sehen.", Spot.HOEHE, "kapelle"),
        landmark("werft", "die Werft", "die Werfthalle", "die Helling", "das Dock", "das Leuchtfeuer der Werft")
            .with("Baut und flickt Boote.", Spot.WASSERKANTE, OWN).only(Nature.HAFEN),
        landmark("grosser_stollen", "der Große Stollen/Großen Stollen", "das Stollentor", "die Pfeilerhalle",
            "das Förderrad", "die Laternengalerie")
            .only(Nature.BERG),
        landmark("saegewerk", "das Sägewerk", "das Wasserrad", "die Sägehalle",
            "das Stapelhaus", "der große Lichterbaum/großen Lichterbaum")
            .only(Nature.WALD),
        landmark("burg", "die Burg", "der Torbau", "der Palas", "der Bergfried", "die Ringmauer").only(Nature.BURG),
        landmark("muehle", "die Mühle", "der Mühlenberg", "der Mühlenturm", "das Flügelkreuz", "der Kornspeicher")
            .only(Nature.MARKT),
        // Nur im Startort: Läden und Werkstätten mit einer Kammer darüber, und was ein Hafen ohne Steinmauer braucht
        trade("kramladen", stage("der Kramladen", 10, 6, 2, 0, TRADE, Rank.WEILER), "das Schaufenster")
            .with("Nägel, Knöpfe und alles andere.", Spot.PLATZFRONT, "laden"),
        trade("seilerei", stage("die Seilerei", 12, 4, 2, 0, TRADE, Rank.WEILER), "der Seilgang"),
        trade("boettcherei", stage("die Böttcherei", 12, 6, 0, 1, TRADE, Rank.WEILER), "der Fassschuppen"),
        trade("segelmacherei", stage("die Segelmacherei", 10, 4, 5, 0, TRADE, Rank.WEILER), "der Trockenboden"),
        trade("schreinerei", stage("die Schreinerei", 14, 6, 0, 0, TRADE, Rank.WEILER), "der Holzboden"),
        trade("korbflechterei", stage("die Korbflechterei", 12, 4, 1, 0, TRADE, Rank.WEILER), "der Weidenschuppen"),
        trade("lebkuchenkueche", stage("die Lebkuchenküche", 8, 10, 1, 0, TRADE, Rank.WEILER), "die Gewürzkammer")
            .with("Lebkuchen, das ganze Jahr.", Spot.PLATZFRONT, "laden"),
        trade("kerzenzieherei", stage("die Kerzenzieherei", 8, 8, 2, 0, TRADE, Rank.WEILER), "die Wachskammer")
            .with("Kerzen für dunkle Abende.", Spot.PLATZFRONT, "laden"),
        trade("spielzeugwerkstatt", stage("die Spielzeugwerkstatt", 14, 4, 2, 0, TRADE, Rank.WEILER), "der Malboden")
            .with("Spielzeug aus Holz.", Spot.PLATZFRONT, "laden"),
        trade("naehstube", stage("die Nähstube", 10, 6, 4, 0, TRADE, Rank.WEILER), "die Stoffkammer")
            .with("Mützen, Decken und Flicken.", Spot.PLATZFRONT, "laden"),
        special("wartehalle", 9, stage("die Wartehalle", 12, 8, 0, 1, NONE.mood(2), Rank.DORF))
            .with("Warten auf Bahn und Boot, mit Ofen.", Spot.RAND, OWN).onlyInStartPlace(),
        special("rathaus", 11, stage("das Rathaus", 16, 18, 2, 1, NONE.mood(3).effect(Effect.FEST, 1), Rank.GROSSES_DORF))
            .with("Ein Dach für den Rat und den Stadtplan.", Spot.PLATZFRONT, "rathaus").onlyInStartPlace(),
        Work.of("palisade", Craft.MAUER, 0,
            stage("das Tor an der Landstraße", 12, 6, 0, 1, NONE.effect(Effect.SCHUTZ, 1), Rank.DORF),
            stage("die Palisade am Waldrand", 16, 2, 0, 0, NONE.effect(Effect.SCHUTZ, 2), Rank.DORF),
            stage("das zweite Tor/zweiten Tor", 12, 6, 0, 1, NONE.effect(Effect.SCHUTZ, 3), Rank.GROSSES_DORF))
            .called("die Palisade").with("Tor und Pfahlzaun an den Landstraßen.", Spot.RAND, OWN).most(1, 1)
            .onlyInStartPlace(),
        // Anlagen: Stück für Stück, jedes an seiner Stelle im Stadtplan
        harbour("kaimauer", 8, stage("die Kaimauer", 2, 12, 0, 0, NONE.mood(1), Rank.WEILER),
            stage("das Kaipflaster mit Pollern", 4, 8, 1, 1, NONE.mood(1).effect(Effect.LICHT, 1), Rank.DORF)),
        harbour("hafenkran", 1, stage("der Hafenkran", 14, 6, 1, 1, NONE.mood(1), Rank.DORF),
            stage("der große Tretkran/großen Tretkran", 10, 8, 2, 2, NONE.mood(2).effect(Effect.KARREN, 1), Rank.GROSSES_DORF)),
        harbour("netzplatz", 3, stage("der Netzplatz", 5, 0, 3, 0, NONE, Rank.WEILER)),
        harbour("mole", 4, stage("die Mole", 2, 16, 0, 0, NONE, Rank.DORF)),
        special("speicher", 11, stage("der Speicher", 16, 10, 0, 1, NONE.room(20), Rank.DORF),
            stage("der Speicherboden mit Ladebalken", 12, 6, 1, 1, NONE.room(40), Rank.GROSSES_DORF))
            .with("Waren trocken lagern, gleich am Wasser.", Spot.WASSERKANTE, "lager").most(2, 8).only(Nature.HAFEN),
        defence("wachfeuer", 3, stage("das Wachfeuer", 4, 3, 0, 0, NONE.effect(Effect.WARNUNG, 1), Rank.WEILER)),
        defence("landtor", 4, stage("das Landtor", 12, 6, 0, 1, NONE.effect(Effect.SCHUTZ, 1), Rank.DORF),
            stage("der Torturm", 12, 10, 0, 1, NONE.effect(Effect.SCHUTZ, 1).effect(Effect.WARNUNG, 1), Rank.GROSSES_DORF),
            stage("der steinerne Torfuß/steinernen Torfuß", 2, 20, 0, 0, NONE.effect(Effect.SCHUTZ, 2).effect(Effect.WARNUNG, 1), Rank.STADT)),
        defence("wallstueck", 24, stage("das Stück Palisade", 12, 3, 0, 0, NONE, Rank.DORF),
            stage("der Wehrgang", 10, 2, 0, 0, NONE, Rank.GROSSES_DORF),
            stage("der steinerne Fuß/steinernen Fuß", 2, 20, 0, 0, NONE.effect(Effect.FEST, 1), Rank.STADT)),
        defence("wehrturm", 8, stage("das Wachgerüst", 10, 4, 0, 0, NONE.effect(Effect.WARNUNG, 1), Rank.DORF),
            stage("der Wehrturm", 10, 18, 0, 1, NONE.effect(Effect.WARNUNG, 1).effect(Effect.FEST, 1), Rank.GROSSES_DORF)),
        ornament("innenhof", "der Hof mit Linde und Bank", 4, 4, 0, 0).with("Gemeinsamer Hof hinter den Häusern.", Spot.ANLAGE, OWN).most(6, Work.MANY));

    private StandardWorks() {
    }

    private static Stage stage(String noun, int wood, int stone, int wool, int metal, Gives gives, Rank rank) {
        return new Stage(Noun.of(noun), new Cost(wood, stone, wool, metal), gives, rank);
    }

    private static Work wall() {
        Stage[] stages = new Stage[8];
        String[] names = {"die Nordmauer", "das Nordtor", "die Westmauer", "der Eckturm", "die Ostmauer",
            "das Südtor", "der Wehrgang", "die Südmauer"};
        for (int i = 0; i < stages.length; i++) {
            stages[i] = stage(names[i], 4, 16, 0, 0, NONE.effect(Effect.SCHUTZ, i + 1).effect(Effect.FEST, 1), Rank.DORF);
        }
        return Work.of("mauer", Craft.MAUER, 0, stages).called("die Mauer").most(1, Work.MANY);
    }

    /** Gibt es an jedem Hafen, dessen Plan es vorsieht. */
    private static Work harbour(String id, int most, Stage... stages) {
        return Work.of(id, Craft.HAFENANLAGE, 0, stages).most(most, Work.MANY).only(Nature.HAFEN);
    }

    private static Work defence(String id, int most, Stage... stages) {
        Work work = Work.of(id, Craft.MAUER, 0, stages).most(most, Work.MANY);
        return work.with(work.portrait().purpose(), Spot.ANLAGE, OWN);
    }

    private static Work ornament(String id, String noun, int wood, int stone, int wool, int metal) {
        return Work.of(id, Craft.SCHMUCK, 0, stage(noun, wood, stone, wool, metal, NONE.mood(1), Rank.WEILER))
            .most(1, Work.MANY);
    }

    private static Work trade(String id, Stage first, String second) {
        return Work.of(id, Craft.GEWERBE, 9, first,
            stage(second, 10, 8, 0, 0, NONE.beds(1).work(Job.HANDWERK, 2).mood(1), Rank.STADT)).most(1, 1).onlyInStartPlace();
    }

    /** Besondere Bauten sind selten: nur einer je Ort, höchstens zwei in der Welt. */
    private static Work special(String id, int size, Stage... stages) {
        return Work.of(id, Craft.BESONDERES, size, stages).most(1, 2);
    }

    private static Work landmark(String id, String noun, String first, String second, String third, String fourth) {
        Stage[] stages = new Stage[4];
        String[] names = {first, second, third, fourth};
        for (int i = 0; i < stages.length; i++) {
            stages[i] = stage(names[i], 20, 20, 2, 2,
                NONE.mood(i + 1).effect(Effect.WAHRZEICHEN, i + 1).effect(Effect.FEST, 1), Rank.GROSSES_DORF);
        }
        return Work.of(id, Craft.WAHRZEICHEN, 21, stages).called(noun).most(1, Work.MANY);
    }
}
