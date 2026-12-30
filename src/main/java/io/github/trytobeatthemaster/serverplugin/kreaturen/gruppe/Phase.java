package io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Ein Abschnitt eines Ereignisses. Ohne eigene Angabe folgt auf jede Phase die nächste der Liste.
 *
 * @param hint      kurzer Hinweis an die Spieler, was sie tun können
 * @param seconds   Dauer, bei anderen Zielen als TIME die Frist
 * @param onTimeout Phase, wenn die Frist abläuft, null für die nächste
 * @param maxLosses ab so vielen verlorenen Gütern geht es sofort mit onLosses weiter, 0 schaltet das ab
 * @param end       Ausgang, falls das Ereignis nach dieser Phase vorbei ist, sonst null
 * @param orders    Verhalten je Rolle, sonst {@link Order#FREE}
 */
public record Phase(String id, String title, String hint, int seconds, Goal goal, String onTimeout, int maxLosses,
                    String onLosses, GroupRun.Result end, List<Spawn> spawns, Map<Role, Order> orders,
                    Set<Feature> features) {

    public enum Goal {
        /** Einfach die Zeit abwarten */
        TIME,
        /** Alle Gegner besiegen */
        DEFEAT,
        /** Ein Spieler antwortet, etwa durch Läuten */
        ANSWER
    }

    public Phase {
        if (seconds < 1) {
            throw new IllegalArgumentException("Phase " + id + " braucht eine Dauer");
        }
        if (maxLosses > 0 && onLosses == null) {
            throw new IllegalArgumentException("Phase " + id + " braucht eine Folge bei Verlust");
        }
        spawns = List.copyOf(spawns);
        orders = Map.copyOf(orders);
        features = Set.copyOf(features);
    }

    public Order order(Role role) {
        return orders.getOrDefault(role, Order.FREE);
    }

    List<String> targets() {
        return Stream.of(onTimeout, onLosses).filter(Objects::nonNull).toList();
    }

    public static Builder of(String id, String title, int seconds) {
        return new Builder(id, title, seconds);
    }

    /** Macht die Beschreibung der Ereignisse lesbar. */
    public static final class Builder {
        private final String id;
        private final String title;
        private final int seconds;
        private final List<Spawn> spawns = new ArrayList<>();
        private final Map<Role, Order> orders = new EnumMap<>(Role.class);
        private final Set<Feature> features = EnumSet.noneOf(Feature.class);
        private String hint = "";
        private Goal goal = Goal.TIME;
        private String onTimeout;
        private int maxLosses;
        private String onLosses;
        private GroupRun.Result end;

        private Builder(String id, String title, int seconds) {
            this.id = id;
            this.title = title;
            this.seconds = seconds;
        }

        public Builder hint(String text) {
            hint = text;
            return this;
        }

        public Builder goal(Goal value) {
            goal = value;
            return this;
        }

        public Builder onTimeout(String phase) {
            onTimeout = phase;
            return this;
        }

        public Builder onLosses(int count, String phase) {
            maxLosses = count;
            onLosses = phase;
            return this;
        }

        public Builder end(GroupRun.Result result) {
            end = result;
            return this;
        }

        public Builder spawn(String kind, Role role, int base, int perPlayer, int max) {
            spawns.add(new Spawn(kind, role, base, perPlayer, max));
            return this;
        }

        public Builder order(Order order, Role... roles) {
            for (Role role : roles) {
                orders.put(role, order);
            }
            return this;
        }

        public Builder with(Feature... values) {
            features.addAll(List.of(values));
            return this;
        }

        public Phase build() {
            return new Phase(id, title, hint, seconds, goal, onTimeout, maxLosses, onLosses, end, spawns, orders,
                features);
        }
    }
}
