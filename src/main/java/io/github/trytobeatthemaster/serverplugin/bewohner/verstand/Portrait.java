package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Steckbrief eines Bewohners in kurzen Sätzen, das Wichtigste zuerst. Ohne Kennungen. */
public final class Portrait {

    private static final int MOST_MEMORIES = 4;
    private static final int MOST_PLAYERS = 4;
    private static final int MOST_FRIENDS = 2;
    private static final double FAINTEST = 15;
    private static final double NOTABLE = 15;
    private static final double LACKING = 30;
    private static final int LONGEST_NAME = 32;

    private Portrait() {
    }

    /**
     * @param names   Name eines Spielers oder Bewohners, null wenn unbekannt
     * @param recount eine Erinnerung in Worten
     */
    public static List<String> of(Mind mind, long now, Function<UUID, String> names, Function<Memory, String> recount) {
        List<String> lines = new ArrayList<>();
        lines.add((mind.adult() ? "" : "Kind, ") + mind.traits().describe() + ". Marotte: " + mind.quirk());
        List<String> memories = mind.memories().all().stream().filter(memory -> memory.strength(now) > FAINTEST)
            .sorted(Comparator.comparingDouble((Memory memory) -> memory.strength(now)).reversed()).limit(MOST_MEMORIES)
            .map(recount).toList();
        lines.addAll(memories);
        List<Map.Entry<UUID, Bonds.Bond>> bonds = mind.bonds().all().entrySet().stream()
            .filter(entry -> names.apply(entry.getKey()) != null)
            .sorted(Comparator.comparingDouble(entry -> -Math.abs(entry.getValue().value()))).toList();
        bonds.stream().filter(entry -> entry.getValue().player() && Math.round(entry.getValue().value()) != 0).limit(MOST_PLAYERS)
            .forEach(entry -> lines.add("Zu " + name(names, entry.getKey()) + ": " + mind.bonds().standing(entry.getKey()).title()));
        if (mind.mother() != null && names.apply(mind.mother()) != null) {
            lines.add("Eltern: " + name(names, mind.mother())
                + (mind.father() == null || names.apply(mind.father()) == null ? "" : " und " + name(names, mind.father())));
        }
        String friends = bonds.stream().filter(entry -> !entry.getValue().player() && entry.getValue().value() >= NOTABLE)
            .limit(MOST_FRIENDS).map(entry -> name(names, entry.getKey())).collect(Collectors.joining(" und "));
        if (!friends.isEmpty()) {
            lines.add("Mag " + friends);
        }
        bonds.stream().filter(entry -> !entry.getValue().player() && entry.getValue().value() <= -NOTABLE).findFirst()
            .ifPresent(entry -> lines.add("Geht " + name(names, entry.getKey()) + " aus dem Weg"));
        Need worst = mind.needs().worst();
        if (mind.needs().get(worst) < LACKING) {
            lines.add("Spürt gerade " + worst.lack());
        }
        lines.add(limits(mind));
        return lines;
    }

    /** Damit niemand erst durch eine Ablehnung erfährt, was er nicht tut. */
    private static String limits(Mind mind) {
        return !mind.adult() ? "Bleibt in der Nähe des Hauses, hält keine Wache"
            : switch (mind.traits().get(Trait.MUTIG)) {
                case -2 -> "Geht nachts nicht weit weg und keinem Gegner entgegen";
                case 2 -> "Geht auch dorthin, wo Gegner sind, kämpft aber nicht";
                default -> "Geht keinem Gegner entgegen";
            };
    }

    private static String name(Function<UUID, String> names, UUID id) {
        return plain(names.apply(id));
    }

    /** Namen dürfen Spieler vergeben. Zeichen, die in einem Bericht etwas bedeuten, haben darin nichts zu suchen. */
    public static String plain(String name) {
        String clean = name.replaceAll("[\\p{Cntrl}<>\"„“]", "").strip();
        return clean.isEmpty() ? "?" : clean.length() > LONGEST_NAME ? clean.substring(0, LONGEST_NAME) : clean;
    }
}
