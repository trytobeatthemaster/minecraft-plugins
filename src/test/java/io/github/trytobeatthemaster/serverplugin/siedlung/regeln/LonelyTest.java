package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Orte ohne Nachbarn, ohne Besuch und ohne Erwachsene: Es geht langsamer weiter, aber es geht weiter. */
class LonelyTest {

    private static World alone(long seed) {
        World world = new World(seed, Player.ABWESEND);
        Settlement first = world.realm.state().places().getFirst();
        world.realm.state().places.removeIf(place -> place != first);
        return world;
    }

    private static boolean adult(World world, Citizen citizen) {
        Mind mind = world.folk.mind(citizen.id());
        return mind != null && mind.adult();
    }

    /** Backhaus und Laternen kosten Metall. Ohne Berg und ohne Nachbarn kommt es über Land. */
    @Test
    void aSinglePlaceWithoutOreStillGrows() {
        int overland = 0;
        for (long seed = 70001; seed < 70013; seed++) {
            World world = alone(seed);
            Settlement place = world.realm.state().places().getFirst();
            int last = 0;
            for (int day = 0; day < 240; day++) {
                for (Change change : world.step(Nudges.NONE)) {
                    if (change instanceof Change.Finished) {
                        last = day;
                    }
                    overland += change instanceof Change.Travelled trip && trip.to().isEmpty() ? 1 : 0;
                }
                assertTrue(day - last <= 60, place.name() + ", Welt " + seed + ": kein Richtfest seit Tag " + last);
            }
            assertTrue(place.rank().atLeast(Rank.DORF), place.name() + ", Welt " + seed + " ist noch " + place.rank().title());
        }
        assertTrue(overland > 0);
    }

    /** Wer nichts übrig hat, arbeitet dafür. Mehr als zwei Lasten trägt niemand heim. */
    @Test
    void bringsLittleFromOverLand() {
        World world = alone(70003);
        for (int day = 0; day < 200; day++) {
            for (Change change : world.step(Nudges.NONE)) {
                if (change instanceof Change.Travelled trip) {
                    assertTrue(trip.gotten() >= 1 && trip.gotten() <= 2 && trip.given() <= 2 * trip.gotten() + 1, trip.toString());
                    assertTrue(trip.gave() != null || trip.given() == 0);
                }
            }
        }
    }

    /** Selten besucht heißt langsam, nicht eingefroren. Ganz ohne Besuch ist nach vier Bauten Schluss. */
    @Test
    void rarelyVisitedPlacesKeepMovingSlowly() {
        World never = run(0);
        World rare = run(0.03);
        World often = run(1);
        for (Settlement place : never.realm.state().places()) {
            assertEquals(Numbers.MOST_UNSEEN, place.history.size(), place.name());
        }
        for (Settlement place : rare.realm.state().places()) {
            assertTrue(place.history.size() >= 8, place.name() + " " + place.history.size());
        }
        assertTrue(built(rare) < 0.9 * built(often), built(rare) + " gegen " + built(often));
    }

    private static World run(double visits) {
        World world = new World(70002, Player.ABWESEND);
        world.visits = visits;
        for (int day = 0; day < 300; day++) {
            world.step(Nudges.NONE);
        }
        return world;
    }

    private static int built(World world) {
        return world.realm.state().places().stream().mapToInt(place -> place.history.size()).sum();
    }

    @Test
    void aPlaceWithoutAdultsIsSettledAgain() {
        for (long seed = 70001; seed < 70007; seed++) {
            World world = new World(seed, Player.ABWESEND);
            for (int day = 0; day < 60; day++) {
                world.step(Nudges.NONE);
            }
            Settlement place = world.realm.state().places().getFirst();
            List<UUID> adults = place.citizens().stream().filter(citizen -> adult(world, citizen)).map(Citizen::id).toList();
            adults.forEach(who -> world.lose(place, who));
            for (int day = 0; day < 36; day++) {
                world.step(Nudges.NONE);
            }
            long settled = place.citizens().stream().filter(citizen -> adult(world, citizen)).count();
            assertTrue(settled >= 5, place.name() + ", Welt " + seed + ": " + settled);
        }
    }

    /** Fehlt nach dem Neuladen eine Klasse, läuft der Tag trotzdem zu Ende. */
    @Test
    void brokenNudgesNeverStopTheDay() {
        for (Error error : List.of(new NoClassDefFoundError("weg"), new StackOverflowError())) {
            World world = new World(70010, Player.ABWESEND);
            World calm = new World(70010, Player.ABWESEND);
            Nudges broken = new Nudges() {
                @Override
                public void asked(Question question) {
                    throw error;
                }

                @Override
                public List<Nudge> arrived() {
                    throw error;
                }
            };
            for (int day = 0; day < 60; day++) {
                world.step(broken);
                calm.step(Nudges.NONE);
            }
            assertEquals(StateTest.chronicle(calm), StateTest.chronicle(world));
        }
    }
}
