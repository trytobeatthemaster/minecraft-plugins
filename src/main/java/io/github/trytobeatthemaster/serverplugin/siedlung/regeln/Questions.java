package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Enge Entscheidungen dürfen von außen gedeutet werden. Die Antwort nach Regeln steht vorher fest. */
final class Questions {

    static final String FIRST = "erster";
    static final String SECOND = "zweiter";

    private Questions() {
    }

    /** Fragt nur, wo zwei Möglichkeiten fast gleichauf liegen. */
    static void ask(Today today, List<Motion> motions) {
        String id = today.place.id() + ":" + today.day;
        if (motions.size() > 1 && !motions.getFirst().ordered() && close(motions.get(0).points(), motions.get(1).points())) {
            ask(today, id + ":rat", title(today, motions.get(0)), title(today, motions.get(1)));
        }
        Motion first = motions.getFirst();
        if (first.other() != null && close(first.plot().score(), first.other().score())) {
            ask(today, id + ":platz", first.plot().x() + " " + first.plot().z(), first.other().x() + " " + first.other().z());
        }
    }

    private static void ask(Today today, String id, String first, String second) {
        Map<String, String> facts = new LinkedHashMap<>();
        facts.put("ort", today.place.name());
        facts.put(FIRST, first);
        facts.put(SECOND, second);
        today.realm.ask(new Question(id, today.place.id(), List.of(new Option(FIRST, first), new Option(SECOND, second)), FIRST,
            today.day + 1, facts), today.nudges);
    }

    /** Wendet an, was bis heute als Antwort kam. */
    static List<Motion> settle(Today today, List<Motion> motions) {
        List<Motion> result = new ArrayList<>(motions);
        String id = today.place.id() + ":" + today.place.agendaDay;
        if (SECOND.equals(today.realm.answer(id + ":platz"))) {
            result.set(0, result.getFirst().swapped());
        }
        if (result.size() > 1 && SECOND.equals(today.realm.answer(id + ":rat"))) {
            result.add(0, result.remove(1));
        }
        return result;
    }

    private static String title(Today today, Motion motion) {
        return today.realm.work(motion.work()).stage(motion.stage()).noun().word();
    }

    private static boolean close(double one, double other) {
        return Math.abs(one - other) <= Numbers.CLOSE_CALL * Math.max(Math.abs(one), Math.abs(other));
    }
}
