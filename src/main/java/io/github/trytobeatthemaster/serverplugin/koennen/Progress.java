package io.github.trytobeatthemaster.serverplugin.koennen;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

final class Progress {
    static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    static final long HOUR = 3_600_000;

    record Thresholds(double first, double second) {
        Thresholds {
            if (!(first > 0 && second > first && second < Long.MAX_VALUE / HOUR)) {
                throw new IllegalArgumentException("Ungültige Stunden für Können");
            }
        }

        double hours(Talent talent) {
            return talent.level == 1 ? first : second;
        }
    }

    final EnumMap<Field, Long> millis = new EnumMap<>(Field.class);
    final Set<Talent> learned = EnumSet.noneOf(Talent.class);
    LocalDate last = LocalDate.MIN;
    LocalDate letter = LocalDate.MIN;

    double hours(Field field) {
        return millis.getOrDefault(field, 0L) / (double) HOUR;
    }

    void set(Field field, double hours) {
        if (!(hours >= 0 && hours < Long.MAX_VALUE / HOUR)) {
            throw new IllegalArgumentException();
        }
        millis.put(field, Math.round(hours * HOUR));
    }

    boolean letter(Instant now) {
        LocalDate day = now.atZone(BERLIN).toLocalDate();
        if (!day.isAfter(letter)) {
            return false;
        }
        letter = day;
        return true;
    }

    /** Erst im ruhigen Augenblick aufrufen. Was noch aussteht, bleibt an der erreichten Zeit erkennbar. */
    Talent learn(Thresholds thresholds, Instant now) {
        LocalDate day = now.atZone(BERLIN).toLocalDate();
        if (day.isAfter(last)) {
            for (Talent talent : Talent.values()) {
                if (!learned.contains(talent) && hours(talent.field) >= thresholds.hours(talent)) {
                    learned.add(talent);
                    last = day;
                    return talent;
                }
            }
        }
        return null;
    }

    List<Talent> hints(Thresholds thresholds) {
        List<Talent> near = new ArrayList<>();
        Set<Field> seen = EnumSet.noneOf(Field.class);
        for (Talent talent : Talent.values()) {
            if (!learned.contains(talent) && seen.add(talent.field) && hours(talent.field) >= thresholds.hours(talent) * .8) {
                near.add(talent);
            }
        }
        near.sort(Comparator.comparingDouble(t -> thresholds.hours(t) - hours(t.field)));
        return near.stream().limit(2).toList();
    }
}
