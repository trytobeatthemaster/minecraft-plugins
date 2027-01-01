package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Was vom Stadtentwurf gerade offen ist. Gezählt wird an den Häusern, einen zweiten Fortschritt gibt es nicht. */
final class Intents {

    private static final int LONGEST_CHAIN = 12;

    private final Today today;
    private final Settlement place;
    private final List<Intent> all;

    Intents(Today today) {
        this.today = today;
        place = today.place;
        all = place.plan.intents();
    }

    /** Erledigt, gestrichen oder nicht mehr möglich. Dann wartet auch niemand mehr darauf. */
    boolean settled(Intent intent) {
        return place.dropped.contains(intent.id()) || done(intent) >= intent.count() || impossible(intent);
    }

    /** Der Bau ist unbekannt und ruht, oder es stehen schon so viele davon, wie der Ort haben darf. */
    private boolean impossible(Intent intent) {
        Work work = today.realm.catalog().find(intent.work()).orElse(null);
        if (work == null || !work.fits(place)) {
            return true;
        }
        return intent.raising() ? step(intent) > (ruined(intent) ? 1 : 0) + work.stages().size() - 1 || targets(intent).isEmpty()
            : place.buildings.stream().filter(building -> building.work().equals(work.id())).count() >= work.perPlace()
                || today.realm.count(work) >= work.perWorld();
    }

    private int done(Intent intent) {
        return (int) (intent.raising()
            ? targets(intent).stream().filter(building -> steps(building) >= step(intent)).count()
            : tagged(intent.id()).count());
    }

    private Stream<Building> tagged(String id) {
        return place.buildings.stream().filter(building -> building.intents.contains(id));
    }

    /** Häuser, um die es beim Ausbau geht: die des ersten Vorhabens der Kette. */
    private List<Building> targets(Intent intent) {
        return tagged(root(intent)).toList();
    }

    private String root(Intent intent) {
        String id = intent.raises();
        for (int i = 0; i < LONGEST_CHAIN; i++) {
            Intent before = find(id);
            if (before == null || !before.raising()) {
                break;
            }
            id = before.raises();
        }
        return id;
    }

    /** Der wievielte Schritt am selben Haus es ist. */
    private int step(Intent intent) {
        int step = 1;
        for (Intent before = find(intent.raises()); before != null && before.raising() && step < LONGEST_CHAIN;
             before = find(before.raises())) {
            step++;
        }
        return step;
    }

    private static int steps(Building building) {
        return (building.mended ? 1 : 0) + building.stage() - 1;
    }

    private boolean ruined(Intent intent) {
        return targets(intent).stream().anyMatch(building -> building.ruin || building.mended);
    }

    private Intent find(String id) {
        return all.stream().filter(intent -> intent.id().equals(id)).findFirst().orElse(null);
    }

    /**
     * Vorhaben der Stufe, auf die der Ort gerade hinarbeitet, und alles davor. Zuerst, was zur nächsten Stufe noch fehlt, dann Wichtiges, sonst nach
     * Laune des Orts.
     */
    List<Intent> open() {
        return all.stream().filter(intent -> intent.phase() > 0 && intent.phase() <= place.rank.ordinal() + 1)
            .filter(this::wanted)
            .filter(intent -> intent.when() != Intent.When.NACHBAR || !today.realm.others(place).isEmpty())
            .filter(intent -> !isWaiting(intent))
            .sorted(Comparator.comparing((Intent intent) -> !leadsUp(intent)).thenComparingInt(Intent::phase).thenComparing(Intent::weight)
                .thenComparing(intent -> today.luck.roll("vorhaben" + intent.id()))).toList();
    }

    private boolean leadsUp(Intent intent) {
        return today.realm.catalog().find(intent.work()).filter(work -> Ranks.leadsUp(today, work)).isPresent();
    }

    /** Was nur bei Bedarf entsteht, hält niemanden auf. Unbekannte Kennungen auch nicht. */
    private boolean outOfTheWay(String id) {
        Intent before = find(id);
        return before == null || before.when() != Intent.When.IMMER || settled(before) || before.phase() == 0 && done(before) > 0;
    }

    private boolean wanted(Intent intent) {
        return !settled(intent) && done(intent) + underway(intent.id()) < intent.count();
    }

    private int underway(String id) {
        return (int) place.underway().stream().filter(project -> id.equals(project.motion().intent())).count();
    }

    /**
     * Das Vorhaben, das dieser Bau erfüllt, egal wer ihn wollte. Zuerst zählt, was dran ist, dann auch Späteres: Wer heute ein
     * Haus braucht, baut es gleich dort, wo eins vorgesehen ist.
     */
    Optional<Intent> fulfilledBy(Options.Pick pick) {
        return open().stream().filter(intent -> matches(intent, pick)).findFirst()
            .or(() -> all.stream().filter(intent -> intent.phase() > 0 && wanted(intent)
                && !(isStaked(intent) && isWaiting(intent)) && matches(intent, pick)).findFirst());
    }

    private boolean isWaiting(Intent intent) {
        return !intent.after().stream().allMatch(this::outOfTheWay);
    }

    /** Hat es seinen Platz in einer Anlage, am Ende einer Mole zum Beispiel? */
    private boolean isStaked(Intent intent) {
        return place.plan.lots().stream().anyMatch(lot -> lot.spot() == Spot.ANLAGE && lot.intent().equals(intent.id()));
    }

    /** Dieser Bau gehört in eine Anlage, von der das Stück davor noch fehlt. Das Leuchtfeuer stünde sonst allein im Wasser. */
    boolean tooEarly(Work work) {
        return !another(work) && all.stream().anyMatch(intent -> intent.phase() > 0 && !intent.raising() && intent.work().equals(work.id())
            && wanted(intent) && isStaked(intent) && isWaiting(intent));
    }

    /** Was den Ort ausmacht oder in eine Anlage gehört, entsteht auch im vollen Ort noch: Sein Platz ist dafür aufgehoben. */
    boolean reserved(Work work) {
        return open().stream().anyMatch(intent -> !intent.raising() && intent.work().equals(work.id())
            && (intent.weight() == Intent.Weight.KERN && place.plan.lots().stream().anyMatch(lot -> lot.intent().equals(intent.id()))
                || isStaked(intent)));
    }

    boolean matches(Intent intent, Options.Pick pick) {
        if (!intent.work().equals(pick.work().id())) {
            return false;
        }
        if (!intent.raising()) {
            return pick.target() == 0;
        }
        return targets(intent).stream()
            .anyMatch(building -> building.number() == pick.target() && steps(building) + 1 == step(intent));
    }

    /** Ein weiterer Bau dieser Art ist vorgesehen, auch wenn der erste noch wachsen könnte. */
    boolean another(Work work) {
        return open().stream().anyMatch(intent -> !intent.raising() && intent.work().equals(work.id()));
    }

    /** Nennt der Entwurf diesen Bau überhaupt, egal für wann? */
    boolean foreseen(Work work) {
        return all.stream().anyMatch(intent -> intent.work().equals(work.id()));
    }

    /** Ist der Bauplatz noch jemandem versprochen? */
    boolean promised(Lot lot) {
        Intent intent = find(lot.intent());
        return intent != null && !settled(intent);
    }

    /** Beim dritten Nein ist Schluss. Was den Ort ausmacht, wird nur verschoben. */
    void refused(String id, int times) {
        all.stream().filter(intent -> intent.id().equals(id) && times >= 3 && intent.weight() != Intent.Weight.KERN)
            .forEach(intent -> place.dropped.add(id));
    }
}
