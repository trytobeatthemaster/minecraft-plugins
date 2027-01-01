package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Misst einen Lauf mit, ohne ihn zu verändern. */
final class Gauge {

    static final int DAYS = 360;
    private static final int LATE = 288;
    private static final int EARLY = 72;
    /** Länger als drei Abende soll kein Ort ohne Richtfest bleiben */
    private static final int LONG_PAUSE = 36;

    private final World world;
    final Map<String, List<Double>> values = new LinkedHashMap<>();
    final Set<String> builtWorks = new HashSet<>();
    final Set<String> strands = new HashSet<>();
    final List<String> firsts = new ArrayList<>();
    final List<String> orders = new ArrayList<>();
    private final Map<String, Integer> soup = new HashMap<>();
    private final Map<String, Integer> soupDays = new HashMap<>();
    private final Map<String, Integer> kept = new HashMap<>();
    private final Map<String, Integer> stored = new HashMap<>();
    private final Map<String, Integer> quiet = new HashMap<>();
    private final Map<String, Integer> since = new HashMap<>();
    private final Map<String, Integer> buildings = new HashMap<>();
    private final Map<String, Integer> lastBuilt = new HashMap<>();
    private final Map<String, Integer> longestPause = new HashMap<>();
    private final Map<String, Integer> loads = new HashMap<>();
    private final Map<String, Integer> begun = new HashMap<>();
    private final Map<String, Set<String>> kinds = new HashMap<>();
    private final Map<String, Integer> setbacks = new HashMap<>();
    private final Map<String, Integer> left = new HashMap<>();
    private final Map<String, Integer> feuds = new HashMap<>();
    private final Map<UUID, Integer> adultSince = new HashMap<>();
    private final Map<String, Integer> lastSetback = new HashMap<>();
    int fewest = 99;
    int motions;
    int accepted;
    int opposed;
    int close;
    int longestSoup;
    int longestProject;
    int gaveUp;
    int tooMany;
    int tooSoon;
    int cities;
    int earlyCities;
    int empty;

    Gauge(World world) {
        this.world = world;
    }

    void put(String name, double value) {
        values.computeIfAbsent(name, unknown -> new ArrayList<>()).add(value);
    }

    void day(List<Change> changes) {
        int day = world.day - 1;
        Set<String> busy = new HashSet<>();
        for (Change change : changes) {
            String place = change.place();
            switch (change) {
                case Change.Posted posted -> busy.add(place);
                case Change.Decided decided -> decided(decided, busy, day);
                case Change.Finished finished -> finished(finished, day);
                case Change.Built built -> loads.merge(place, built.loads(), Integer::sum);
                case Change.GaveUp up -> gaveUp++;
                case Change.Arrived arrived -> arrived(place);
                case Change.Began began -> {
                    busy.add(place);
                    begun.merge(place, 1, Integer::sum);
                    strands.add(began.strand());
                    if (day <= LATE) {
                        kinds.computeIfAbsent(place, unknown -> new HashSet<>()).add(began.strand());
                    }
                    if (Strands.find(began.strand()).orElseThrow().setback()) {
                        setbacks.merge(place, 1, Integer::sum);
                        Integer last = lastSetback.put(place, day);
                        tooSoon += last != null && day - last < 12 ? 1 : 0;
                    }
                }
                case Change.Ended ended -> busy.add(place);
                case Change.Leaving leaving -> {
                    if (!leaving.to().isEmpty()) {
                        left.merge(place, 1, Integer::sum);
                    }
                }
                case Change.Told told -> empty += told.text().isBlank() || told.text().contains("{") || told.text().contains("[") ? 1 : 0;
                default -> { }
            }
        }
        for (Settlement place : world.realm.state().places()) {
            daily(place, busy, day);
        }
        if (day == EARLY) {
            earlyCities += cities();
        }
        if (day == LATE) {
            cities = cities();
        }
    }

    private int cities() {
        return (int) world.realm.state().places().stream().filter(place -> place.rank() == Rank.STADT).count();
    }

