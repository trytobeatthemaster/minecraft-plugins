package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.UUID;

/** Ein offener Faden. Er steht von Anfang an vollständig fest, ein Anstoß ersetzt höchstens einzelne Felder. */
final class Tale {

    String strand;
    int began;
    int due;
    UUID one;
    UUID other;
    int building;
    /** Kennung eines anderen Orts, sonst leer */
    String neighbor = "";
    /** Welche der beiden guten Antworten es wird, gilt auch ohne Anstoß */
    String motive = "";
    /** Von Spielern beseitigte Vorzeichen */
    int averted;
    boolean offered;
    boolean nudged;
}
