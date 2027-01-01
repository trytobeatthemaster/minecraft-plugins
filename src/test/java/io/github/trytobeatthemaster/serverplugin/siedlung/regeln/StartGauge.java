package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Misst, wie aus dem Startort Abend für Abend ein Städtchen wird. */
final class StartGauge {

    static final int EVENINGS = 30;
    static final int FIRST = 15;

    private final World world;
    private final Settlement place;
    /** Je Abend, 0 ist der Anfang: Bauten mit Grundfläche, alles Gebaute, Leute */
    final int[] houses = new int[EVENINGS + 1];
    /** Davon nicht verfallen */
    final int[] usable = new int[EVENINGS + 1];
    final int[] works = new int[EVENINGS + 1];
    final int[] people = new int[EVENINGS + 1];
    /** Richtfeste je Abend, Abend 1 steht bei 1 */
    final int[] finished = new int[EVENINGS + 1];
    final int[] news = new int[EVENINGS + 1];
    final Map<String, Integer> built = new HashMap<>();
    final Map<String, Integer> firstDay = new HashMap<>();
    final List<Integer> durations = new ArrayList<>();
    private final Map<String, List<Integer>> decided = new HashMap<>();
    private final Set<String> seen = new HashSet<>();
    int mostSites;
    int townDay = -1;
    int cityDay = 999;
    /** Die ersten sechs Bauten nach den Baustellen vom Anfang */
    final List<String> order = new ArrayList<>();
    int fewest = 99;
    int most;
    int mostInWorld;
    int soup;
    int longestSoup;
    private int soupNow;
    int motions;
    int accepted;
    int opposed;
    int fromPlan;
    int atItsPlace;
    int freshHouses;
    int fresh;
    int feuds;
    int setbacks;
    int arrivals;
    int leavers;
    int gaveUp;
    int empty;

    StartGauge(World world) {
        this.world = world;
        place = world.realm.state().places().getFirst();
        evening(0);
        mostSites = place.underway().size();
    }

    private int land() {
        return (int) place.buildings().stream().filter(building -> world.realm.work(building).land()).count();
    }

    private void evening(int number) {
        houses[number] = land();
        usable[number] = houses[number] - (int) place.buildings().stream().filter(Building::ruin).count();
        works[number] = place.buildings().size();
        people[number] = place.heads();
    }

    void day(List<Change> changes) {
        int day = world.day - 1;
        int evening = day / Numbers.EVENING + 1;
        boolean early = evening <= FIRST;
        for (Change change : changes) {
            if (change instanceof Change.Told told && (told.text().isBlank() || told.text().contains("{") || told.text().contains("["))) {
                empty++;
            }
            if (!change.place().equals(place.id())) {
                continue;
            }
            switch (change) {
                case Change.Decided vote -> decided(vote, early, day);
                case Change.Finished end -> finished(end, evening, day);
                case Change.Arrived arrived -> {
                    arrivals += early ? 1 : 0;
                    news[evening]++;
                }
                case Change.Leaving leaving -> leavers += leaving.to().isEmpty() || !early ? 0 : 1;
                case Change.Began began -> {
                    setbacks += early && Strands.find(began.strand()).orElseThrow().setback() ? 1 : 0;
                    news[evening] += seen.add("faden." + began.strand()) ? 1 : 0;
                }
                case Change.GaveUp up -> gaveUp++;
                default -> { }
            }
        }
        feuds += early ? (int) place.feuds.stream().filter(feud -> feud.since() == day).count() : 0;
        mostSites = Math.max(mostSites, place.underway().size());
        fewest = Math.min(fewest, place.heads());
        most = Math.max(most, place.heads());
        mostInWorld = Math.max(mostInWorld, world.realm.state().places().stream().mapToInt(Settlement::heads).sum());
        soupNow = place.foodDays() < 1 ? soupNow + 1 : 0;
        soup += soupNow > 0 ? 1 : 0;
        longestSoup = Math.max(longestSoup, soupNow);
        if (townDay < 0 && land() >= 30) {
            townDay = world.day;
        }
        if (cityDay == 999 && place.rank() == Rank.STADT) {
            cityDay = world.day;
        }
        if (world.day % Numbers.EVENING == 0) {
            evening(evening);
        }
    }

    private void decided(Change.Decided vote, boolean early, int day) {
        if (vote.accepted()) {
            decided.computeIfAbsent(vote.work(), unknown -> new ArrayList<>()).add(day);
        }
        if (early && !vote.votes().isEmpty()) {
            motions++;
            accepted += vote.accepted() ? 1 : 0;
            opposed += vote.votes().stream().anyMatch(each -> each.stance() == Vote.Stance.DAGEGEN) ? 1 : 0;
        }
    }

    private void finished(Change.Finished end, int evening, int day) {
        Building building = place.building(end.building()).orElseThrow();
        finished[evening]++;
        news[evening]++;
        built.merge(building.work() + (end.stage() > 1 ? "+" : ""), 1, Integer::sum);
        firstDay.putIfAbsent(building.work(), day);
        List<Integer> since = decided.getOrDefault(building.work(), new ArrayList<>());
        if (!since.isEmpty()) {
            durations.add(day - since.removeFirst());
            if (order.size() < 6) {
                order.add(building.work());
            }
            if (evening <= FIRST) {
                fresh++;
                fromPlan += building.intents.isEmpty() ? 0 : 1;
                atItsPlace += building.lot > 0 ? 1 : 0;
                freshHouses += world.realm.work(building).land() ? 1 : 0;
            }
        }
    }
}
