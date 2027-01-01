package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.siedlung.leute.Townspeople;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Building;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Change;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Citizen;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Cradle;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Nudges;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Outside;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Project;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Realm;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Settlement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Herzschlag der Orte: Wann der nächste Dorftag fällig ist und wie viel vom heutigen schon zu sehen sein soll. Die Dorfzeit läuft nur,
 * solange jemand wirklich spielt, also wächst auch nur dann etwas.
 */
public final class Pulse {

    static final int DAY = 24_000;
    /** So lange dauert es, bis alles vom Tag in der Welt steht. Danach ist Feierabend, im Dunkeln baut niemand vor Zuschauern */
    static final int WORK = 11_000;
    private static final int MORNING = 3000;
    /** Wird es in der Welt nicht Morgen, etwa nach /time set, geht es spätestens dann trotzdem weiter */
    private static final int LATEST = 6000;
    private static final int POSTERS = 3;
    private static final int PACES = 50;
    /** Ab so vielen Bauten glaubt niemand, dass alle auf einmal weg sind */
    private static final int MANY = 4;

    private final Ledger.Book book;
    private final Realm realm;
    private final Townspeople people;
    private final Outside outside;
    /** Bauten, die in der Welt nicht zurückgenommen wurden */
    private final Function<String, Collection<Integer>> standing;
    private Nudges nudges = Nudges.NONE;
    private double tempo = 1;

    public Pulse(Ledger.Book book, Realm realm, Townspeople people, Outside outside, Function<String, Collection<Integer>> standing) {
        this.book = book;
        this.realm = realm;
        this.people = people;
        this.outside = outside;
        this.standing = standing;
    }

    public Realm realm() {
        return realm;
    }

    public void setNudges(Nudges nudges) {
        this.nudges = nudges;
    }

    /** Nur zum Vorführen, bis zum Neustart. */
    public void setTempo(double tempo) {
        this.tempo = Math.clamp(tempo, 1, 20);
    }

    public double tempo() {
        return tempo;
    }

    public boolean resting() {
        return book.resting;
    }

    public void rest(boolean resting) {
        book.resting = resting;
    }

    /** Der erste Ort ist gegründet. Tag 0 beginnt mit dem Morgen dieses Welttags. */
    public void begin(long now, int worldTime) {
        if (!book.founded) {
            book.founded = true;
            book.began = now - worldTime;
            book.reckoned = now;
            book.seen = now;
        }
    }

    /**
     * Oft aufrufen, etwa jede Sekunde.
     *
     * @param now       Dorfzeit
     * @param worldTime Tageszeit der Welt
     * @return was sich geändert hat, leer wenn kein Tag fällig war
     */
    public List<Change> tick(long now, int worldTime) {
        if (!book.founded) {
            return List.of();
        }
        long passed = Math.max(0, now - book.seen);
        book.seen = now;
        long later = book.resting ? passed : -(long) ((tempo - 1) * passed);
        book.began += later;
        book.reckoned += later;
        long late = now - book.began - (realm.state().lastDay() + 1L) * DAY;
        boolean due = late >= 0 && (tempo > 1 || worldTime < MORNING || late >= LATEST);
        // Steht die Dorfzeit, spielt gerade niemand wirklich
        return passed > 0 && !book.resting && due ? reckon(now) : List.of();
    }

    /** Rechnet den nächsten Tag sofort. Die übrige Zeit rückt mit, danach geht es im gewohnten Takt weiter. */
    public List<Change> advance(long now) {
        if (now - book.began < (realm.state().lastDay() + 1L) * DAY) {
            book.began -= DAY;
        }
        return reckon(now);
    }

