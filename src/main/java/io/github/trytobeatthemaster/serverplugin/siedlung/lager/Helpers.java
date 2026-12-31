package io.github.trytobeatthemaster.serverplugin.siedlung.lager;

import io.github.trytobeatthemaster.serverplugin.siedlung.Ledger;
import java.util.Map;
import java.util.UUID;

/** Wie viel jeder heute noch helfen darf. Der Ort soll seinen eigenen Leuten gehören, auch wenn jemand eine Farm hat. */
public final class Helpers {

    private final Map<UUID, Ledger.Helped> helped;

    /** @param helped steht in der Datei der Orte */
    public Helpers(Map<UUID, Ledger.Helped> helped) {
        this.helped = helped;
    }

    public int left(UUID player, int day) {
        Ledger.Helped today = helped.get(player);
        return Load.PER_DAY - (today == null || today.day() != day ? 0 : today.loads());
    }

    public void add(UUID player, int day, int loads) {
        helped.values().removeIf(old -> old.day() != day);
        helped.merge(player, new Ledger.Helped(day, loads), (old, more) -> new Ledger.Helped(day, old.loads() + more.loads()));
    }
}
