package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.Town;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import java.util.Optional;

/** Ein Bau aus Sicht der Baustellen: was er werden soll, was sich die Welt darüber merkt und wer gerade daran arbeitet. */
final class Project {

    /** So lange ruht ein Bauplatz, auf dem es nicht ging, in Ticks. */
    static final int RETRY = 5 * 60 * 20;
    /** Nach so vielen vergeblichen Fragen nach einem Platz wird nichts mehr daraus */
    static final int HOPELESS = 4;

    final Town town;
    final int building;
    /** null, wenn das Soll ihn nicht mehr nennt oder noch nie genannt hat */
    Goal goal;
    /** null vor dem ersten Spatenstich */
    Deed deed;
    /** null, solange nicht vergeben */
    Parcel parcel;
    Yard yard;
    Pegs pegs;
    /** Es wird gerade vermessen und gezeichnet. */
    boolean planning;
    /** Die Notizen in den Chunks passen zur Datei. Nach jedem Start einmal zu prüfen. */
    boolean checked;
    /** Ein Chunk zeigt nicht, was laut Datei dort steht: der Server ist abgestürzt. */
    boolean torn;
    /** Es fehlt etwas, das ausgebessert wird. */
    boolean mending;
    /** So viel, dass ein Tag dafür nicht reicht. */
    boolean damaged;
    /** Die Datei ist kaputt. Dann bleibt alles, wie es ist, sonst entstünde auf dem Haus ein zweites. */
    boolean broken;
    int restUntil;
    /** So oft hintereinander gab es keinen Bauplatz, oder er taugte nichts */
    int refused;
    /** Zuletzt gemeldeter Grund, damit das Protokoll nicht vollläuft */
    String trouble;

    Project(Town town, int building) {
        this.town = town;
        this.building = building;
    }

    /** Nie begonnen und kein Platz zu finden. Der Ort soll ihn vergessen und neu planen, sonst wartet er für immer. */
    boolean isHopeless() {
        return deed == null && refused >= HOPELESS;
    }

    boolean isIdle() {
        return yard == null && !planning;
    }

    /** Was jetzt zu tun ist. share ist 0, solange noch Material fehlt. */
    Optional<Look.Wish> wish() {
        if (deed != null && deed.doing() == Deed.Doing.BAUT) {
            double share = goal == null ? 0 : torn ? 1 : deed.share(goal);
            return Optional.of(new Look.Wish(deed.target(), share));
        }
        if (deed != null && deed.doing() == Deed.Doing.STEHT && torn) {
            return Optional.of(new Look.Wish(deed.target(), 1));
        }
        if (goal == null || broken || deed != null && !deed.isOurs()) {
            return Optional.empty();
        }
        return (deed == null ? Look.NOTHING : deed.standing()).toward(goal);
    }

    /** Bis zu diesem Anteil darf die offene Baustelle gehen. */
    double share() {
        return mending || yard.deed().isLeaving() ? 1 : wish().map(Look.Wish::share).orElse(0.0);
    }
}
