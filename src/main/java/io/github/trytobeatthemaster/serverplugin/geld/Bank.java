package io.github.trytobeatthemaster.serverplugin.geld;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Alle Konten, auch von Spielern, die offline sind. Spieler bekommen Rückmeldungen über {@link Purse},
 * hier steht nur das Rechnen. Aus jedem Thread benutzbar.
 */
public final class Bank {

    public static final long START = 100;
    static final int HISTORY = 20;
    private static final long MERGE_MILLIS = 10 * 60_000;

    /** amount ist negativ, wenn Geld weggeht. */
    public record Entry(long time, long amount, String text) {
        public Entry {
            // Tab und Zeilenumbruch trennen in der Datei
            text = text.replaceAll("[\\t\\r\\n]", " ");
        }
    }

    private static final class Account {
        String name = "?";
        long balance;
        long day;
        final Map<Source, Long> earned = new EnumMap<>(Source.class);
        /** Neueste zuerst. */
        final Deque<Entry> entries = new ArrayDeque<>();
    }

    private final Map<UUID, Account> accounts = new LinkedHashMap<>();
    private final Clock clock;
    private final Runnable changed;

    /** changed: läuft nach jeder Änderung und muss schnell sein. */
    Bank(Clock clock, Runnable changed) {
        this.clock = clock;
        this.changed = changed;
    }

    // ------------------------------------------------------------------ Konten

    /** Merkt sich den Namen und eröffnet nötigenfalls ein Konto. true: Das Konto ist neu. */
    synchronized boolean register(UUID id, String name) {
        boolean fresh = !accounts.containsKey(id);
        Account account = account(id);
        String clean = name.replaceAll("\\s", "");
        if (!account.name.equals(clean)) {
            account.name = clean;
            changed.run();
        }
        return fresh;
    }

    /** Alle Konten mit dem echten Namen ihres Besitzers. */
    public synchronized Map<UUID, String> owners() {
        Map<UUID, String> owners = new LinkedHashMap<>();
        accounts.forEach((id, account) -> owners.put(id, account.name));
        return owners;
    }

    synchronized Optional<UUID> find(String name) {
        return accounts.entrySet().stream().filter(entry -> entry.getValue().name.equalsIgnoreCase(name))
            .map(Map.Entry::getKey).findFirst();
    }

    public synchronized long balance(UUID id) {
        Account account = accounts.get(id);
        return account == null ? START : account.balance;
    }

    /** Neueste Buchung zuerst. */
    public synchronized List<Entry> history(UUID id) {
        Account account = accounts.get(id);
        return account == null ? List.of() : List.copyOf(account.entries);
    }

    // ----------------------------------------------------------------- Buchungen

    /** Für Erstattungen und Geschenke. Verdientes Geld geht über {@link #earn}, damit die Tagesgrenze gilt. */
    public synchronized void deposit(UUID id, long amount, String text) {
        if (check(amount) > 0) {
            book(account(id), amount, text);
        }
    }

    /** false: Es ist nicht genug da, dann passiert nichts. */
    public synchronized boolean withdraw(UUID id, long amount, String text) {
        Account account = account(id);
        if (account.balance < check(amount)) {
            return false;
        }
        if (amount > 0) {
            book(account, -amount, text);
        }
        return true;
    }

    /** false: Es ist nicht genug da, dann passiert nichts. */
    public synchronized boolean transfer(UUID from, UUID to, long amount, String textFrom, String textTo) {
        if (from.equals(to)) {
            throw new IllegalArgumentException("Überweisung an sich selbst");
        }
        if (!withdraw(from, amount, textFrom)) {
            return false;
        }
        deposit(to, amount, textTo);
        return true;
    }

    /** Schreibt höchstens gut, was die Quelle heute noch hergibt, und sagt, wie viel das war. */
    public synchronized long earn(UUID id, Source source, long amount, String text) {
        long paid = Math.min(check(amount), leftToday(id, source));
        if (paid <= 0) {
            return 0;
        }
        Account account = account(id);
        long today = today();
        if (account.day != today) {
            account.day = today;
            account.earned.clear();
        }
        account.earned.merge(source, paid, Long::sum);
        // Viele kleine Einnahmen hintereinander sollen den Verlauf nicht füllen
        Entry last = account.entries.peekFirst();
        if (last != null && last.amount() > 0 && last.text().equals(text) && clock.millis() - last.time() < MERGE_MILLIS) {
            account.entries.removeFirst();
            account.balance += paid;
            account.entries.addFirst(new Entry(clock.millis(), last.amount() + paid, text));
            changed.run();
        } else {
            book(account, paid, text);
        }
        return paid;
    }

