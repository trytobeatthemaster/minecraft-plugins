package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import io.github.trytobeatthemaster.serverplugin.hausbau.House.Step;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Der Umbau von einer Ausbaustufe zur nächsten, oder das Schmücken und Abschmücken.
 *
 * @param removed was abgetragen wird, von oben nach unten. Wo danach etwas anderes steht, ist es auch dabei
 * @param placed  was neu gesetzt wird, in Baureihenfolge
 */
public record Extension(House before, House after, List<Step> removed, List<Step> placed) {

    static Extension between(House before, House after) {
        if (!before.order().at(1).festive(false).equals(after.order().at(1).festive(false))) {
            throw new IllegalArgumentException("Das sind zwei verschiedene Häuser");
        }
        Map<Pos, String> old = before.blocks();
        Map<Pos, String> now = after.blocks();
        List<Step> removed = new ArrayList<>(before.steps().stream()
            .filter(step -> !step.block().equals(now.get(step.pos()))).toList());
        removed.sort((a, b) -> Integer.compare(b.pos().y(), a.pos().y()));
        return new Extension(before, after, List.copyOf(removed), after.steps().stream()
            .filter(step -> !step.block().equals(old.get(step.pos()))).toList());
    }

    /** Was das Lager dafür hergeben muss. */
    public Map<String, Integer> materials() {
        return House.count(placed);
    }

    /** Was beim Abtragen zurückkommt. */
    public Map<String, Integer> salvage() {
        return House.count(removed);
    }

    /** Nur das Neue, den Rest lässt der Trupp stehen, auch alles, was die Bewohner selbst eingerichtet haben. */
    public BuildPlan plan() {
        return new HousePlan(after, placed, after.freshColumns(before));
    }
}
