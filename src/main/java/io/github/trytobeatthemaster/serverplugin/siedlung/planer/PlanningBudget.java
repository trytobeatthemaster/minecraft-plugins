package io.github.trytobeatthemaster.serverplugin.siedlung.planer;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Ein Konto für beide Karten. Bei einem Absturz bleibt die vorher gesicherte Obergrenze gebucht. */
public final class PlanningBudget {
    private static final long WAIT = Duration.ofMinutes(15).toMillis();
    private static final Gson JSON = new Gson();

    private record Account(String date, double dollars, Map<String, Long> last) {
        Account {
            last = Map.copyOf(last);
            if (date == null || !Double.isFinite(dollars) || dollars < 0) {
                throw new IllegalArgumentException();
            }
        }
    }

    private final Path file;
    private final Clock clock;
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile Account account;
    private volatile boolean rejected;

    public PlanningBudget(Path file, Clock clock) {
        this.file = file;
        this.clock = clock;
        try {
            account = Files.notExists(file) ? new Account("", 0, Map.of()) : JSON.fromJson(Files.readString(file), Account.class);
        } catch (IOException | RuntimeException e) {
            account = null;
        }
    }

    public boolean start() {
        return busy.compareAndSet(false, true);
    }

    public void finish() {
        busy.set(false);
    }

    public void rejected(boolean rejected) {
        this.rejected = rejected;
    }

    public String problem(String place, boolean manual, double maximum, double limit) {
        if (rejected) {
            return "Schlüssel abgelehnt. Nach Korrektur /ki stadtplanung an.";
        }
        if (account == null) {
            return "Verbrauch nicht lesbar.";
        }
        if (!(maximum + spent() <= limit)) {
            return "Tagesgrenze der Stadtplanung erreicht.";
        }
        Long last = account.last.get(place);
        return !manual && last != null && clock.millis() - last < WAIT ? "Wartezeit von 15 Minuten." : null;
    }

    public double spent() {
        Account now = account;
        return now != null && now.date.equals(today()) ? now.dollars : 0;
    }

    private String today() {
        return LocalDate.now(clock).toString();
    }

    /** Nur im Hintergrund und mit dem einzigen laufenden Auftrag. */
    public boolean reserve(String place, boolean manual, double maximum, double limit) throws IOException {
        if (problem(place, manual, maximum, limit) != null) {
            return false;
        }
        Map<String, Long> last = new HashMap<>(account.last);
        last.put(place, clock.millis());
        String date = today();
        save(new Account(date, (account.date.equals(date) ? account.dollars : 0) + maximum, last));
        return true;
    }

    public void settle(double maximum, double actual) throws IOException {
        save(new Account(account.date, Math.max(0, account.dollars - maximum) + actual, account.last));
    }

    private void save(Account next) throws IOException {
        Path temp = file.resolveSibling(file.getFileName() + ".neu");
        Files.writeString(temp, JSON.toJson(next), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.SYNC);
        Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        account = next;
    }
}