    private void decided(Change.Decided decided, Set<String> busy, int day) {
        busy.add(decided.place());
        if (decided.accepted()) {
            since.put(decided.place(), day);
        }
        if (decided.votes().isEmpty()) {
            return;
        }
        long yes = decided.votes().stream().filter(vote -> vote.stance() == Vote.Stance.DAFUER).count();
        long no = decided.votes().stream().filter(vote -> vote.stance() == Vote.Stance.DAGEGEN).count();
        motions++;
        accepted += decided.accepted() ? 1 : 0;
        opposed += no > 0 ? 1 : 0;
        close += Math.abs(yes - no) <= 2 ? 1 : 0;
    }

    /** Kinder dürfen darüber hinaus zur Welt kommen, dazuziehen darf niemand mehr. */
    private void arrived(String id) {
        Settlement place = world.realm.find(id);
        int most = id.equals(world.realm.state().chosen) ? place.rank() == Rank.STADT ? 36 : 28 : 20;
        tooMany += place.heads() > most ? 1 : 0;
    }

    private void finished(Change.Finished finished, int day) {
        buildings.merge(finished.place(), 1, Integer::sum);
        longestPause.merge(finished.place(), day - lastBuilt.getOrDefault(finished.place(), 0), Math::max);
        lastBuilt.put(finished.place(), day);
        int days = day - since.getOrDefault(finished.place(), day);
        put("dauer", days);
        longestProject = Math.max(longestProject, days);
        builtWorks.add(world.realm.find(finished.place()).building(finished.building()).orElseThrow().work());
    }

    private void daily(Settlement place, Set<String> busy, int day) {
        String id = place.id();
        fewest = Math.min(fewest, place.heads());
        if (place.foodDays() < 1) {
            soupDays.merge(id, 1, Integer::sum);
            longestSoup = Math.max(longestSoup, soup.merge(id, 1, Integer::sum));
        } else {
            soup.put(id, 0);
        }
        for (Good good : Good.values()) {
            if (good.raw()) {
                stored.merge(id, 1, Integer::sum);
                double level = place.store().level(good);
                kept.merge(id, level >= 0.1 && level <= 0.9 ? 1 : 0, Integer::sum);
            }
        }
        if (!busy.contains(id)) {
            quiet.merge(id, 1, Integer::sum);
        }
        for (Citizen citizen : place.citizens()) {
            if (world.folk.mind(citizen.id()).adult()) {
                adultSince.putIfAbsent(citizen.id(), day);
            }
        }
        feuds.merge(id, (int) place.feuds.stream().filter(feud -> feud.since() == day).count(), Integer::sum);
    }

    void end() {
        for (Settlement place : world.realm.state().places()) {
            String id = place.id();
            double days = world.day;
            put("suppe", soupDays.getOrDefault(id, 0) / days);
            put("bauten", buildings.getOrDefault(id, 0) * 12 / days);
            int pause = Math.max(longestPause.getOrDefault(id, 0), world.day - lastBuilt.getOrDefault(id, 0));
            put("pause", pause <= LONG_PAUSE ? 1 : 0);
            put("lasten", loads.getOrDefault(id, 0) * 12 / days);
            put("faeden", begun.getOrDefault(id, 0) * 12 / days);
            put("arten", kinds.getOrDefault(id, Set.of()).size());
            put("rueck", setbacks.getOrDefault(id, 0) * 12 / days);
            put("vorrat", kept.getOrDefault(id, 0) / (double) stored.getOrDefault(id, 1));
            put("ruhe", quiet.getOrDefault(id, 0) / days);
            put("fort", left.getOrDefault(id, 0) * DAYS / days);
            put("fehden", feuds.getOrDefault(id, 0) * DAYS / days);
            put("leute", place.heads());
            put("stufe", place.rank().ordinal());
            put("chronik", place.annals().next() * 12 / days);
            put("folge", run(place.history));
            for (Citizen citizen : place.citizens()) {
                Integer from = adultSince.get(citizen.id());
                if (from != null && world.day - from >= 140) {
                    put("gewonnen", citizen.won() > 0 ? 1 : 0);
                }
            }
            if (!place.history.isEmpty()) {
                firsts.add(place.history.getFirst());
                orders.add(String.join(",", place.history.subList(0, Math.min(6, place.history.size()))));
            }
        }
    }

    private static int run(List<String> history) {
        int run = history.isEmpty() ? 0 : 1;
        int most = run;
        for (int i = 1; i < history.size(); i++) {
            run = history.get(i).equals(history.get(i - 1)) ? run + 1 : 1;
            most = Math.max(most, run);
        }
        return most;
    }
}
