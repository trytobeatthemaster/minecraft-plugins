package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Animals;

/** Geht zur Weide und zählt die Tiere. Verliebt keine, das würde sie vermehren. */
final class HerdAct implements Body.Act {

    private static final List<String> COUNTS = List.of("Eins. Das war einfach.", "Eins, zwei. Alle da.",
        "Eins, zwei, drei. Passt.", "Eins, zwei, drei, vier. Hat sich eins bewegt?", "Fünf. Oder eins fünfmal.",
        "Vier, fünf, sechs. Haltet doch mal still!");

    private final Resident resident;
    private final Stagehand hand;
    private final Animals animal;
    private final int ticks;
    private int since = -1;
    private int nextHeart;

    HerdAct(Resident resident, Choice choice, Scene scene) {
        this.resident = resident;
        hand = resident.hand();
        ticks = choice.deed().ticks();
        animal = Sights.animal(resident.villager()).orElse(null);
    }

    @Override
    public Body.Status tick() {
        if (animal == null || !animal.isValid()) {
            return Body.Status.failed(Reason.TARGET_GONE);
        }
        hand.hold(Material.WHEAT);
        hand.lookAt(animal);
        int now = Bukkit.getCurrentTick();
        if (since < 0) {
            Body.Status way = hand.approach(animal.getLocation(), 3.5, Stagehand.STROLL);
            if (way != null) {
                return way;
            }
            since = now;
            nextHeart = now + 40;
            hand.pose(Pose.NICKEN);
            int herd = Sights.herd(animal).size();
            hand.say(resident.mind().name(), COUNTS.get(Math.clamp(herd, 1, COUNTS.size()) - 1));
        } else if (now >= nextHeart) {
            nextHeart = now + 60;
            hand.particles(Particle.HEART, 1, animal.getEyeLocation().add(0, 0.6, 0));
        }
        return now - since >= ticks ? Body.Status.DONE : Body.Status.RUNNING;
    }
}
