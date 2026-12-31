package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Was Bewohner derselben Glocke gemeinsam haben. Nichts davon muss einen Neustart überstehen. */
public final class Village {

    private static final int MAX_GROUPS = 2;
    private static final int GROUP_PAUSE = 5 * 60 * 20;
    private static final double EARSHOT = 32;

    private final String id;
    private final List<Gathering> gatherings = new ArrayList<>();
    private final Map<Deed, Long> lastDone = new HashMap<>();
    private final Map<Deed, Long> lastGroup = new HashMap<>();

    public Village(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    /** Wird jeden Tick geprüft. began bekommt Treffen, die genau jetzt losgehen. */
    public void tick(long now, Consumer<Gathering> began) {
        for (Gathering gathering : List.copyOf(gatherings)) {
            if (gathering.tick(now)) {
                began.accept(gathering);
            }
        }
        gatherings.removeIf(gathering -> gathering.phase() == Gathering.Phase.VORBEI);
    }

    /** Offenes Treffen dieser Art, zu dem er kommen könnte, sonst null. */
    Gathering invitation(Deed deed, UUID id, Situation now) {
        for (Gathering gathering : gatherings) {
            if (gathering.deed() == deed && gathering.welcomes(id) && gathering.place().distance(now.here()) <= EARSHOT) {
                return gathering;
            }
        }
        return null;
    }

    boolean mayStart(Deed deed, Situation now, UUID host) {
        if (deed.pair()) {
            return true;
        }
        Long last = lastGroup.get(deed);
        return (last == null || now.now() - last >= GROUP_PAUSE)
            && gatherings.stream().filter(gathering -> !gathering.deed().pair()).count() < MAX_GROUPS;
    }

    /** Tritt einem Treffen bei oder eröffnet es. Andere Handlungen bleiben, wie sie sind. */
    Choice enter(Choice choice, UUID id, long now) {
        lastDone.put(choice.deed(), now);
        if (!choice.deed().shared()) {
            return choice;
        }
        if (choice.gathering() != null) {
            choice.gathering().join(id);
            return choice;
        }
        Gathering gathering = new Gathering(choice.deed(), choice.place(), id, choice.partner(), now);
        gatherings.add(gathering);
        if (!choice.deed().pair()) {
            lastGroup.put(choice.deed(), now);
        }
        return choice.in(gathering);
    }

    public List<Gathering> gatherings() {
        return List.copyOf(gatherings);
    }

    long lastDone(Deed deed) {
        return lastDone.getOrDefault(deed, Long.MIN_VALUE / 4);
    }
}
