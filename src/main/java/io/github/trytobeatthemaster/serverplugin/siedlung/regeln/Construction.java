package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/** Vom Beschluss bis zum Richtfest. */
final class Construction {

    private static final double LEARNS = 0.5;
    private static final double MASTER = 4;

    private final Today today;
    private final Settlement place;
    private final Project project;

    Construction(Today today) {
        this.today = today;
        place = today.place;
        project = place.project;
    }

    /** Morgens: Wer baut, fehlt an seiner Aufgabe. */
    void callCrew() {
        if (project == null || project.phase != Project.Phase.BAU || place.foodDays() < 1 || paused() || !place.grows()) {
            return;
        }
        if (today.person(project.master) == null) {
            project.master = today.best(this::fit, person -> person.citizen().skill * 10 + person.trait(Trait.FLEISSIG)).id();
        }
        today.crew.add(project.master);
        List<Today.Person> helpers = new ArrayList<>(today.adults().stream().filter(this::fit)
            .filter(person -> !person.id().equals(project.master) && place.feud(person.id(), project.master).isEmpty()).toList());
        helpers.sort(Comparator.comparingInt(this::eager).reversed());
        helpers.stream().limit(Numbers.HELPERS).forEach(person -> today.crew.add(person.id()));
    }

    private boolean fit(Today.Person person) {
        return person.citizen().sickUntil <= today.day;
    }

    private int eager(Today.Person person) {
        int eager = person.trait(Trait.FLEISSIG) + (project.inFavor.contains(person.id()) ? 1 : 0)
            - (project.against.contains(person.id()) ? 1 : 0);
        return eager + Standing.of(today.bond(person.id(), project.master)).ordinal() - Standing.FREMD.ordinal();
    }

    /** In der Ferne ruht der Bau, sobald das nächste Vorhaben halb fertig ist. Nach zwei Abenden geht er langsam weiter. */
    private boolean paused() {
        return !today.visited && place.unseen >= 1 && today.day - place.lastFinished < Numbers.UNSEEN_EVERY
            && project.left <= cost(today, project).total() / 2;
    }

    static Cost cost(Today today, Project project) {
        return today.realm.cost(today.place, project.motion());
    }

    /** So viel davon braucht das Vorhaben, für das gerade gesammelt wird. */
    static int need(Today today, Good good) {
        Project project = today.place.gathering();
        return project == null ? 0 : cost(today, project).of(good) - project.donated(good);
    }

    void run() {
        if (project == null || !place.grows()) {
            return;
        }
        if (project.phase == Project.Phase.SAMMELN) {
            collect();
            return;
        }
        // Für das nächste Haus wird das Material schon hingelegt
        if (!place.waiting.isEmpty() && supplied(place.waiting.getFirst())) {
            pay(place.waiting.getFirst());
        }
        if (!today.crew.isEmpty()) {
            build();
        }
    }

    private boolean supplied(Project project) {
        Cost cost = cost(today, project);
        return project.phase == Project.Phase.BAU || Stream.of(Cost.GOODS).allMatch(good -> supplied(cost, project, good));
    }

    private boolean supplied(Cost cost, Project project, Good good) {
        int need = cost.of(good) - project.donated(good);
        // Ein Acker gegen den Hunger darf an den Heizvorrat. Sonst sucht jeder Essen, und niemand holt das Holz dafür
        boolean hungry = place.growth == Growth.STARTORT && project.motion().lack() == Lack.SATT;
        int spare = good == Good.HOLZ && need > 0 && place.store.level(good) < 0.8 && !hungry ? today.reserve() : 0;
        return need <= 0 || place.store.get(good) >= need + spare;
    }

    private void collect() {
        Cost cost = cost(today, project);
        boolean ready = true;
        for (Good good : Cost.GOODS) {
            boolean enough = supplied(cost, project, good);
            ready &= enough;
            if (!enough && today.day - project.since > Numbers.SCARCE_AFTER) {
                place.missed = good;
            }
        }
        int waited = today.day - project.since;
        if (ready) {
            pay(project);
        } else if (waited >= Numbers.GIVE_UP_AFTER) {
            giveUp();
        }
    }

