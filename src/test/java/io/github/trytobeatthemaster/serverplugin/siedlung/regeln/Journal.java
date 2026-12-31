package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Schreibt einen Lauf so auf, dass man ihn lesen mag. */
final class Journal {

    private final World world;
    private final StringBuilder head = new StringBuilder();
    private final Map<String, StringBuilder> places = new LinkedHashMap<>();
    private final Map<String, Integer> evenings = new LinkedHashMap<>();

    Journal(World world, String title) {
        this.world = world;
        head.append("# Welt ").append(world.seed).append(", ").append(title).append("\n\n");
        for (Settlement place : world.realm.state().places()) {
            StringBuilder text = new StringBuilder("## " + place.name() + " (" + place.nature().title() + ")\n\n");
            text.append(place.citizens().stream().map(citizen -> world.folk.mind(citizen.id()))
                .map(mind -> mind.name() + (mind.adult() ? " (" + mind.traits().describe() + ")" : " (Kind)"))
                .collect(Collectors.joining(", "))).append("\n");
            places.put(place.id(), text);
        }
    }

    void day(List<Change> changes) {
        int day = world.day - 1;
        for (Change change : changes) {
            String line = switch (change) {
                case Change.Told told -> "- **" + told.text() + "**";
                case Change.Decided decided -> "- Rat: " + decided.text();
                case Change.Began began -> began.sign().isEmpty() ? "" : "- Vorzeichen: " + began.sign();
                case Change.GaveUp up -> "- Aufgegeben: " + up.work();
                case Change.Noted noted -> "- " + noted.text();
                case Change.Travelled trip -> "- " + world.folk.mind(trip.who()).name() + (trip.to().isEmpty() ? " holt über Land "
                    : " tauscht in " + world.realm.find(trip.to()).name() + " ") + trip.gotten() + " " + trip.got().title()
                    + (trip.gave() == null ? "." : " gegen " + trip.given() + " " + trip.gave().title() + ".");
                case Change.Leaving leaving -> leaving.to().isEmpty() ? "- Vor der Tür von " + world.folk.mind(leaving.who()).name()
                    + " steht ein Koffer." : "";
                case Change.Feasted feast -> "- Heute ist Lichterfest.";
                default -> "";
            };
            if (!line.isEmpty()) {
                StringBuilder text = places.get(change.place());
                if (evenings.getOrDefault(change.place(), -1) != day / 12) {
                    evenings.put(change.place(), day / 12);
                    text.append("\n### Abend ").append(day / 12 + 1).append(", Dorftag ").append(day / 12 * 12 + 1)
                        .append(" bis ").append(day / 12 * 12 + 12).append("\n");
                }
                text.append("- ").append(day + 1).append(", ").append(Season.at(day).title()).append(": ")
                    .append(line.substring(2)).append("\n");
            }
        }
    }

    String text() {
        StringBuilder text = new StringBuilder(head);
        for (Settlement place : world.realm.state().places()) {
            text.append(places.get(place.id())).append("\nAm Ende: ").append(place.rank().title()).append(", ").append(place.heads())
                .append(" Bewohner, ").append(place.buildings().size()).append(" Bauwerke. Grundsätze: ").append(place.principles())
                .append(", Bräuche: ").append(place.customs()).append(".\n\n");
        }
        return text.toString();
    }
}
