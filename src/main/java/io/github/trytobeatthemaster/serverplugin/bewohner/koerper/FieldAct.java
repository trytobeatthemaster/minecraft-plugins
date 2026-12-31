package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;

/** Feldgang: sieht sich drei Pflanzen an und findet sie gut oder nicht. Ernten und Säen macht Vanilla. */
final class FieldAct implements Body.Act {

    private static final int PLANTS = 3;
    private static final int LOOK_TICKS = 60;
    private static final int REACH = 5;

    private final Resident resident;
    private final Stagehand hand;
    private final Scene scene;
    private final Choice choice;
    private final List<Block> plants;
    private int since = -1;
    private boolean judged;

    FieldAct(Resident resident, Choice choice, Scene scene) {
        this.resident = resident;
        this.choice = choice;
        this.scene = scene;
        hand = resident.hand();
        plants = plants(resident.villager().getWorld().getBlockAt(choice.place().x(), choice.place().y(), choice.place().z()));
    }

    private static List<Block> plants(Block soil) {
        List<Block> found = new ArrayList<>();
        for (int x = -REACH; x <= REACH; x++) {
            for (int z = -REACH; z <= REACH; z++) {
                Block block = soil.getRelative(x, 1, z);
                if (block.getRelative(0, -1, 0).getType() == Material.FARMLAND && block.getBlockData() instanceof Ageable) {
                    found.add(block);
                }
            }
        }
        Collections.shuffle(found);
        return new ArrayList<>(found.subList(0, Math.min(PLANTS, found.size())));
    }

    @Override
    public Body.Status tick() {
        hand.hold(Material.WHEAT_SEEDS);
        if (plants.isEmpty()) {
            return since < 0 ? Body.Status.failed(Reason.TARGET_GONE) : Body.Status.DONE;
        }
        int now = Bukkit.getCurrentTick();
        Block plant = plants.getFirst();
        Location at = plant.getLocation().add(0.5, 0.3, 0.5);
        hand.look(() -> at);
        if (since < 0 || judged && now - since >= LOOK_TICKS) {
            Body.Status way = hand.approach(at, 2, Stagehand.STROLL);
            if (way != null) {
                return way;
            }
            since = now;
            judged = false;
            return Body.Status.RUNNING;
        }
        if (!judged && now - since >= LOOK_TICKS / 2) {
            judged = true;
            judge(plant, at);
        }
        if (now - since >= LOOK_TICKS) {
            plants.removeFirst();
            hand.pose(Pose.GERADEAUS);
        }
        return Body.Status.RUNNING;
    }

    private void judge(Block plant, Location at) {
        boolean ripe = plant.getBlockData() instanceof Ageable crop && crop.getAge() == crop.getMaximumAge();
        if (ripe) {
            hand.pose(Pose.NICKEN);
            hand.sound(Sound.ENTITY_VILLAGER_YES, 0.4f, 1);
            hand.particles(Particle.HAPPY_VILLAGER, 4, at);
        } else {
            resident.villager().shakeHead();
            hand.sound(Sound.BLOCK_CROP_BREAK, 0.4f, 1);
        }
        if (plants.size() == 2) {
            scene.voice().line(resident.mind(), choice.deed()).ifPresent(line -> hand.say(resident.mind().name(), line));
        }
    }
}
