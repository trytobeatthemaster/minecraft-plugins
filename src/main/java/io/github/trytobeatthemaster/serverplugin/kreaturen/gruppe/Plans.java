package io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe;

import static io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Role.*;

import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.GroupRun.Result;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Phase.Goal;
import java.util.List;

/** Alle Ereignisse. Ein weiteres braucht meist nur einen weiteren Plan. */
public final class Plans {

    public static final GroupPlan FESTIVAL = new GroupPlan("fest", "Lichterfest", true, 48, 14, 30, List.of(
        Phase.of("einladung", "Einladung", 45).hint("Kommt alle zur Glocke, es gibt Kekse!")
            .order(Order.GATHER, HOST, GUEST).order(Order.PLAY, CHILD).order(Order.WATCH, GUARD)
            .with(Feature.CHIMES).build(),
        Phase.of("lichter", "Lichter", 90).hint("Klickt die Laternen an, dann leuchten sie!")
            .order(Order.GATHER, HOST, GUEST).order(Order.PLAY, CHILD).order(Order.WATCH, GUARD)
            .with(Feature.LANTERNS).build(),
        Phase.of("tanz", "Tanz: Springt im Kreis mit!", 120).hint("Jetzt wird getanzt. Ja, auch du.")
            .order(Order.DANCE, HOST, GUEST, CHILD).order(Order.WATCH, GUARD)
            .with(Feature.LANTERNS, Feature.MUSIC).build(),
        Phase.of("wichteln", "Wichteln", 60).hint("Wirf etwas in die Mitte, gleich wird getauscht.")
            .order(Order.GATHER, HOST, GUEST).order(Order.PLAY, CHILD).order(Order.WATCH, GUARD)
            .with(Feature.LANTERNS, Feature.SWAP).build(),
        Phase.of("abschluss", "Abschluss", 45).hint("Schön war's. Wer räumt auf?")
            .order(Order.GATHER, HOST, GUEST, CHILD).order(Order.WATCH, GUARD)
            .with(Feature.LANTERNS, Feature.FIREWORKS).end(Result.SUCCESS).build()));

    public static final GroupPlan RAID = new GroupPlan("raub", "Der Geschenkeraub", false, 64, 24, 30, List.of(
        Phase.of("drohbrief", "Läutet die Glocke, wenn ihr euch traut", 90)
            .hint("Läutet die Glocke, wenn ihr euch traut.")
            .goal(Goal.ANSWER).onTimeout("deko")
            .spawn("frostling", MESSENGER, 1, 0, 1)
            // Ohne Befehl erschlüge der Golem den Boten, bevor der Brief da ist
            .order(Order.DELIVER, MESSENGER).order(Order.WATCH, GUARD)
            .with(Feature.LETTER, Feature.DECORATION).build(),
        Phase.of("vorbereitung", "Gleich kommt die Bande", 30).hint("Sie kommen von %richtung%!")
            .order(Order.HIDE, HOST, GUEST, CHILD).order(Order.DEFEND, GUARD).order(Order.LEAVE, MESSENGER)
            .with(Feature.TREASURE, Feature.HORN).build(),
        Phase.of("welle1", "Welle 1", 120).hint("Haltet die Träger auf!")
            .goal(Goal.DEFEAT).onLost("jubel")
            .spawn("frostling", CARRIER, 1, 1, 4).spawn("frostling", HARASSER, 1, 1, 5)
            .spawn("saisonkraft", ARCHER, 1, 1, 4)
            .order(Order.HIDE, HOST, GUEST, CHILD).order(Order.DEFEND, GUARD).order(Order.LEAVE, MESSENGER)
            .order(Order.STEAL, CARRIER).order(Order.FIGHT, HARASSER, ARCHER)
            .with(Feature.TREASURE).build(),
        Phase.of("pause", "Kurze Pause", 20).hint("Kurze Pause. Durchatmen, essen, lachen.")
            .onLost("jubel")
            .order(Order.HIDE, HOST, GUEST, CHILD).order(Order.DEFEND, GUARD).order(Order.LEAVE, MESSENGER)
            .order(Order.STEAL, CARRIER).order(Order.FIGHT, HARASSER, ARCHER)
            .with(Feature.TREASURE, Feature.BREAD).build(),
        Phase.of("welle2", "Welle 2: Hauptmann Griesgram", 160).hint("Achtung, Hauptmann Griesgram kommt selbst!")
            .goal(Goal.DEFEAT).onLost("jubel").end(Result.SUCCESS)
            .spawn("griesgram", CAPTAIN, 1, 0, 1).spawn("saisonkraft", ARCHER, 1, 1, 5)
            .spawn("frostling", CARRIER, 1, 1, 4).spawn("frostling", HARASSER, 0, 1, 4)
            .order(Order.HIDE, HOST, GUEST, CHILD).order(Order.DEFEND, GUARD).order(Order.LEAVE, MESSENGER)
            .order(Order.STEAL, CARRIER).order(Order.FIGHT, CAPTAIN, HARASSER, ARCHER)
            .with(Feature.TREASURE).build(),
        // Nur über Umwege erreichbar: niemand läutet, oder alle Geschenke sind weg
        Phase.of("deko", "Die Bande holt sich die Deko", 45).hint("Nicht schon wieder die Deko!")
            .goal(Goal.DEFEAT).end(Result.DECLINED)
            .spawn("frostling", CARRIER, 3, 0, 3)
            .order(Order.STEAL, CARRIER).order(Order.LEAVE, MESSENGER)
            .with(Feature.DECORATION).build(),
        Phase.of("jubel", "Alles weg", 5).hint("Alles weg. Immerhin gibt es Socken.")
            .order(Order.CHEER, CAPTAIN, ARCHER, CARRIER, HARASSER).order(Order.HIDE, HOST, GUEST, CHILD)
            .end(Result.FAILURE).build()));

    public static final List<GroupPlan> ALL = List.of(FESTIVAL, RAID);

    /** Mit dieser Phase beginnt der Geschenkeraub, wenn die Spieler ihn selbst angemeldet haben. */
    public static final String RAID_ANNOUNCED = "vorbereitung";

    private Plans() {
    }

    /** So viele Geschenke liegen beim Geschenkeraub an der Glocke. */
    public static int gifts(int players) {
        return Math.clamp(players + 1, 3, 6);
    }

    /** Weniger Gegner auf einmal wären kein Raub mehr. */
    public static final int MIN_FOES = 3;

    public static double captainHealth(int players) {
        return Math.clamp(30 + 10L * players, 40, 80);
    }

    /** Ab vier Spielern kommt die Bande von zwei Seiten. */
    public static int directions(int players) {
        return players < 4 ? 1 : 2;
    }
}
