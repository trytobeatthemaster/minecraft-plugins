package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import org.bukkit.Material;
import org.bukkit.Sound;

/** Der Gastgeber bringt etwas mit, nach der Hälfte hält es der andere. */
final class HandOverAct extends GatherAct {

    private Resident giver;
    private Material present;
    private boolean handed;

    HandOverAct(Resident resident, Choice choice, Scene scene) {
        super(resident, choice, scene);
    }

    @Override
    void perform(int now) {
        lookAround();
        if (giver == null) {
            giver = scene.residents().apply(gathering.host());
            present = giver == null ? null : new Performance(giver.hand(), gathering.deed().show(giver.mind())).prop();
        }
        Stagehand hand = resident.hand();
        boolean mine = giver == resident;
        boolean late = now - gathering.turnAt() > gathering.deed().ticks() / 2;
        hand.hold(mine == late ? null : present);
        hand.pose(late ? Pose.NICKEN : Pose.GERADEAUS);
        if (late && !handed) {
            handed = true;
            hand.sound(mine ? Sound.ENTITY_VILLAGER_TRADE : Sound.ENTITY_VILLAGER_YES, 0.4f, 1);
            if (!mine) {
                performance.burst();
            }
        }
    }
}
