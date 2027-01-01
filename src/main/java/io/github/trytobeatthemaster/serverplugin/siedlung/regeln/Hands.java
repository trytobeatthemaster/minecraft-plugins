package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import java.util.Objects;
import java.util.UUID;

/**
 * Was Spieler tun können. Alles freiwillig, alles braucht einen {@link Actor}, und wer nichts tut, verpasst nichts. Die
 * Grenzen stehen hier, Dank und Freundschaft regelt die {@code Chronicle}.
 */
public final class Hands {

    private static final int LONGEST_NAME = 24;
    private static final int MOST_WORDS = 2;
    private static final int MEDIATED = 15;
    private static final int COMFORT = 2;
    private static final int MOST_LOADS = 6;

    private final Realm realm;
    private final int day;

    public Hands(Realm realm, int day) {
        this.realm = realm;
        this.day = day;
    }

    /** Material für das laufende Vorhaben. Liefert, wie viele Lasten gebraucht wurden. */
    public int donate(String place, Actor player, Good good, int loads) {
        Settlement settlement = settlement(place, player);
        Project project = settlement == null ? null : settlement.gathering();
        if (project == null) {
            return 0;
        }
        Cost cost = realm.cost(settlement, project.motion());
        for (int i = 0; i < Cost.GOODS.length; i++) {
            if (Cost.GOODS[i] == good) {
                int taken = Math.clamp(cost.of(good) - project.donated[i], 0, Math.max(0, loads));
                project.donated[i] += taken;
                if (taken > 0) {
                    remember(project, player);
                }
                return taken;
            }
        }
        return 0;
    }

    /** Zettel am Aushang, einer je Spieler und Rat. */
    public boolean wish(String place, Actor player, Lack lack) {
        Settlement settlement = settlement(place, player);
        return settlement != null && lack != null && settlement.wishes.putIfAbsent(player.id(), lack) == null;
    }

    /** Gutes Wort vor der Abstimmung. Alle Spieler zusammen bewegen höchstens zwei Stimmen. */
    public boolean word(String place, Actor player, UUID resident, Standing standing) {
        Settlement settlement = settlement(place, player);
        if (settlement == null || settlement.agenda.isEmpty() || settlement.words.size() >= MOST_WORDS
            || settlement.citizen(resident).isEmpty() || !standing.atLeast(Standing.FREMD)) {
            return false;
        }
        return settlement.words.putIfAbsent(resident, standing.atLeast(Standing.BEFREUNDET) ? 2 : 1) == null;
    }

    /** Pflöcke gezogen: Der Ort nimmt den anderen Platz. */
    public boolean pullPegs(String place, Actor player) {
        Settlement settlement = settlement(place, player);
        if (settlement == null || settlement.agenda.isEmpty() || settlement.pegsPulled
            || settlement.agenda.stream().noneMatch(motion -> motion.other() != null)) {
            return false;
        }
        settlement.pegsPulled = true;
        return true;
    }

    /** Mitgebaut, je 10 richtige Blöcke eine Last. */
    public int build(String place, Actor player, int loads) {
        Project project = project(place, player);
        if (project == null || project.phase != Project.Phase.BAU || !realm.find(place).grows()) {
            return 0;
        }
        // Das Richtfest bleibt den Bewohnern
        int done = Math.clamp(loads, 0, Math.min(MOST_LOADS, project.left - 1));
        project.left -= done;
        if (done > 0) {
            remember(project, player);
        }
        return done;
    }

    /** Nur wer geholfen hat, darf einen Namen vorschlagen. */
    public boolean name(String place, Actor player, String name) {
        Project project = project(place, player);
        if (project == null || !project.friends.contains(player.name()) || name == null
            || !name.strip().matches("[\\p{L}\\p{N} .,!?'-]{1," + LONGEST_NAME + "}")) {
            return false;
        }
        project.wishedName = name.strip();
        return true;
    }

    /** Vorzeichen beseitigt, zählt als eine Vorkehrung, je Faden einmal. */
    public boolean avert(String place, Actor player) {
        Settlement settlement = settlement(place, player);
        if (settlement == null || settlement.tale == null || settlement.tale.averted > 0) {
            return false;
        }
        settlement.tale.averted = 1;
        return true;
    }

    /** Streit vermittelt, höchstens einmal am Tag je Ort. */
    public boolean mediate(String place, Actor player, UUID one, UUID other, Folk folk) {
        Settlement settlement = settlement(place, player);
        if (settlement == null || settlement.lastMediated == day || settlement.feud(one, other).isEmpty()) {
            return false;
        }
        settlement.lastMediated = day;
        folk.between(one, other, MEDIATED);
        return true;
    }

    /** Mit jemandem geredet, dessen Koffer vor der Tür steht. */
    public boolean comfort(String place, Actor player, UUID resident) {
        Settlement settlement = settlement(place, player);
        Citizen citizen = settlement == null ? null : settlement.citizen(resident).orElse(null);
        if (citizen == null || citizen.packedSince < 0 || citizen.comfortedOn == day) {
            return false;
        }
        citizen.comfortedOn = day;
        citizen.packed = Math.max(0, citizen.packed - COMFORT);
        return true;
    }

    private Settlement settlement(String place, Actor player) {
        Objects.requireNonNull(player, "Beleg des Spielers");
        return realm.find(place);
    }

    private Project project(String place, Actor player) {
        Settlement settlement = settlement(place, player);
        return settlement == null ? null : settlement.project;
    }

    private static void remember(Project project, Actor player) {
        if (!project.friends.contains(player.name())) {
            project.friends.add(player.name());
        }
    }
}
