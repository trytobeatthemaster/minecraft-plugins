package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.List;
import java.util.OptionalDouble;

/** Worauf ein Schritt wartet. */
public sealed interface Condition {

    boolean holds(View view);

    /** Was sich prüfen lässt. Baut {@link Run} aus dem Körper und der Gruppe. */
    interface View {
        OptionalDouble distance(Target from, Target to);

        /** Seit Beginn des Schritts hat ein Spieler die Figur angesprochen. */
        boolean addressed();

        /** 0 bis 1 */
        double health();

        /** 0 bis 23999 */
        long dayTime();

        boolean marked(String name);

        boolean everyone(String name);
    }

    /** Wer fehlt oder in einer anderen Welt ist, ist nicht nah. */
    record Near(Target who, Target to, double blocks) implements Condition {
        @Override
        public boolean holds(View view) {
            OptionalDouble distance = view.distance(who, to);
            return distance.isPresent() && distance.getAsDouble() < blocks;
        }
    }

    record Addressed() implements Condition {
        @Override
        public boolean holds(View view) {
            return view.addressed();
        }
    }

    /** Leben unter diesem Anteil. */
    record Hurt(double share) implements Condition {
        @Override
        public boolean holds(View view) {
            return view.health() < share;
        }
    }

    record Night() implements Condition {
        @Override
        public boolean holds(View view) {
            return view.dayTime() >= 13_000 && view.dayTime() < 23_000;
        }
    }

    /** Jemand aus der Gruppe oder der Auftraggeber hat das gemeldet. */
    record Marked(String name) implements Condition {
        @Override
        public boolean holds(View view) {
            return view.marked(name);
        }
    }

    /** Alle, die das melden sollen und noch dabei sind, haben es gemeldet. */
    record Everyone(String name) implements Condition {
        @Override
        public boolean holds(View view) {
            return view.everyone(name);
        }
    }

    record Not(Condition other) implements Condition {
        @Override
        public boolean holds(View view) {
            return !other.holds(view);
        }
    }

    record All(List<Condition> parts) implements Condition {
        public All {
            parts = List.copyOf(parts);
        }

        @Override
        public boolean holds(View view) {
            return parts.stream().allMatch(part -> part.holds(view));
        }
    }

    record Any(List<Condition> parts) implements Condition {
        public Any {
            parts = List.copyOf(parts);
        }

        @Override
        public boolean holds(View view) {
            return parts.stream().anyMatch(part -> part.holds(view));
        }
    }
}