    private List<Change> reckon(long now) {
        int day = realm.state().lastDay() + 1;
        Map<String, List<Goal>> morning = new LinkedHashMap<>();
        for (Settlement place : realm.state().places()) {
            match(place, day);
            people.mingle(place.citizens().stream().map(Citizen::id).toList(), day);
            Cradle.grown(place, people, day).forEach(id -> people.mind(id).grow());
            Cradle.birth(realm, place, people, day).ifPresent(parents -> place.join(people.born(place.id(), parents), day));
            morning.put(place.id(), realm.goals(place.id()));
        }
        List<Change> changes = realm.day(day, outside, nudges);
        for (Settlement place : realm.state().places()) {
            Ledger.Page page = book.page(place.id());
            page.shift = new Shift(morning.get(place.id()), realm.goals(place.id()));
            page.crew = new ArrayList<>();
            page.site = 0;
            page.visited = false;
        }
        changes.forEach(this::note);
        book.reckoned = now;
        return changes;
    }

    private void match(Settlement place, int day) {
        List<UUID> living = place.citizens().stream().map(Citizen::id).filter(people::lives).toList();
        List<Integer> known = place.buildings().stream().map(building -> building.number()).toList();
        Collection<Integer> stands = standing.apply(place.id());
        // Weiß die Welt von gar nichts mehr, fehlt eher eine Datei als eine ganze Stadt
        boolean lost = known.size() >= MANY && known.stream().noneMatch(stands::contains);
        realm.reconcile(place.id(), living, lost ? known : stands, day);
    }

    private void note(Change change) {
        Ledger.Page page = book.page(change.place());
        switch (change) {
            case Change.Built built -> {
                page.crew = new ArrayList<>(built.crew());
                Project project = realm.state().find(change.place()).project();
                page.site = project == null ? 0 : project.number();
            }
            // Kommt nach Built: Woran heute gebaut wurde, ist fertig, und das nächste Vorhaben ist noch nicht dran
            case Change.Finished finished -> page.site = finished.building();
            case Change.Decided decided -> {
                page.posters.addFirst(decided.text());
                if (page.posters.size() > POSTERS) {
                    page.posters.removeLast();
                }
            }
            default -> { }
        }
    }

    /** So viel vom heutigen Tag soll schon zu sehen sein, 0 bis 1. */
    public double share() {
        return Math.clamp((book.seen - book.reckoned) / (double) WORK, 0, 1);
    }

    /** Der letzte Tag, von dem alles in der Welt zu sehen ist. */
    public int shown() {
        return realm.state().lastDay() - (share() < 1 ? 1 : 0);
    }

    /** Was jetzt in der Welt stehen soll. */
    public List<Goal> goals(String place) {
        return book.page(place).shift.at(share());
    }

    /** Ein Spieler hat geholfen: Heute Abend steht mehr als am Morgen gedacht. */
    public void helped(String place) {
        Ledger.Page page = book.page(place);
        page.shift = new Shift(page.shift.morning(), realm.goals(place));
    }

    /** Ein Admin hat diesen Bau zurückgenommen. Der Ort vergisst ihn sofort und baut dort vielleicht einmal etwas anderes. */
    public void takenBack(String place, int building) {
        Settlement town = realm.state().find(place);
        realm.reconcile(place, town.citizens().stream().map(Citizen::id).toList(),
            town.buildings().stream().map(Building::number).filter(number -> number != building).toList(), realm.state().lastDay());
        Ledger.Page page = book.page(place);
        page.shift = new Shift(without(page.shift.morning(), building), without(page.shift.evening(), building));
    }

    /** Ab dem nächsten Dorftag wächst der Ort so schnell. Was heute noch entsteht, wird fertig. */
    public void setPace(String place, Ledger.PaceChange change) {
        realm.state().find(place).setPace(change.to());
        List<Ledger.PaceChange> known = book.page(place).paces;
        known.add(change);
        if (known.size() > PACES) {
            known.removeFirst();
        }
    }

    private static List<Goal> without(List<Goal> goals, int building) {
        return goals.stream().filter(goal -> goal.number() != building).toList();
    }

    /** Der Ort steht jetzt so da, wie er gerechnet ist, etwa nach der Gründung. */
    public void settle(String place) {
        book.page(place).shift = Shift.resting(realm.goals(place));
    }
}
