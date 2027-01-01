package io.github.trytobeatthemaster.serverplugin.roulette.spiel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Alle Einsätze einer Runde und was sie bringen. Bucht selbst nichts. */
public final class Ledger {

    /** So viel darf einer je Runde insgesamt setzen. */
    public static final long MOST_PER_PLAYER = 200;
    /** Mehr zahlt ein Feld nie zurück. Deshalb liegt auf einer einzelnen Zahl höchstens ein Viertel davon, was auf Rot geht. */
    private static final long MOST_RETURN = 1800;
    static final int MOST_FIELDS = 12;

    /** real: mit Talern bezahlt, sonst ist es Spielgeld. */
    public record Stake(UUID player, Bet bet, boolean real) {
    }

    /** returned enthält bei Gewinnen auch den Einsatz. */
    public record Result(UUID player, boolean real, long staked, long returned) {
        public long net() {
            return returned - staked;
        }
    }

    private final Map<Stake, Long> stakes = new LinkedHashMap<>();

    public static long limit(Bet bet) {
        return Math.min(MOST_PER_PLAYER, MOST_RETURN / (bet.factor() + 1));
    }

    /** Warum das nicht geht, sonst null. */
    public String objection(UUID player, Bet bet, long amount) {
        if (total(player) + amount > MOST_PER_PLAYER) {
            return "Mehr als " + MOST_PER_PLAYER + " je Runde nimmt die Bank nicht";
        }
        if (on(player, bet) + amount > limit(bet)) {
            return "Auf " + bet.title() + " sind höchstens " + limit(bet) + " erlaubt";
        }
        return on(player, bet) == 0 && of(player).size() >= MOST_FIELDS ? "Mehr als " + MOST_FIELDS + " Felder je Runde gehen nicht" : null;
    }

    public void place(Stake stake, long amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Einsatz: " + amount);
        }
        stakes.merge(stake, amount, Long::sum);
    }

    /** Nimmt den ganzen Einsatz von einem Feld, 0 wenn dort nichts lag. */
    public long take(Stake stake) {
        Long amount = stakes.remove(stake);
        return amount == null ? 0 : amount;
    }

    public long on(UUID player, Bet bet) {
        return stakes.entrySet().stream().filter(entry -> entry.getKey().player.equals(player) && entry.getKey().bet.equals(bet))
            .mapToLong(Map.Entry::getValue).sum();
    }

    public long total(UUID player) {
        return of(player).values().stream().mapToLong(Long::longValue).sum();
    }

    public Map<Stake, Long> of(UUID player) {
        Map<Stake, Long> own = new LinkedHashMap<>(stakes);
        own.keySet().removeIf(stake -> !stake.player.equals(player));
        return own;
    }

    public Set<UUID> players() {
        Set<UUID> players = new LinkedHashSet<>();
        stakes.keySet().forEach(stake -> players.add(stake.player));
        return players;
    }

    /** Was im Notfall zurückzuzahlen ist. Spielgeld zählt nicht. */
    public Map<UUID, Long> owed() {
        Map<UUID, Long> owed = new LinkedHashMap<>();
        stakes.forEach((stake, amount) -> {
            if (stake.real) {
                owed.merge(stake.player, amount, Long::sum);
            }
        });
        return owed;
    }

    public boolean isEmpty() {
        return stakes.isEmpty();
    }

    /** Je Spieler ein Ergebnis, Taler und Spielgeld getrennt. */
    public List<Result> settle(int number) {
        record Account(UUID player, boolean real) {
        }
        Map<Account, long[]> sums = new LinkedHashMap<>();
        stakes.forEach((stake, amount) -> {
            long[] sum = sums.computeIfAbsent(new Account(stake.player, stake.real), key -> new long[2]);
            sum[0] += amount;
            sum[1] += stake.bet.wins(number) ? amount * (stake.bet.factor() + 1) : 0;
        });
        List<Result> results = new ArrayList<>();
        sums.forEach((account, sum) -> results.add(new Result(account.player, account.real, sum[0], sum[1])));
        return results;
    }

    public void clear() {
        stakes.clear();
    }
}
