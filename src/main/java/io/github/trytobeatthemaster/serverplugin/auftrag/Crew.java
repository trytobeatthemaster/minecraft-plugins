package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Was die Mitglieder einer Gruppe voneinander wissen: wer welche Rolle hat und wer was gemeldet hat. */
public final class Crew {

    private final Map<String, Target.Being> holders = new HashMap<>();
    private final Map<String, Set<String>> expected = new HashMap<>();
    private final Map<String, Set<String>> given = new HashMap<>();

    /** Meldung von außen, etwa nach einem Wurf oder einer Entscheidung. */
    public void signal(String name) {
        mark("", name);
    }

    void mark(String role, String name) {
        given.computeIfAbsent(name, key -> new HashSet<>()).add(role);
    }

    boolean marked(String name) {
        return given.containsKey(name);
    }

    /** Eine Meldung von außen gilt für alle. */
    boolean everyone(String name) {
        Set<String> done = given.getOrDefault(name, Set.of());
        return done.contains("") || expected.containsKey(name)
            && expected.get(name).stream().filter(holders::containsKey).allMatch(done::contains);
    }

    void expect(String role, String name) {
        expected.computeIfAbsent(name, key -> new HashSet<>()).add(role);
    }

    void cast(String role, Target.Being figure) {
        holders.put(role, figure);
    }

    void drop(String role) {
        holders.remove(role);
    }

    boolean has(Target.Being figure) {
        return holders.containsValue(figure);
    }

    /** null, wenn die Rolle gerade niemand hat. */
    Target resolve(Target target) {
        return target instanceof Target.InRole(String role) ? holders.get(role) : target;
    }
}
