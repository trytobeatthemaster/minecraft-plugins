package io.github.trytobeatthemaster.serverplugin.rauchen;

/** Was ein Raucher gerade tut. */
enum Act {
    /** Zigarette herausholen und in den Mund stecken */
    TAKE,
    /** Flamme davor, eigene oder die vom anderen */
    LIGHT,
    /** Dem anderen Feuer geben */
    OFFER,
    /** Ziehen, die Glut leuchtet */
    DRAW,
    /** Kurz drin behalten */
    HOLD,
    /** Kopf heben und auspusten */
    EXHALE,
    TALK,
    COUGH,
    REST,
    /** Fallen lassen und austreten */
    STAMP;

    /** Die Zigarette steckt im Mund, sonst ist sie in der Hand. */
    boolean atMouth() {
        return this == TAKE || this == LIGHT || this == DRAW;
    }

    /** Helligkeit der Glut von 0 bis 1, progress läuft im selben Bereich. */
    float glow(float progress) {
        return switch (this) {
            case TAKE -> 0;
            case LIGHT -> progress < 0.5f ? 0 : 0.6f;
            case DRAW -> (float) Math.sin(Math.PI * Math.clamp(progress, 0.15f, 0.85f));
            case STAMP -> progress < 0.5f ? 0.2f : 0;
            default -> 0.2f;
        };
    }

    /** Wohin der Kopf nickt, in Grad, positiv ist nach unten. */
    float pitch(float progress) {
        return switch (this) {
            case TAKE -> 32;
            case LIGHT -> 14;
            case DRAW -> 4;
            case HOLD -> -2;
            case EXHALE -> -20;
            case TALK -> 4 + 5 * (float) Math.sin(progress * 8 * Math.PI);
            case COUGH -> 18 + 16 * (float) Math.abs(Math.sin(progress * 3 * Math.PI));
            case OFFER, REST -> 2;
            case STAMP -> 42;
        };
    }
}
