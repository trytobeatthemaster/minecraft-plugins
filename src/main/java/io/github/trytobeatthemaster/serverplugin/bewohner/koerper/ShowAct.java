package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import org.bukkit.Bukkit;
import org.bukkit.Location;

/** Hingehen und etwas zeigen. Reicht für die meisten Handlungen. */
final class ShowAct implements Body.Act {

    private static final int LINE_AFTER = 20;
    private static final double WORKPLACE = 2.6;

    private final Resident resident;
    private final Choice choice;
    private final Scene scene;
    private final Performance performance;
    private int since = -1;
    private boolean spoken;

    ShowAct(Resident resident, Choice choice, Scene scene) {
        this.resident = resident;
        this.choice = choice;
        this.scene = scene;
        performance = new Performance(resident.hand(), choice.deed().show(resident.mind()));
        if (choice.deed().faces()) {
            Location place = resident.location(choice.place()).add(0, 0.8, 0);
            performance.at(place);
            resident.hand().look(() -> place);
        }
    }

    @Override
    public Body.Status tick() {
        int now = Bukkit.getCurrentTick();
        if (since < 0) {
            if (!choice.deed().besides()) {
                performance.carry();
                Body.Status way = resident.hand().approach(resident.location(choice.place()), choice.deed().near(),
                    Stagehand.STROLL);
                if (way != null) {
                    return way;
                }
            }
            since = now;
        } else if (choice.deed().besides()
            && resident.villager().getLocation().distance(resident.location(choice.place())) > WORKPLACE) {
            return Body.Status.DONE;
        }
        performance.tick(now - since > choice.deed().ticks() / 2);
        if (!spoken && now - since >= LINE_AFTER) {
            spoken = true;
            scene.voice().line(resident.mind(), choice.deed())
                .ifPresent(line -> resident.hand().say(resident.mind().name(), line));
        }
        return now - since >= choice.deed().ticks() ? Body.Status.DONE : Body.Status.RUNNING;
    }
}
