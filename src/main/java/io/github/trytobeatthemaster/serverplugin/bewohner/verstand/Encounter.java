package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

/**
 * Ordnet ein, was gerade geschieht: Zu welcher Ebene gehört es, und zählt es wirklich? Eine Stelle für alle, damit
 * Ausprobieren im Kreativmodus und Befehle nie Gedächtnis oder Freundschaft verändern.
 *
 * @param cause   wodurch
 * @param mode    Spielmodus des Spielers, null ohne Spieler
 * @param home    in der Survival-Welt
 * @param playing in einem Minispiel
 * @param target  wer getroffen, angeklickt oder betroffen ist
 * @param claim   wem die Figur oder der Ort gerade gehört
 * @param probe   Probelauf eines Admins
 */
public record Encounter(Cause cause, Mode mode, boolean home, boolean playing, Target target, Claim claim, boolean probe) {

    public enum Cause {
        /** Klick, Schlag, Wurf, Abgabe durch einen Spieler */
        HANDELN,
        /** Befehl, Konsole, MCP, Befehlsblock */
        BEFEHL,
        /** Monster, Sturz, Feuer */
        WELT
    }

    public enum Mode { UEBERLEBEN, ABENTEUER, KREATIV, ZUSCHAUER }

    public enum Target { BEWOHNER, VANILLA, FREMD }

    /** Rang von oben nach unten: Das Ereignis bekommt einen Klick zuerst, dann der Alltag. */
    public enum Claim { EREIGNIS, KEINER }

    public enum Level { EREIGNIS, ALLTAG, KEINE }

    /** Darf etwas dauerhaft verändern. */
    public boolean counts() {
        return home && !probe && switch (cause) {
            case HANDELN -> !playing && (mode == Mode.UEBERLEBEN || mode == Mode.ABENTEUER);
            case WELT -> true;
            case BEFEHL -> false;
        };
    }

    /** Wer darauf antwortet. Immer genau einer. */
    public Level level() {
        if (mode == Mode.ZUSCHAUER || playing) {
            return Level.KEINE;
        }
        if (claim != Claim.KEINER) {
            return Level.EREIGNIS;
        }
        return cause == Cause.BEFEHL || !home || target != Target.BEWOHNER ? Level.KEINE : Level.ALLTAG;
    }
}