    /**
     * Einsatz (negativ) oder Auszahlung eines Spiels ohne Tagesgrenze. Im Verlauf steht je Spielrunde nur, was unterm Strich
     * herauskam. false: Es ist nicht genug da, dann passiert nichts.
     */
    public synchronized boolean play(UUID id, long amount, String text) {
        Account account = account(id);
        if (account.balance + amount < 0) {
            return false;
        }
        Entry last = account.entries.peekFirst();
        if (last != null && last.text().equals(text) && clock.millis() - last.time() < MERGE_MILLIS) {
            account.entries.removeFirst();
            account.balance += amount;
            account.entries.addFirst(new Entry(clock.millis(), last.amount() + amount, text));
            changed.run();
        } else {
            book(account, amount, text);
        }
        return true;
    }

    public synchronized long leftToday(UUID id, Source source) {
        Account account = accounts.get(id);
        long earned = account == null || account.day != today() ? 0 : account.earned.getOrDefault(source, 0L);
        return Math.max(0, source.perDay() - earned);
    }

    synchronized void set(UUID id, long balance, String text) {
        Account account = account(id);
        if (account.balance != check(balance)) {
            book(account, balance - account.balance, text);
        }
    }

    private Account account(UUID id) {
        Account account = accounts.get(id);
        if (account == null) {
            account = new Account();
            accounts.put(id, account);
            book(account, START, "Startguthaben");
        }
        return account;
    }

    private void book(Account account, long amount, String text) {
        account.balance += amount;
        account.entries.addFirst(new Entry(clock.millis(), amount, text));
        if (account.entries.size() > HISTORY) {
            account.entries.removeLast();
        }
        changed.run();
    }

    private static long check(long amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Betrag unter null: " + amount);
        }
        return amount;
    }

    private long today() {
        return LocalDate.now(clock).toEpochDay();
    }

    // --------------------------------------------------------------------- Datei

    /** Je Konto eine Zeile, danach seine Tagessummen und Buchungen. */
    synchronized List<String> lines() {
        List<String> lines = new ArrayList<>();
        accounts.forEach((id, account) -> {
            lines.add(String.join("\t", "konto", id.toString(), account.name, "" + account.balance));
            account.earned.forEach((source, amount) ->
                lines.add(String.join("\t", "heute", id.toString(), "" + account.day, source.id(), "" + amount)));
            for (Entry entry : account.entries) {
                lines.add(String.join("\t", "buchung", id.toString(), "" + entry.time(), "" + entry.amount(), entry.text()));
            }
        });
        return lines;
    }

    /** Gibt Zeilen zurück, die nicht lesbar waren. */
    synchronized List<String> load(List<String> lines) {
        List<String> broken = new ArrayList<>();
        for (String line : lines) {
            // So sah die Datei früher aus, solange niemand ein Konto hatte
            if (line.isEmpty()) {
                continue;
            }
            try {
                load(line.split("\t", 5));
            } catch (RuntimeException e) {
                broken.add(line);
            }
        }
        return broken;
    }

    private void load(String[] parts) {
        UUID id = UUID.fromString(parts[1]);
        if (parts[0].equals("konto")) {
            Account account = new Account();
            account.name = parts[2];
            account.balance = Long.parseLong(parts[3]);
            accounts.put(id, account);
            return;
        }
        Account account = accounts.get(id);
        switch (parts[0]) {
            case "heute" -> {
                account.day = Long.parseLong(parts[2]);
                long amount = Long.parseLong(parts[4]);
                for (Source source : Source.values()) {
                    if (source.id().equals(parts[3])) {
                        account.earned.put(source, amount);
                    }
                }
            }
            case "buchung" -> account.entries.addLast(
                new Entry(Long.parseLong(parts[2]), Long.parseLong(parts[3]), parts[4]));
            default -> throw new IllegalArgumentException(parts[0]);
        }
    }
}