    /** Wächst der Ort schneller, kommt von allem, worauf ein Bau wartet, mehr herein als sonst. Für Essen und Werkzeug gilt das nicht. */
    void fetchMore() {
        Project next = place.gathering();
        if (next == null) {
            return;
        }
        Cost cost = cost(today, next);
        for (Good good : Cost.GOODS) {
            int extra = place.bonus("baustoff " + good.name(), today.gained(good));
            if (!supplied(cost, next, good)) {
                int missing = cost.of(good) - next.donated(good) + (good == Good.HOLZ ? today.reserve() : 0) - place.store.get(good);
                today.add(good, Math.min(extra, missing), "eilig geholt");
            }
        }
    }

    private void pay(Project project) {
        if (project.phase == Project.Phase.BAU) {
            return;
        }
        Cost cost = cost(today, project);
        for (Good good : Cost.GOODS) {
            today.take(good, Math.max(0, cost.of(good) - project.donated(good)), "verbaut");
        }
        project.phase = Project.Phase.BAU;
        project.buildingSince = today.day;
    }

    private void giveUp() {
        for (Good good : Cost.GOODS) {
            today.add(good, project.donated(good), "zurück ins Lager");
        }
        today.realm.counters().add(Counters.What.AUFGEGEBEN);
        today.changes.add(new Change.GaveUp(place.id(), project.work()));
        place.project = null;
        place.nextCouncil = today.day + Numbers.REST_DAYS;
    }

    private void build() {
        int hauled = 0;
        for (UUID id : today.crew) {
            boolean grudging = project.against.contains(id) && !id.equals(project.master);
            hauled += grudging ? Numbers.GRUDGING_LOADS : today.hurries() ? Growth.LOADS_PER_DAY : Numbers.LOADS_PER_DAY;
        }
        haul(place.paced("bau", hauled));
    }

    private void haul(int loads) {
        project.left -= loads;
        today.changes.add(new Change.Built(place.id(), loads, Math.max(0, project.left), List.copyOf(today.crew)));
        if (project.left > 0) {
            return;
        }
        int spare = place.pace() > Settlement.NORMAL_PACE ? -project.left : 0;
        finish();
        if (spare > 0) {
            place.nextProject();
        }
        if (place.project != null && place.project.phase == Project.Phase.BAU) {
            // Wo es schnell geht, ist der Tag mit einem Richtfest noch nicht zu Ende
            place.project.master = project.master;
            new Construction(today).haul(spare);
        }
    }

    private void finish() {
        Motion motion = project.motion();
        Work work = today.realm.work(motion.work());
        boolean mended = Realm.mends(place, motion);
        Building building;
        if (motion.newBuilding()) {
            Plot plot = motion.plot() == null ? new Plot(0, 0, 0) : motion.plot();
            building = place.found(project.number(), work.id(), 1, plot.x(), plot.z(), today.day);
            building.lot = plot.lot();
        } else {
            building = place.building(motion.target()).orElse(null);
            if (building == null) {
                giveUp();
                return;
            }
            if (mended) {
                building.ruin = false;
                building.mended = true;
            } else {
                building.raise();
            }
            building.built = today.day;
        }
        if (!motion.intent().isEmpty()) {
            building.intents.add(motion.intent());
        }
        building.builders = new ArrayList<>(today.crew);
        if (motion.newBuilding()) {
            baptize(building, work);
        }
        Citizen master = place.citizen(project.master).orElseThrow();
        String flaw = botch(building, master);
        today.crew.forEach(id -> place.citizen(id).ifPresent(citizen ->
            citizen.skill = Math.min(MASTER, citizen.skill + (id.equals(project.master) ? LEARNS : LEARNS / 5))));
        place.history.add(Options.key(new Options.Pick(work, motion.target(), motion.stage())));
        place.lastFinished = today.day;
        place.lastNew = motion.newBuilding() ? today.day : place.lastNew;
        if (!today.hurries()) {
            place.nextCouncil = today.day + Numbers.REST_DAYS + place.rank.ordinal();
        }
        if (motion.ordered()) {
            // Eine Anordnung überspringt die Abstimmung, aber nicht die Zeit, die sie sonst gekostet hätte
            place.nextCouncil = Math.max(place.nextCouncil, project.since + Numbers.USUAL_ROUND);
        }
        place.unseen++;
        place.project = null;
        today.changes.add(new Change.Finished(place.id(), building.number(), building.stage()));
        party(building);
        report(building, motion, work, flaw, mended);
    }

