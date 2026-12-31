package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.TestActors;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Traits;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class FavorBookTest {

    private static final Actor TOM = TestActors.named("Tom");
    private static final int DAY = VillageClock.DAY;

    private final FavorBook book = new FavorBook();

    private static UUID resident(int number) {
        return new UUID(0, number);
    }

    private Favor ask(int number, long now) {
        Favor favor = new Favor(Favor.Kind.GOLEM, resident(number), "B" + number);
        book.ask(favor, now);
        return favor;
    }

    @Test
    void acceptedOnceAndNotTooMany() {
        Favor first = ask(1, 0);
        assertTrue(book.accept(first, TOM, 0));
        assertFalse(book.accept(first, TestActors.named("Eva"), 0));
        assertTrue(book.accept(ask(2, 0), TOM, 0));
        assertTrue(book.accept(ask(3, 0), TOM, 0));
        assertFalse(book.accept(ask(4, 0), TOM, 0));
        assertFalse(book.mayAsk(resident(1), 0));
    }

    @Test
    void rewardsAreLimitedPerDay() {
        for (int i = 0; i < 5; i++) {
            Favor favor = ask(i, 100);
            assertTrue(book.accept(favor, TOM, 100));
            assertEquals(i < FavorBook.REWARDS_PER_DAY, book.finish(favor, TOM, 100));
            assertThrows(IllegalStateException.class, () -> book.finish(favor, TOM, 100));
            assertFalse(book.mayAsk(resident(i), 100));
        }
        assertTrue(book.rewarded(TOM.id(), 100));
        assertFalse(book.rewarded(TOM.id(), DAY + 100));
        for (int i = 0; i < 5; i++) {
            assertEquals(i < FavorBook.PRESENTS_PER_DAY, book.present(TOM, 100));
        }
    }

    @Test
    void brokenPromisesAndHonestReturns() {
        Favor kept = ask(1, 0);
        book.accept(kept, TOM, 0);
        ask(2, 0);
        // Wer nicht da ist, verliert keine Zeit
        book.hold(DAY, id -> false);
        assertTrue(book.expire(FavorBook.TERM).isEmpty());
        assertTrue(book.from(resident(2)).isEmpty());
        assertEquals(List.of(kept), book.expire(FavorBook.TERM + DAY));
        assertFalse(book.mayAsk(resident(1), FavorBook.TERM + 2L * DAY));
        assertTrue(book.mayAsk(resident(1), FavorBook.TERM + 3L * DAY));

        Favor back = ask(5, 0);
        book.accept(back, TOM, 0);
        assertFalse(book.giveBack(resident(5), resident(9), 0));
        assertTrue(book.giveBack(resident(5), TOM.id(), 0));
        assertFalse(book.giveBack(resident(5), TOM.id(), 0));
    }

    @Test
    void doneFavorsNeverExpire() {
        Favor favor = ask(1, 0);
        book.accept(favor, TOM, 0);
        favor.done = true;
        assertTrue(book.expire(100L * DAY).isEmpty());
        assertFalse(book.giveBack(resident(1), TOM.id(), 0));
        assertEquals(1, book.acceptedBy(TOM.id()).size());
    }

    @Test
    void survivesSaving() {
        Favor favor = ask(1, 7);
        book.accept(favor, TOM, 7);
        Gson gson = new Gson();
        FavorBook loaded = gson.fromJson(gson.toJson(book), FavorBook.class);
        loaded.repair();
        assertEquals(favor.summary(), loaded.acceptedBy(TOM.id()).getFirst().summary());
        FavorBook broken = gson.fromJson("{\"favors\":[null,{\"kind\":\"UNSINN\"}]}", FavorBook.class);
        broken.repair();
        assertTrue(broken.all().isEmpty());
        assertTrue(broken.mayAsk(resident(1), 0));
    }

    @Test
    void wantedGoodsExistAndStack() {
        for (FavorIdeas.Ware ware : FavorIdeas.all()) {
            Material material = Material.matchMaterial(ware.item());
            assertTrue(material != null, ware.item());
            assertTrue(ware.amount() >= 1 && ware.amount() <= 16 && ware.label().length() <= 30, ware.label());
        }
    }

    /** Aus der Lage ergeben sich alle Arten von Bitten, und jede ist vollständig. */
    @Test
    void everyKindIsInvented() {
        Set<Favor.Kind> seen = EnumSet.noneOf(Favor.Kind.class);
        SplittableRandom random = new SplittableRandom(3);
        Mind mind = new Mind(resident(1), "berta", "Berta", true, Traits.of(0, -2, 0, 0, 0));
        mind.favour(new Point(20, 64, 0));
        FavorIdeas.Scene scene = new FavorIdeas.Scene(List.of(new FavorIdeas.Neighbor(resident(2), "Otto", true, 9),
            new FavorIdeas.Neighbor(resident(3), "Mia", false, 9)), List.of(new FavorIdeas.Goal("zur Glocke", new Point(20, 64, 0), 20)),
            true, true);
        for (int i = 0; i < 300; i++) {
            Favor favor = FavorIdeas.invent(mind, scene, 0, random).orElseThrow();
            assertTrue(favor.valid());
            assertFalse(favor.summary().contains("null"), favor.summary());
            seen.add(favor.kind());
        }
        assertEquals(EnumSet.complementOf(EnumSet.of(Favor.Kind.FRIEDEN)), seen);
    }
}
