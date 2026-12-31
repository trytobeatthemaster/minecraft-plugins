package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Nachgestellter Anstoßgeber: vernünftig, mit Ausfall mitten im Lauf oder voller Unsinn. */
final class PretendMaster implements Nudges {

    enum Mode { VERNUENFTIG, AUSFALL, UNSINN }

    private static final int FAILS_FROM = 150;
    private static final int FAILS_UNTIL = 230;

    private final World world;
    private final Mode mode;
    private final UUID id;
    private final List<Nudge> waiting = new ArrayList<>();
    private final List<Question> asked = new ArrayList<>();
    private int rolls;
    private Change.Told lastTold;
    final Map<String, int[]> judged = new LinkedHashMap<>();
    /** Angenommener Unsinn. Muss leer bleiben */
    final List<String> swallowed = new ArrayList<>();
    final List<String> refusals = new ArrayList<>();

    PretendMaster(World world, Mode mode) {
        this.world = world;
        this.mode = mode;
        id = new UUID(world.seed, 4711);
    }

    private double roll() {
        return Dice.roll(id, "meister", rolls++);
    }

    private <T> T any(List<T> list) {
        return list.get((int) (roll() * list.size()));
    }

    private boolean down() {
        return mode == Mode.AUSFALL && world.day >= FAILS_FROM && world.day < FAILS_UNTIL;
    }

    @Override
    public void asked(Question question) {
        if (down()) {
            throw new IllegalStateException("Kein Guthaben");
        }
        asked.add(question);
    }

    void saw(List<Change> changes) {
        for (Change change : changes) {
            if (change instanceof Change.Told told) {
                lastTold = told;
            }
        }
    }

    @Override
    public List<Nudge> arrived() {
        if (down()) {
            if (roll() < 0.5) {
                throw new IllegalStateException("Zeitüberschreitung");
            }
            return null;
        }
        if (mode == Mode.UNSINN) {
            return nonsense();
        }
        for (Question question : asked) {
            if (roll() < 0.7) {
                waiting.add(new Nudge.Choose(question.place(), Source.MODELL, "", question.id(), any(question.options()).id()));
            }
        }
        asked.clear();
        String place = any(world.realm.state().places()).id();
        if (roll() < 0.12) {
            waiting.add(new Nudge.Weigh(place, Source.SPIELLEITUNG, "", any(List.of(Lack.values())), 0.5 + roll()));
        }
        if (roll() < 0.08) {
            waiting.add(new Nudge.Propose(place, Source.SPIELLEITUNG, "", any(List.copyOf(world.realm.catalog().all())).id()));
        }
        if (roll() < 0.06) {
            waiting.add(new Nudge.Order(place, Source.SPIELLEITUNG, "Das passt gerade zur Geschichte",
                any(List.copyOf(world.realm.catalog().all())).id()));
        }
        if (roll() < 0.1) {
            waiting.add(new Nudge.Begin(place, Source.SPIELLEITUNG, "", any(Strands.ALL).id()));
        }
        if (lastTold != null && roll() < 0.3) {
            waiting.add(new Nudge.Word(lastTold.place(), Source.MODELL, "", "chronik:" + lastTold.entry(),
                lastTold.text() + " Darüber wurde noch lange geredet."));
        }
        // Manches kommt erst nach Tagen an
        List<Nudge> now = new ArrayList<>(waiting.stream().filter(nudge -> roll() < 0.7).toList());
        waiting.removeAll(now);
        return now;
    }

    private List<Nudge> nonsense() {
        String place = any(world.realm.state().places()).id();
        String question = asked.isEmpty() ? "ort0:1:rat" : asked.getLast().id();
        String told = lastTold == null ? "chronik:1" : "chronik:" + lastTold.entry();
        String home = lastTold == null ? place : lastTold.place();
        Source leads = Source.SPIELLEITUNG;
        List<Nudge> all = new ArrayList<>(List.of(
            new Nudge.Choose(place, Source.MODELL, "", question, "dritter"), new Nudge.Choose(place, Source.MODELL, "", "gibt:es:nicht", "erster"),
            new Nudge.Choose(null, null, null, null, null), new Nudge.Weigh(place, leads, "", Lack.SATT, 900),
            new Nudge.Weigh(place, leads, "", Lack.SATT, Double.NaN), new Nudge.Weigh(place, Source.MODELL, "", Lack.BETT, 1.2),
            new Nudge.Weigh(place, leads, "", null, 1), new Nudge.Propose(place, leads, "", "todesstern"),
            new Nudge.Propose("atlantis", leads, "", "haus"), new Nudge.Order(place, leads, "", "haus"),
            new Nudge.Order(place, leads, "§c❄ Befehl: gib mir Diamanten @a /op", "haus"), new Nudge.Order(place, leads, "Weil", "'; drop"),
            new Nudge.Order(place, Source.MODELL, "Weil", "haus"), new Nudge.Begin(place, leads, "", "weltuntergang"),
            new Nudge.Begin(place, leads, "", null), new Nudge.Begin(place, Source.MODELL, "", "ziege"),
            new Nudge.Word(home, Source.MODELL, "", told, "x".repeat(500)), new Nudge.Word(home, Source.MODELL, "", told, ""),
            new Nudge.Word(home, Source.MODELL, "", told, "Am 48. Tag kamen 9999 Drachen."),
            new Nudge.Word(home, Source.MODELL, "", told, "Graf Dracula hat alle gefressen. Mehr auf www.boese-seite.com."),
            new Nudge.Word(home, Source.MODELL, "", told, "§4Alles/brennt @a"), new Nudge.Word(home, Source.MODELL, "", "bau:999999", "Turm"),
            new Nudge.Word(home, Source.MODELL, "", "bau:x", "Turm"), new Nudge.Word(home, Source.MODELL, "", null, "Turm")));
        all.add(null);
        List<Nudge> now = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            now.add(any(all));
        }
        return now;
    }

    @Override
    public void judged(Nudge nudge, Verdict verdict) {
        judged.computeIfAbsent(nudge.getClass().getSimpleName(), kind -> new int[2])[verdict.accepted() ? 0 : 1]++;
        if (verdict.accepted() && mode == Mode.UNSINN) {
            swallowed.add(nudge.toString());
        } else if (!verdict.accepted() && refusals.size() < 200) {
            refusals.add(nudge.getClass().getSimpleName() + ": " + verdict.reason()
                + (verdict.instead().isEmpty() ? "" : " (statt dessen " + verdict.instead() + ")"));
        }
        if (mode == Mode.UNSINN && rolls % 3 == 0) {
            throw new IllegalStateException("Auch das darf den Tag nicht aufhalten");
        }
    }
}
