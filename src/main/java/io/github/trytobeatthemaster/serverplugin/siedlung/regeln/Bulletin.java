package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Was am Aushang steht. Liest nur. */
public final class Bulletin {

    private static final int LATEST = 3;

    /**
     * Ein Baustoff für das Vorhaben, für das gerade gesammelt wird.
     *
     * @param brought davon haben Spieler schon gebracht
     * @param stored  davon liegt im Lager
     */
    public record Need(Good good, int cost, int brought, int stored) {

        /** So viele Lasten nimmt das Vorhaben noch an, auch wenn im Lager genug liegt. */
        public int open() {
            return cost - brought;
        }

        /** So viele fehlen wirklich noch. */
        public int missing() {
            return Math.max(0, open() - stored);
        }
    }

    /**
     * @param what  "das Backhaus"
     * @param why   "Backhaus: ..." aus dem Stadtentwurf, leer ohne
     * @param share fertig, 0 bis 1
     */
    public record Building(int number, String what, String why, boolean collecting, double share) {
    }

    /** @param why leer, wenn der Entwurf nichts dazu sagt */
    public record Motion(String what, String speaker, String why, List<Plot> pegs) {
    }

    private Bulletin() {
    }

    public static List<Need> needs(Realm realm, String id) {
        Settlement place = realm.find(id);
        Project project = place == null ? null : place.gathering();
        if (project == null) {
            return List.of();
        }
        Cost cost = realm.cost(place, project.motion());
        List<Need> needs = new ArrayList<>();
        for (Good good : Cost.GOODS) {
            if (cost.of(good) > 0) {
                needs.add(new Need(good, cost.of(good), project.donated(good), place.store.get(good)));
            }
        }
        return needs;
    }

    /** Das Vorhaben, für das gerade gesammelt wird, sonst leer. */
    public static String gathering(Realm realm, String id) {
        Settlement place = realm.find(id);
        Project project = place == null ? null : place.gathering();
        return project == null ? "" : realm.noun(place, project.motion()).the();
    }

    /** Alles Beschlossene, das Laufende zuerst. */
    public static List<Building> underway(Realm realm, String id) {
        Settlement place = realm.find(id);
        return place == null ? List.of() : place.underway().stream().map(project -> {
            int total = Math.max(1, realm.cost(place, project.motion()).total());
            boolean collecting = project.phase == Project.Phase.SAMMELN;
            return new Building(project.number(), realm.noun(place, project.motion()).the(), project.motion().why().strip(), collecting,
                collecting ? 0 : Math.clamp(1 - project.left / (double) total, 0, 1));
        }).toList();
    }

    /** Worüber beim nächsten Rat abgestimmt wird. */
    public static List<Motion> agenda(Realm realm, String id, Folk folk) {
        Settlement place = realm.find(id);
        return place == null ? List.of() : place.agenda.stream().map(motion -> {
            UUID speaker = motion.speaker();
            List<Plot> pegs = new ArrayList<>();
            if (motion.plot() != null) {
                pegs.add(motion.plot());
            }
            if (motion.other() != null) {
                pegs.add(motion.other());
            }
            return new Motion(realm.noun(place, motion).a(),
                speaker == null || folk.mind(speaker) == null ? "" : folk.mind(speaker).name(), motion.why().strip(), pegs);
        }).toList();
    }

    /**
     * Die letzten Sätze der Ortschronik, der neueste zuerst.
     *
     * @param day bis zu diesem Tag. Was heute fertig wird, steht erst am Abend da
     */
    public static List<String> latest(Settlement place, int day) {
        List<Annals.Entry> all = place.annals().all().stream().filter(entry -> entry.day() <= day).toList();
        return all.subList(Math.max(0, all.size() - LATEST), all.size()).reversed().stream().map(Annals.Entry::text).toList();
    }

    /** "das Haus von Gerda" oder "das Backhaus". */
    public static String name(Realm realm, Settlement place, int number) {
        return place.building(number).map(realm::noun).map(Noun::the).orElseGet(() -> underway(realm, place.id()).stream()
            .filter(begun -> begun.number() == number).map(Building::what).findFirst().orElse("Bau " + number));
    }

    /** Es ist so viel ungesehen fertig geworden, dass der Rat erst nach dem nächsten Besuch wieder etwas beschließt. */
    public static boolean waitsForVisit(Settlement place) {
        return place.unseen >= Numbers.MOST_UNSEEN;
    }

    /** null, wenn er keinen festen Arbeitsplatz hat. */
    public static Integer workplace(Citizen citizen) {
        return citizen.workplace == 0 ? null : citizen.workplace;
    }

    public static boolean sick(Citizen citizen, int day) {
        return citizen.sickUntil > day;
    }
}
