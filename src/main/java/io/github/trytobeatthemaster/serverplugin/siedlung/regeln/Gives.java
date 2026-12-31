package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.EnumMap;
import java.util.Map;

/**
 * Alles, was das Regelwerk über die Funktion eines Bauwerks wissen muss.
 *
 * @param beds    Betten
 * @param places  Arbeitsplätze je Aufgabe
 * @param room    zusätzlicher Platz je Gut
 * @param mood    Laune für alle im Ort
 * @param effects Wirkungen mit Stärke
 */
public record Gives(int beds, Map<Job, Integer> places, int room, int mood, Map<Effect, Integer> effects) {

    static final Gives NOTHING = new Gives(0, Map.of(), 0, 0, Map.of());

    public Gives {
        places = Map.copyOf(places);
        effects = Map.copyOf(effects);
    }

    public Gives beds(int beds) {
        return new Gives(beds, places, room, mood, effects);
    }

    public Gives work(Job job, int count) {
        Map<Job, Integer> more = new EnumMap<>(Job.class);
        more.putAll(places);
        more.put(job, count);
        return new Gives(beds, more, room, mood, effects);
    }

    public Gives room(int room) {
        return new Gives(beds, places, room, mood, effects);
    }

    public Gives mood(int mood) {
        return new Gives(beds, places, room, mood, effects);
    }

    public Gives effect(Effect effect, int strength) {
        Map<Effect, Integer> more = new EnumMap<>(Effect.class);
        more.putAll(effects);
        more.put(effect, strength);
        return new Gives(beds, places, room, mood, more);
    }

    public int places(Job job) {
        return places.getOrDefault(job, 0);
    }

    public int effect(Effect effect) {
        return effects.getOrDefault(effect, 0);
    }
}
