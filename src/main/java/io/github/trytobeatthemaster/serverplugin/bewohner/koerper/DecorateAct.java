package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import org.bukkit.Sound;

/** Hält eine Laterne hoch, danach hängt sie neben der Tür. */
final class DecorateAct implements Body.Act {

    private final Resident resident;
    private final Choice choice;
    private final Scene scene;
    private final ShowAct show;

    DecorateAct(Resident resident, Choice choice, Scene scene) {
        this.resident = resident;
        this.choice = choice;
        this.scene = scene;
        show = new ShowAct(resident, choice, scene);
    }

    @Override
    public Body.Status tick() {
        Body.Status status = show.tick();
        if (status == Body.Status.DONE) {
            scene.ornaments().hang(resident.villager().getWorld(), resident.village(), choice.place());
            resident.hand().sound(Sound.BLOCK_LANTERN_PLACE, 0.5f, 1);
        }
        return status;
    }
}
