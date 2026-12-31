package io.github.trytobeatthemaster.serverplugin.auftrag;

/** Warum etwas nicht geht, ruht oder vorbei ist. */
public enum Reason {
    // Ablehnung
    BUSY("hat schon etwas Wichtigeres zu tun"),
    UNABLE("kann das nicht"),
    REFUSES("will das nicht"),
    // Pause
    ASLEEP("schläft"),
    TRADING("handelt gerade"),
    DANGER("bringt sich in Sicherheit"),
    TALKING("redet gerade mit jemandem"),
    WORLD_PAUSED("wartet, bis alle wieder normal spielen"),
    // Ende
    UNREACHABLE("kommt dort nicht hin"),
    TARGET_GONE("findet das Ziel nicht mehr"),
    NOTHING_LEFT("findet nichts davon"),
    TIME_UP("hat es in der Zeit nicht geschafft"),
    CANCELLED("wurde abberufen"),
    REPLACED("hat einen neuen Auftrag"),
    RELOADED("wurde durch ein Neuladen unterbrochen"),
    DIED("ist tot"),
    LOST("ist nicht mehr da"),
    BROKEN("hat sich verheddert, der Fehler steht im Server-Log");

    private final String text;

    Reason(String text) {
        this.text = text;
    }

    /** Satz ohne Namen davor. */
    public String text() {
        return text;
    }

    /** Die Figur selbst fällt aus, jemand anders kann übernehmen. */
    public boolean dropsOut() {
        return this == DIED || this == LOST || this == REPLACED;
    }
}
