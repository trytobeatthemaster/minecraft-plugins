package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Ein Bauwerk des Katalogs, so wie das Regelwerk es sieht. Mehr als diese Werte braucht eine Bauanleitung nicht, um
 * mitzuspielen.
 *
 * @param noun     wie das Bauwerk im Ganzen heißt
 * @param craft    wozu es dient
 * @param size     Kantenlänge der Grundfläche der letzten Stufe, 0 wenn es kein eigenes Haus ist
 * @param perPlace Obergrenze je Ort
 * @param perWorld Obergrenze in der Welt
 * @param natures  nur in Orten mit diesem Charakter, "startort" für den Startort, leer heißt überall
 * @param needs    Gebäudearten, die vorher stehen müssen
 * @param portrait Zweck, passende Lage und Aussehen
 */
public record Work(String id, Noun noun, Craft craft, int size, int perPlace, int perWorld, Set<String> natures,
                   Set<Craft> needs, List<Stage> stages, Portrait portrait) {

    static final int MANY = 99;

    public Work {
        if (id == null || !id.matches("[a-z0-9_]{1,40}")) {
            throw new IllegalArgumentException("Kennung: a bis z, Ziffern und _, gefunden: " + id);
        }
        if (stages.isEmpty() || stages.size() > 12) {
            throw new IllegalArgumentException(id + ": 1 bis 12 Stufen, gefunden: " + stages.size());
        }
        for (Stage stage : stages) {
            for (Good good : Cost.GOODS) {
                // Mehr passt nie ins Lager, das Vorhaben hinge für immer
                if (stage.cost().of(good) > Store.BASE - 6) {
                    throw new IllegalArgumentException(id + ": höchstens " + (Store.BASE - 6) + " Lasten " + good.title()
                        + " je Stufe, gefunden: " + stage.cost().of(good));
                }
            }
        }
        natures = Set.copyOf(natures);
        needs = Set.copyOf(needs);
        stages = List.copyOf(stages);
    }

    public Stage stage(int number) {
        return stages.get(Math.clamp(number, 1, stages.size()) - 1);
    }

    boolean land() {
        return size > 0;
    }

    /** Teil einer Anlage. Er entsteht nur, wo ihn der Stadtplan vorsieht, und zählt nicht als Haus. */
    public boolean staked() {
        return spot() == Spot.ANLAGE;
    }

    boolean fits(Settlement place) {
        return natures.isEmpty() || natures.contains(place.nature().id())
            || place.growth == Growth.STARTORT && natures.contains(Growth.ONLY_THERE);
    }

    public Spot spot() {
        return portrait.spot();
    }

    Work onlyInStartPlace() {
        return new Work(id, noun, craft, size, perPlace, perWorld, Set.of(Growth.ONLY_THERE), needs, stages, portrait);
    }

    Work called(String noun) {
        return new Work(id, Noun.of(noun), craft, size, perPlace, perWorld, natures, needs, stages, portrait);
    }

    Work only(Nature... natures) {
        Set<String> ids = Arrays.stream(natures).map(Nature::id).collect(Collectors.toSet());
        return new Work(id, noun, craft, size, perPlace, perWorld, ids, needs, stages, portrait);
    }

    Work most(int perPlace, int perWorld) {
        return new Work(id, noun, craft, size, perPlace, perWorld, natures, needs, stages, portrait);
    }

    Work after(Craft... needs) {
        return new Work(id, noun, craft, size, perPlace, perWorld, natures, Set.of(needs), stages, portrait);
    }

    /** Zweck, Lage und Aussehen, wenn sie anders sind als sonst bei dieser Gebäudeart. */
    Work with(String purpose, Spot spot, String look) {
        return new Work(id, noun, craft, size, perPlace, perWorld, natures, needs, stages, new Portrait(purpose, spot, look));
    }

    static Work of(String id, Craft craft, int size, Stage... stages) {
        return new Work(id, stages[0].noun(), craft, size, MANY, MANY, Set.of(), Set.of(), List.of(stages), Portrait.of(craft));
    }
}
