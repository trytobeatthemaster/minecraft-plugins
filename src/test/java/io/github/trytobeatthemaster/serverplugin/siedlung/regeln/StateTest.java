package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Townsfolk;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class StateTest {

    private static final Gson GSON = new GsonBuilder().create();

    /** Alles, was ein Leser oder Spieler vom Ergebnis merkt. */
    static String chronicle(World world) {
        return world.realm.state().places().stream().map(place -> place.name() + " " + place.rank() + " " + place.heads() + " "
            + place.buildings().stream().map(building -> building.work() + building.stage() + "@" + building.x() + "," + building.z())
                .toList() + " " + place.store().get(Good.HOLZ) + " " + place.store().get(Good.NAHRUNG) + "\n"
            + place.annals().all().stream().map(entry -> entry.day() + " " + entry.text()).collect(Collectors.joining("\n")))
            .collect(Collectors.joining("\n\n"));
    }

    static World advance(World world, int days) {
        for (int day = 0; day < days; day++) {
            world.step(Nudges.NONE);
        }
        return world;
    }

    static World reload(World world) {
        return reload(world, Catalog.standard());
    }

    static World reload(World world, Catalog catalog) {
        State state = GSON.fromJson(GSON.toJson(world.realm.state()), State.class);
        Townsfolk.Memoir memoir = GSON.fromJson(GSON.toJson(world.folk.memoir()), Townsfolk.Memoir.class);
        return new World(world.seed, world.player, state, memoir, world.day, catalog);
    }

    @Test
    void sameSeedSameHistory() {
        assertEquals(chronicle(advance(new World(4, Player.GELEGENTLICH), 120)),
            chronicle(advance(new World(4, Player.GELEGENTLICH), 120)));
        assertNotEquals(chronicle(advance(new World(4, Player.ABWESEND), 40)), chronicle(advance(new World(5, Player.ABWESEND), 40)));
    }

    @Test
    void savingAndLoadingChangesNothing() {
        World whole = advance(new World(7, Player.GELEGENTLICH), 170);
        World broken = new World(7, Player.GELEGENTLICH);
        for (int part = 0; part < 17; part++) {
            broken = reload(advance(broken, 10));
        }
        assertEquals(chronicle(whole), chronicle(broken));
    }

    @Test
    void placesFromBeforeGrowAtTheNormalPace() {
        World world = new World(1, Player.ABWESEND);
        Settlement place = world.realm.state().places().getFirst();
        JsonObject saved = GSON.toJsonTree(place).getAsJsonObject();
        saved.remove("pace");
        assertEquals(Settlement.NORMAL_PACE, GSON.fromJson(saved, Settlement.class).pace());
        place.setPace(0);
        assertEquals(0, GSON.fromJson(GSON.toJson(place), Settlement.class).pace());
        assertThrows(IllegalArgumentException.class, () -> place.setPace(-1));
        assertThrows(IllegalArgumentException.class, () -> place.setPace(Settlement.FASTEST_PACE + 1));
    }

    @Test
    void theSameDayCountsOnce() {
        World world = advance(new World(1, Player.ABWESEND), 30);
        String before = GSON.toJson(world.realm.state());
        assertEquals(List.of(), world.realm.day(29, world, Nudges.NONE));
        assertEquals(before, GSON.toJson(world.realm.state()));
    }

    /** Ferne Orte rechnen gleich, bis der Bau ruht und auf Besuch wartet. */
    @Test
    void farPlacesDevelopLikeNearOnesUntilTheyRest() {
        int compared = 0;
        for (int seed = 0; seed < 6; seed++) {
            World near = new World(seed, Player.ABWESEND);
            World far = new World(seed, Player.ABWESEND);
            near.near = true;
            far.near = false;
            while (far.realm.state().places().stream().allMatch(place -> place.unseen == 0) && far.day < 60) {
                near.step(Nudges.NONE);
                far.step(Nudges.NONE);
                if (far.realm.state().places().stream().allMatch(place -> place.unseen == 0)) {
                    assertEquals(chronicle(near), chronicle(far), "Welt " + seed + ", Tag " + far.day);
                    compared++;
                }
            }
            advance(far, 100);
            assertTrue(far.realm.state().places().stream().allMatch(place -> place.unseen <= Numbers.MOST_UNSEEN),
                "Ferne Orte wachsen nur wenige Schritte ungesehen");
        }
        assertTrue(compared >= 12, "verglichene Tage: " + compared);
    }

    @Test
    void theWorldWinsWhenItDiffers() {
        World world = advance(new World(2, Player.ABWESEND), 40);
        Settlement place = world.realm.state().places().getFirst();
        Building gone = place.buildings().getLast();
        world.realm.reconcile(place.id(), place.citizens().stream().map(Citizen::id).skip(2).toList(),
            place.buildings().stream().map(Building::number).filter(number -> number != gone.number()).toList(), world.day);
        assertTrue(place.building(gone.number()).isEmpty());
        advance(world, 60);
        assertTrue(place.heads() >= 5);
    }

    @Test
    void aForeignPlanIsBuiltLikeAnyOther() {
        Work tower = Work.of("spieluhr", Craft.BESONDERES, 7,
            new Stage(Noun.of("die Spieluhr"), new Cost(6, 6, 0, 1), Gives.NOTHING.mood(1), Rank.WEILER),
            new Stage(Noun.of("das Glockenspiel"), new Cost(4, 6, 0, 2), Gives.NOTHING.mood(2), Rank.WEILER)).most(1, 1);
        int built = 0;
        for (int seed = 0; seed < 4; seed++) {
            World world = new World(seed, Player.ABWESEND);
            world.realm.setCatalog(Catalog.standard().with(tower));
            advance(world, 240);
            built += world.realm.state().places().stream().flatMap(place -> place.buildings().stream())
                .anyMatch(building -> building.work().equals("spieluhr")) ? 1 : 0;
            // Verschwindet die Anleitung wieder, geht es trotzdem weiter
            world.realm.setCatalog(Catalog.standard());
            advance(world, 20);
        }
        assertTrue(built > 0);
    }
}
