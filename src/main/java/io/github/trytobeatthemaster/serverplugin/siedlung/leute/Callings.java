package io.github.trytobeatthemaster.serverplugin.siedlung.leute;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Citizen;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Job;
import org.bukkit.entity.Villager;

/** Aufgabe im Ort und Vanilla-Beruf. Die Aufgabe vergibt der Ort, der Beruf bestimmt nur Kleidung und Handel. */
final class Callings {

    private Callings() {
    }

    static void name(Citizen citizen, Mind mind) {
        mind.employ(citizen.job() == null || !mind.adult() ? "" : citizen.job().title(mind.female()));
    }

    /** Wer noch keinen Beruf hat, zieht sich passend an. Wer schon gehandelt hat, behält seinen, sonst wären seine Angebote weg. */
    static void dress(Citizen citizen, Resident resident) {
        Villager villager = resident.villager();
        if (citizen.job() == null || !resident.mind().adult() || !villager.isAdult() || villager.isTrading()
            || villager.getProfession() != Villager.Profession.NONE || villager.getVillagerExperience() > 0) {
            return;
        }
        villager.setProfession(profession(citizen.job()));
        // Ohne Erfahrung nähme ihm Vanilla den Beruf gleich wieder ab, weil er keine Werkbank dazu hat
        villager.setVillagerExperience(1);
    }

    private static Villager.Profession profession(Job job) {
        return switch (job) {
            case BAUER, BAECKER -> Villager.Profession.FARMER;
            case FISCHER -> Villager.Profession.FISHERMAN;
            case HIRTE -> Villager.Profession.SHEPHERD;
            case HOLZ -> Villager.Profession.FLETCHER;
            case STEIN -> Villager.Profession.MASON;
            case METALL -> Villager.Profession.ARMORER;
            case SCHMIED -> Villager.Profession.TOOLSMITH;
            case HAENDLER -> Villager.Profession.CARTOGRAPHER;
            case HANDWERK -> Villager.Profession.LEATHERWORKER;
        };
    }
}
