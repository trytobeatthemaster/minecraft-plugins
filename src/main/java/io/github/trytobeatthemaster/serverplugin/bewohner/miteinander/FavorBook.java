package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Alle offenen Bitten und die Grenzen dazu. Wird mit dem Dorf gespeichert, Feldnamen nie umbenennen. Zeiten sind Dorfzeit.
 * Zusagen, Erledigen und Verschenken braucht einen {@link Actor}, beim Ausprobieren ändert sich hier also nie etwas.
 */
public final class FavorBook {

    static final int PER_PLAYER = 3;
    /** So viele bekommen am Dorftag einen Lohn, danach gibt es nur noch Freundschaft */
    static final int REWARDS_PER_DAY = 3;
    static final int PRESENTS_PER_DAY = 3;
    static final long TERM = 3L * VillageClock.DAY;
    /** So lange bleibt eine Bitte stehen, um die sich niemand kümmert */
    private static final long PATIENCE = 2L * VillageClock.DAY;
    private static final long REST = VillageClock.DAY;
    private static final long REST_AFTER_BREAK = 2L * VillageClock.DAY;

    /** Was ein Spieler an einem Dorftag schon bekommen hat. */
    static final class Day {
        int day;
        int rewards;
        int presents;
    }

    private List<Favor> favors = new ArrayList<>();
    /** Ab wann ein Bewohner wieder eine Bitte haben darf */
    private Map<UUID, Long> rests = new HashMap<>();
    private Map<UUID, Day> days = new HashMap<>();

    public List<Favor> all() {
        return List.copyOf(favors);
    }

    /** Die eine Bitte dieses Bewohners. */
    public Optional<Favor> from(UUID resident) {
        return favors.stream().filter(favor -> favor.resident.equals(resident)).findFirst();
    }

    public List<Favor> acceptedBy(UUID player) {
        return favors.stream().filter(favor -> player.equals(favor.player)).toList();
    }

    boolean mayAsk(UUID resident, long now) {
        return from(resident).isEmpty() && rests.getOrDefault(resident, 0L) <= now;
    }

    void ask(Favor favor, long now) {
        favor.since = now;
        favor.until = now + PATIENCE;
        favors.add(favor);
    }

    /** false, wenn die Bitte schon jemand übernommen hat oder er schon genug offen hat. */
    boolean accept(Favor favor, Actor player, long now) {
        if (!favors.contains(favor) || favor.isAccepted() || acceptedBy(player.id()).size() >= PER_PLAYER) {
            return false;
        }
        favor.player = player.id();
        favor.until = now + TERM;
        return true;
    }

    /** Ehrlich zurückgegeben, das nimmt niemand übel. */
    boolean giveBack(UUID resident, UUID player, long now) {
        boolean found = favors.removeIf(favor -> favor.resident.equals(resident) && player.equals(favor.player) && !favor.done);
        if (found) {
            rests.put(resident, now + REST);
        }
        return found;
    }

    /** @return true, wenn es dafür noch Lohn gibt. Mehr als ein Mal lässt sich keine Bitte abschließen */
    boolean finish(Favor favor, Actor player, long now) {
        if (!player.id().equals(favor.player) || !favors.remove(favor)) {
            throw new IllegalStateException("Bitte ist nicht offen: " + favor.summary());
        }
        rests.put(favor.resident, now + REST);
        Day day = day(player.id(), now);
        return day.rewards++ < REWARDS_PER_DAY;
    }

    /** Ob der Lohn für heute schon ausgeschöpft ist. */
    boolean rewarded(UUID player, long now) {
        return day(player, now).rewards >= REWARDS_PER_DAY;
    }

    /** Nimmt einen Platz für ein Geschenk an diesen Spieler, false wenn es heute schon genug waren. */
    boolean present(Actor player, long now) {
        Day day = day(player.id(), now);
        if (day.presents >= PRESENTS_PER_DAY) {
            return false;
        }
        day.presents++;
        return true;
    }

    private Day day(UUID player, long now) {
        int today = (int) (now / VillageClock.DAY);
        Day day = days.computeIfAbsent(player, id -> new Day());
        if (day.day != today) {
            day.day = today;
            day.rewards = 0;
            day.presents = 0;
        }
        return day;
    }

    /** Wer nicht da ist oder nur ausprobiert, dem läuft keine Frist davon. */
    void hold(long ticks, Predicate<UUID> plays) {
        favors.stream().filter(favor -> favor.isAccepted() && !plays.test(favor.player)).forEach(favor -> favor.until += ticks);
    }

    /**
     * Räumt auf, was abgelaufen ist.
     *
     * @return die Zusagen, die nicht gehalten wurden
     */
    List<Favor> expire(long now) {
        List<Favor> over = favors.stream().filter(favor -> favor.until <= now && !favor.done).toList();
        favors.removeAll(over);
        over.forEach(favor -> rests.put(favor.resident, now + (favor.isAccepted() ? REST_AFTER_BREAK : REST)));
        rests.values().removeIf(until -> until <= now);
        return over.stream().filter(Favor::isAccepted).toList();
    }

    /** Er ist tot oder zählt nicht mehr als Bewohner, auch Bitten mit ihm als Ziel fallen weg. */
    public void drop(UUID resident) {
        favors.removeIf(favor -> favor.resident.equals(resident) || resident.equals(favor.other) && !favor.done);
    }

    /** Nach dem Laden. */
    public void repair() {
        favors = favors == null ? new ArrayList<>() : new ArrayList<>(favors);
        favors.removeIf(favor -> favor == null || !favor.valid());
        rests = rests == null ? new HashMap<>() : new HashMap<>(rests);
        days = days == null ? new HashMap<>() : new HashMap<>(days);
        days.values().removeIf(day -> day == null);
        rests.values().removeIf(until -> until == null);
    }
}
