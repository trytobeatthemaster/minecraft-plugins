package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.List;
import java.util.UUID;

/** Was sich an einem Dorftag geändert hat. In der Nähe spielt die Welt es vor, in der Ferne setzt sie es nach. */
public sealed interface Change {

    String place();

    /** Ware kam an oder ging weg, etwa durch Arbeit, Handel oder Schaden. */
    record Moved(String place, Good good, int amount, String why) implements Change { }

    /** Die Tagesordnung hängt aus, Plätze sind abgesteckt. */
    record Posted(String place, List<String> works, List<Plot> pegs) implements Change { }

    record Decided(String place, String work, boolean accepted, List<Vote> votes, String text) implements Change { }

    record Built(String place, int loads, int left, List<UUID> crew) implements Change { }

    record Finished(String place, int building, int stage) implements Change { }

    record GaveUp(String place, String work) implements Change { }

    record Began(String place, String strand, String sign) implements Change { }

    record Ended(String place, String strand, String outcome) implements Change { }

    /** Wieder brauchbar oder für eine Weile geschlossen. */
    record Shut(String place, int building, int untilDay) implements Change { }

    record Told(String place, int entry, String kind, String text) implements Change { }

    record Ranked(String place, Rank rank) implements Change { }

    record Arrived(String place, UUID who) implements Change { }

    /** @param to leer, wenn nur der Koffer vor der Tür steht */
    record Leaving(String place, UUID who, String to) implements Change { }

    /** @param to leer, wenn es über Land ging, @param gave null, wenn dort dafür gearbeitet wurde */
    record Travelled(String place, String to, UUID who, Good gave, int given, Good got, int gotten) implements Change { }

    record Feasted(String place, String motto) implements Change { }

    /** Nur fürs Protokoll. */
    record Noted(String place, String text) implements Change { }
}
