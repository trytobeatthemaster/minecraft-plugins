package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.memory.MemoryKey;

/** Läuft zu einem Kind und bringt es nach Hause. */
final class FetchAct implements Body.Act {

    private final Resident adult;
    private final Choice choice;
    private final Scene scene;
    private final Stagehand hand;
    private final Resident child;
    private boolean together;
    private boolean over;

    FetchAct(Resident adult, Choice choice, Scene scene) {
        this.adult = adult;
        this.choice = choice;
        this.scene = scene;
        hand = adult.hand();
        child = scene.company().childInDanger(adult);
    }

    @Override
    public Body.Status tick() {
        if (child == null || !child.villager().isValid()
            || child.villager().getWorld() != adult.villager().getWorld()) {
            return Body.Status.failed(Reason.TARGET_GONE);
        }
        if (!together) {
            hand.lookAt(child.villager());
            Body.Status way = hand.approach(child.villager().getLocation(), 2.2, Stagehand.HURRY);
            if (way != null) {
                return way;
            }
            if (!scene.company().take(child, Priority.GEFAHR, new Holding(), reason -> { })) {
                return Body.Status.DONE;
            }
            together = true;
            hand.sound(Sound.ENTITY_VILLAGER_AMBIENT, 0.6f, 1.2f);
            scene.voice().line(adult.mind(), choice.deed()).ifPresent(line -> hand.say(adult.mind().name(), line));
        }
        Location home = home();
        return home == null || hand.approach(home, 2.5, Stagehand.HURRY) != Body.Status.RUNNING ? Body.Status.DONE
            : Body.Status.RUNNING;
    }

    private Location home() {
        for (Resident one : new Resident[] {adult, child}) {
            Location bed = one.villager().getMemory(MemoryKey.HOME);
            if (bed != null && bed.getWorld() == adult.villager().getWorld()) {
                return bed;
            }
        }
        return null;
    }

    @Override
    public void stop() {
        over = true;
    }

    /** Das Kind an der Hand: läuft mit, bis der Erwachsene fertig ist. */
    private final class Holding implements Body.Act {
        @Override
        public Body.Status tick() {
            if (over) {
                return Body.Status.DONE;
            }
            child.hand().pose(Pose.GERADEAUS);
            child.hand().lookAt(adult.villager());
            child.hand().approach(adult.villager().getLocation(), 1.6, Stagehand.HURRY);
            return Body.Status.RUNNING;
        }
    }
}
