package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.ToIntFunction;

/** Zufällige Reihenfolge, in der Häufigeres eher vorn steht. Gewicht 0 fällt weg. */
final class WeightedOrder {

    private record Entry<T>(T value, double key) {
    }

    private WeightedOrder() {
    }

    static <T> List<T> shuffle(List<T> values, ToIntFunction<T> weight, Random random) {
        List<Entry<T>> entries = new ArrayList<>();
        for (T value : values) {
            double roll = random.nextDouble();
            if (weight.applyAsInt(value) > 0) {
                entries.add(new Entry<>(value, Math.pow(roll, 1.0 / weight.applyAsInt(value))));
            }
        }
        entries.sort(Comparator.comparingDouble((Entry<T> entry) -> entry.key()).reversed());
        return entries.stream().map(Entry::value).toList();
    }
}