    private void baptize(Building building, Work work) {
        if (!project.wishedName.isEmpty()) {
            building.name = "„" + project.wishedName + "“";
        } else if (work.craft() == Craft.HAUS) {
            Today.Person first = today.best(person -> person.citizen().home == 0, person -> person.citizen().since);
            Today.Person owner = first != null ? first : today.person(project.motion().speaker());
            building.name = owner == null ? "" : "von " + owner.name();
        }
    }

    /** Harmlos und liebenswert: Die Funktion bleibt, die Tür sitzt nur einen Block zu hoch. */
    private String botch(Building building, Citizen master) {
        if (!today.realm.work(building).land()
            || !today.luck.chance("pfusch", Math.max(0.08, 0.28 - 0.05 * master.skill))) {
            return "";
        }
        List<Phrases.Frame> flaws = Phrases.of("pfusch");
        building.flaw = flaws.isEmpty() ? "schief" : today.luck.pick("pfuschart", flaws).text();
        return building.flaw;
    }

    private void party(Building building) {
        boolean cookies = place.store.get(Good.KEKSE) * 2 >= place.heads();
        today.take(Good.KEKSE, place.heads(), "Richtfest");
        for (UUID id : today.everyone()) {
            today.folk.felt(id, Need.SPASS, cookies ? 30 : 10);
        }
        today.mark(building.flaw.isEmpty() ? Trace.Kind.BAU : Trace.Kind.PFUSCH, Folk.Moment.BAU, project.master,
            project.motion().speaker(), building.number(), today.realm.noun(building).the());
        place.traces.set(place.traces.size() - 1, withLessWeight(place.traces.getLast()));
    }

    // Ein Bau allein soll nicht das Motto des Fests werden
    private static Trace withLessWeight(Trace trace) {
        return new Trace(trace.incident(), trace.kind(), trace.one(), trace.other(), trace.building(), trace.day(), 15);
    }

    private void report(Building building, Motion motion, Work work, String flaw, boolean mended) {
        int days = today.day - project.since;
        UUID against = project.against.stream()
            .filter(id -> today.person(id) != null && !id.equals(project.master)).findFirst().orElse(null);
        Narrator narrator = today.narrator.about(project.master, motion.speaker())
            .with("bau", motion.newBuilding() || mended ? today.realm.noun(building) : work.stage(building.stage()).noun())
            .with("haus", today.realm.noun(building))
            .with("haeuser", today.houses()).with("fehler", flaw)
            .with("betten", Patterns.number(today.gives(building).beds()));
        if (days > 1) {
            narrator.with("zahl", Patterns.number(days));
        }
        if (against != null) {
            narrator.with("gegner", today.folk.mind(against).name())
                .with("gegner.weiblich", today.folk.female(against) ? "ja" : "nein");
        }
        if (!project.friends.isEmpty()) {
            narrator.with("spieler", project.friends.getFirst());
            boolean praised = place.annals.all().stream().skip(Math.max(0, place.annals.all().size() - 3))
                .anyMatch(entry -> entry.kind().equals("bau.geholfen"));
            if (!praised && narrator.write(true, "bau.geholfen")) {
                return;
            }
        }
        String own = "bau." + work.id();
        String staged = own + "." + building.stage();
        if (!flaw.isEmpty() && narrator.write(true, "bau.pfusch")) {
            return;
        }
        if (mended) {
            narrator.write(true, own + ".alt", "bau.alt", "bau.neu");
        } else if (motion.newBuilding()) {
            narrator.write(true, own, "bau." + work.craft().id(), "bau.neu");
        } else {
            narrator.write(true, staged, "bau.stufe", "bau.neu");
        }
    }
}
