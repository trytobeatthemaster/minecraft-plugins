package io.github.trytobeatthemaster.serverplugin.auftrag;

/**
 * Rückmeldung an den Auftraggeber.
 *
 * @param figure Kennung der Figur, leer wenn es die ganze Gruppe betrifft
 * @param step   um welchen Schritt es geht, ab 1
 * @param reason null, wenn es keinen braucht
 * @param text   Marke, Name des Ersatzes oder leer
 */
public record Report(String assignment, String figure, String role, Kind kind, int step, Reason reason, String text) {

    public enum Kind {
        STEP_DONE, MARK, STEP_FAILED, PAUSED, RESUMED,
        /** Jemand anders hat die Rolle übernommen oder sie fällt weg. */
        RECAST,
        DONE, FAILED
    }

    /** Danach kommt zu dieser Figur, bei leerer Kennung zur ganzen Gruppe, nichts mehr. */
    public boolean last() {
        return kind == Kind.DONE || kind == Kind.FAILED;
    }

    /** Eine Zeile zum Lesen. */
    public String sentence() {
        String who = figure.isEmpty() ? "Gruppe" : role.isEmpty() || role.equals(figure) ? figure : figure + " (" + role + ")";
        String why = reason == null ? "" : ": " + reason.text();
        return who + switch (kind) {
            case STEP_DONE -> " hat Schritt " + step + " geschafft";
            case MARK -> " meldet " + text;
            case STEP_FAILED -> " lässt Schritt " + step + " aus" + why;
            case PAUSED -> " macht Pause bei Schritt " + step + why;
            case RESUMED -> " macht weiter bei Schritt " + step;
            case RECAST -> text.isEmpty() ? " fällt aus, niemand springt ein" + why : " fällt aus, " + text + " übernimmt" + why;
            case DONE -> " ist fertig";
            case FAILED -> " hört bei Schritt " + step + " auf" + why;
        };
    }
}
