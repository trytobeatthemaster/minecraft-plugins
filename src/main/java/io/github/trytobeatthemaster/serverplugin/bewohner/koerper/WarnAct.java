package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Layer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Mob;
import org.bukkit.entity.memory.MemoryKey;

/** Ruft, was er sieht und wo, holt den Golem und bringt sich in Sicherheit. Mutige bleiben stehen und passen auf. */
final class WarnAct implements Body.Act {

    private static final int SHOUT_TICKS = 30;
    private static final double GOLEM_NEAR = 24;
    private static final double KEEP_AWAY = 10;
    private static final String[] DIRECTIONS = {"Süden", "Südwesten", "Westen", "Nordwesten", "Norden", "Nordosten", "Osten",
        "Südosten"};

    private final Resident resident;
    private final Scene scene;
    private final Stagehand hand;
    private final Mob foe;
    private final int ticks;
    private final int since = Bukkit.getCurrentTick();
    private final boolean brave;
    private IronGolem golem;
    private boolean shouted;

    WarnAct(Resident resident, Choice choice, Scene scene) {
        this.resident = resident;
        this.scene = scene;
        hand = resident.hand();
        foe = resident.foe();
        ticks = choice.deed().ticks();
        brave = resident.mind().adult() && resident.mind().traits().get(Trait.MUTIG) > 0;
        resident.warned();
    }

    @Override
    public Body.Status tick() {
        int age = Bukkit.getCurrentTick() - since;
        if (foe == null || !foe.isValid() || foe.getWorld() != resident.villager().getWorld() || age >= ticks) {
            return Body.Status.DONE;
        }
        hand.lookAt(foe);
        if (!shouted) {
            shouted = true;
            hand.stand();
            shout();
        }
        if (age < SHOUT_TICKS) {
            return Body.Status.RUNNING;
        }
        double distance = foe.getLocation().distance(resident.villager().getLocation());
        if (brave && distance > KEEP_AWAY) {
            hand.stand();
            return Body.Status.RUNNING;
        }
        Location refuge = refuge();
        if (refuge == null || hand.approach(refuge, 2.5, Stagehand.HURRY) != Body.Status.RUNNING) {
            hand.stand();
            hand.pose(Pose.UMSCHAUEN);
        }
        return Body.Status.RUNNING;
    }

    private void shout() {
        hand.sound(Sound.ENTITY_VILLAGER_NO, 0.6f, 1.3f);
        hand.particles(Particle.SPLASH, 10, resident.villager().getEyeLocation().add(0, 0.4, 0));
        golem = Sights.golem(resident.villager()).orElse(null);
        // Neben einem Creeper richtet ein Golem nur Schaden an
        if (golem != null && golem.getTarget() == null && !(foe instanceof Creeper) && golem.hasLineOfSight(foe)) {
            golem.setTarget(foe);
        }
        if (scene.company().firstToSee(foe)) {
            hand.bubbles().announce(resident.villager(), Layer.EVERYDAY, resident.mind().name(),
                "Achtung, " + name(foe) + "! Im " + direction(resident.villager().getLocation(), foe.getLocation()) + "!");
        }
    }

    /** Zum Golem, wenn einer da ist, sonst nach Hause. */
    private Location refuge() {
        if (golem != null && golem.isValid() && !(foe instanceof Creeper) && golem.getWorld() == foe.getWorld()
            && golem.getLocation().distance(resident.villager().getLocation()) < GOLEM_NEAR
            && golem.getLocation().distance(foe.getLocation()) > KEEP_AWAY) {
            return golem.getLocation();
        }
        Location bed = resident.villager().getMemory(MemoryKey.HOME);
        return bed != null && bed.getWorld() == foe.getWorld() ? bed : null;
    }

    static String direction(Location from, Location to) {
        // Wie Minecraft: 0 Grad ist Süden, dann im Uhrzeigersinn
        double yaw = Math.toDegrees(Math.atan2(from.getX() - to.getX(), to.getZ() - from.getZ()));
        return DIRECTIONS[Math.floorMod(Math.round(yaw / 45), DIRECTIONS.length)];
    }

    private static String name(Mob foe) {
        return switch (foe.getType()) {
            case ZOMBIE, ZOMBIE_VILLAGER, HUSK, DROWNED -> "ein Zombie";
            case SKELETON, STRAY, BOGGED, PARCHED -> "ein Skelett";
            case CREEPER -> "ein Creeper";
            case SPIDER, CAVE_SPIDER -> "eine Spinne";
            case WITCH -> "eine Hexe";
            case PILLAGER, VINDICATOR, EVOKER, ILLUSIONER, RAVAGER -> "Plünderer";
            default -> "ein Monster";
        };
    }
}
