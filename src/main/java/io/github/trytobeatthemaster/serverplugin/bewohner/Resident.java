package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.auftrag.Agenda;
import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deed;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Village;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Will;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;

/** Ein geladener Villager. Erst mit {@link #mind} und der Einstufung BEWOHNER lebt er auf. */
public final class Resident {

    static final String UNCHECKED = "noch nicht geprüft";
    private static final int FORGET_FOE = 3 * 20;
    private static final int WARN_PAUSE = 60 * 20;
    private static final int CALM_AFTER = 15 * 20;
    /** So lange läuft Vanilla nach einem Treffer davon */
    private static final int PANIC = 5 * 20;

    private final Villager villager;
    private final Stagehand hand;
    private final Will will = new Will();
    Mind mind;
    Village village;
    Handling handling = Handling.VANILLA;
    /** Warum er so eingestuft ist, für den Admin */
    String verdict = UNCHECKED;
    boolean checked;
    boolean loading;
    boolean near;
    /** Raubzug in der Nähe, einmal je Sekunde geprüft */
    boolean raid;
    /** Vanilla hat Vorrang oder jemand anderes führt ihn */
    boolean held;
    /** Trägt gerade etwas bei sich, ohne etwas vorzuhaben */
    boolean carries;
    /** Wer ihn im laufenden Auftrag angesprochen hat, der ist dort mit "spieler" gemeint. Sonst null */
    UUID companion;
    /** Frühestens dann bleibt er wieder für jemanden stehen, der ihn ansieht */
    long attendAt;
    /** Einmal gesuchter Platz vor der Haustür, gehört zum Bett an homeOf */
    Point door;
    Point homeOf;
    /** Gegner, den er gerade sieht */
    private Mob foe;
    private long foeAt = Long.MIN_VALUE / 2;
    private long warnedAt = Long.MIN_VALUE / 2;
    /** Hatte Grund zur Sorge und noch nicht nachgesehen, ob es vorbei ist */
    private boolean shaken;
    Agenda agenda;
    OrderBody body;
    /** Sein Platz im Kreis, solange der Auftrag läuft */
    Location seat;
    /** Nach einem Auftrag weit weg geht er erst einmal zurück */
    boolean homeward;
    /** Nach einer Gefahr traut er sich erst dann wieder hinaus, 0 wenn nichts war */
    long calmAt;
    /** Dann sieht er sich im Auftrag wieder nach nahen Gegnern um */
    long peerAt;
    /** Nachts ist niemand bei ihm: Der Auftrag ruht, und er geht schlafen */
    boolean offDuty;
    private long hurtAt = Long.MIN_VALUE / 2;
    /** Mit wem er gerade spricht und bis wann, gilt nur zusammen mit partnerUntil */
    Player partner;
    int partnerUntil;
    /** Das Gespräch hält gerade seinen Auftrag an */
    boolean pausesForPartner;
    /** Solange er pausiert: spätestes Ende. Danach: frühestens die nächste Pause */
    int pauseAgainAt;
    int spokeAt = -1000;
    int replyAt;
    private Body.Act act;
    /** Wofür act läuft: ALLTAG und TREFFEN gehören dem Willen, alles andere hat jemand übernommen */
    private Priority priority = Priority.FREI;
    private Consumer<Reason> ended = reason -> { };

    Resident(Villager villager, Stagehand hand) {
        this.villager = villager;
        this.hand = hand;
    }

    public Villager villager() {
        return villager;
    }

    public Mind mind() {
        return mind;
    }

    public Will will() {
        return will;
    }

    public Stagehand hand() {
        return hand;
    }

    public Village village() {
        return village;
    }

    public Handling handling() {
        return handling;
    }

    /** Ein Spieler ist so nah, dass er ihm zusehen kann. */
    public boolean near() {
        return near;
    }

    public boolean alive() {
        return mind != null && handling == Handling.BEWOHNER && villager.isValid();
    }

    // ---------------------------------------------------------------- Gefahr

    void see(Mob seen, long now) {
        if (seen != null) {
            foe = seen;
            foeAt = now;
            shaken = true;
        } else if (now - foeAt > FORGET_FOE) {
            foe = null;
        }
    }

    /** Gegner, den er gerade sieht, sonst null. */
    public Mob foe() {
        return foe;
    }

    void hurt() {
        hurtAt = Residents.now();
    }

    boolean panics(long now) {
        return now - hurtAt < PANIC;
    }

    public void warned() {
        warnedAt = Residents.now();
    }

    /** Sieht einen Gegner, vor dem er noch nicht gewarnt hat. */
    boolean alarmed(long now) {
        return foe != null && now - warnedAt > WARN_PAUSE;
    }

    /** Der Gegner ist seit Kurzem weg. */
    boolean relieved(long now) {
        return shaken && foe == null && now - foeAt > CALM_AFTER && now - foeAt < CALM_AFTER + WARN_PAUSE;
    }

    void calm() {
        shaken = false;
    }

    /** Mitte des Blocks in seiner Welt. */
    public Location location(Point point) {
        return new Location(villager.getWorld(), point.x() + 0.5, point.y(), point.z() + 0.5);
    }

    public Priority priority() {
        return agenda != null && agenda.current() != null ? Priority.AUSGELIEHEN : priority;
    }

    /** Vanilla hat gerade Vorrang oder jemand anderes führt ihn. */
    public boolean held() {
        return held;
    }

    /** Was er gerade von sich aus tut, null wenn nichts. */
    public Deed deed() {
        Choice choice = will.current();
        return act == null || choice == null || !priority().above(Priority.FREI) || priority().above(Priority.TREFFEN) ? null : choice.deed();
    }

    /** Hätte Zeit für eine Verabredung. */
    boolean sociable(long now, boolean working) {
        return !priority().above(Priority.TREFFEN) && will.sociable(now, working);
    }

    /** Nach dem Ende eines Auftrags, falls gerade nichts Eigenes läuft. */
    void releaseIdle() {
        if (act == null) {
            hand.release();
        }
    }

    public Body.Act act() {
        return act;
    }

    void play(Body.Act next, Priority priority, Consumer<Reason> ended) {
        stop(Reason.REPLACED);
        act = next;
        this.priority = priority;
        this.ended = ended;
    }

    /** Beendet, was er gerade zeigt, und gibt ihn an Vanilla zurück. reason null: fertig geworden. */
    void stop(Reason reason) {
        if (act != null) {
            Body.Act stopping = act;
            Consumer<Reason> tell = ended;
            act = null;
            ended = why -> { };
            priority = Priority.FREI;
            stopping.stop();
            hand.release();
            tell.accept(reason);
        }
    }
}
