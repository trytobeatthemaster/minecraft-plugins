package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Sheep;
import org.bukkit.persistence.PersistentDataType;

final class Fold {

    private final Township town;
    private final Journal book;
    private final NamespacedKey mark;
    private final NamespacedKey shorn;
    private final World world;
    private int day;
    private int turn;

    Fold(Township town, Journal book, NamespacedKey mark, NamespacedKey shorn) {
        this.town = town;
        this.book = book;
        this.mark = mark;
        this.shorn = shorn;
        world = town.world();
    }

    private String slot(Parcel parcel, int number) {
        return town.town().site(parcel.building()) + "/" + number;
    }

    private boolean ours(Sheep sheep, String slot) {
        return sheep.isValid() && slot.equals(sheep.getPersistentDataContainer().get(mark, PersistentDataType.STRING));
    }

    void tick(Parcel parcel, int today) {
        day = today;
        for (int x = parcel.minX() >> 4; x <= parcel.maxX() >> 4; x++) {
            for (int z = parcel.minZ() >> 4; z <= parcel.maxZ() >> 4; z++) {
                if (!world.isChunkLoaded(x, z) || !world.getChunkAt(x, z).isEntitiesLoaded()) {
                    return;
                }
            }
        }
        String vacant = null;
        for (int n = 0; n < SheepSlot.SIZE; n++) {
            String slot = slot(parcel, n);
            SheepSlot animal = book.flock.get(slot);
            if (animal != null) {
                Sheep sheep = world.getEntity(animal.id()) instanceof Sheep found && ours(found, slot) ? found : null;
                SheepSlot now = animal.seen(sheep != null, day);
                if (!now.equals(animal)) {
                    remember(slot, now);
                }
                if (sheep != null) {
                    grow(sheep);
                }
                if (!now.replace(day)) {
                    continue;
                }
            }
            vacant = slot;
        }
        if (vacant != null) {
            arrive(parcel, vacant);
        }
    }

    private void grow(Sheep sheep) {
        var data = sheep.getPersistentDataContainer();
        if (!sheep.isSheared()) {
            data.remove(shorn);
        } else if (!data.has(shorn)) {
            data.set(shorn, PersistentDataType.INTEGER, day);
        } else if (SheepSlot.wool(data.getOrDefault(shorn, PersistentDataType.INTEGER, day), day)) {
            sheep.setSheared(false);
            data.remove(shorn);
        }
    }

    private void remember(String slot, SheepSlot animal) {
        book.flock.put(slot, animal);
        book.save();
    }

    private void arrive(Parcel parcel, String slot) {
        // Nach einem Absturz kann das Tier schon gespeichert sein, seine Nummer aber noch fehlen.
        for (Sheep sheep : world.getNearbyEntitiesByType(Sheep.class, new Location(world, parcel.x(), parcel.floor(), parcel.z()),
            Math.max(parcel.width(), parcel.depth()))) {
            if (ours(sheep, slot)) {
                remember(slot, new SheepSlot(sheep.getUniqueId(), -1));
                return;
            }
        }
        int index = Math.floorMod(turn++, (parcel.width() - 2) * (parcel.depth() - 2));
        int x = parcel.minX() + 1 + index % (parcel.width() - 2);
        int z = parcel.minZ() + 1 + index / (parcel.width() - 2);
        Location at = town.outdoors(x + 0.5, z + 0.5);
        if (at == null || Math.abs(at.getY() - parcel.floor() - 1) > 3
            || !world.getNearbyLivingEntities(at, 1).isEmpty()) {
            return;
        }
        Material ground = at.getBlock().getRelative(0, -1, 0).getType();
        if (ground != Material.GRASS_BLOCK && ground != Material.DIRT && ground != Material.COARSE_DIRT
            && ground != Material.SNOW_BLOCK && ground != Material.SNOW && ground != Material.PODZOL) {
            return;
        }
        // Für den Sichtstrahl müssen auch die Chunks bis zum Zuschauer geladen sein.
        if (world.getPlayers().stream().map(player -> player.getEyeLocation().distance(at)).anyMatch(distance ->
            distance < 98 && !Work.loaded(world, x, z, (int) Math.ceil(distance) + 1)) || Township.watched(at)) {
            return;
        }
        Sheep sheep = world.spawn(at, Sheep.class, own -> {
            own.setPersistent(true);
            own.setRemoveWhenFarAway(false);
            own.getPersistentDataContainer().set(mark, PersistentDataType.STRING, slot);
        });
        if (sheep.isValid()) {
            remember(slot, new SheepSlot(sheep.getUniqueId(), -1));
        }
    }

    Work work(Parcel parcel) {
        for (int n = 0; n < SheepSlot.SIZE; n++) {
            String slot = slot(parcel, n);
            SheepSlot animal = book.flock.get(slot);
            if (animal == null || !(world.getEntity(animal.id()) instanceof Sheep sheep) || !ours(sheep, slot)
                || sheep.isSheared() || !parcel.owns(sheep.getLocation().getBlockX(), sheep.getLocation().getBlockZ())) {
                continue;
            }
            return new Work(new Point(parcel.x(), parcel.z()), sheep.getLocation()) {
                private boolean done;

                @Override
                boolean step(Stagehand hand, int elapsed) {
                    if (!ours(sheep, slot) || sheep.getWorld() != world) {
                        return false;
                    }
                    hand.lookAt(sheep);
                    if (elapsed >= 90 && !done) {
                        if (sheep.isSheared() || sheep.getWorld() != world || sheep.getLocation().distanceSquared(hand.villager().getLocation()) > 16) {
                            return false;
                        }
                        sheep.setSheared(true);
                        sheep.getPersistentDataContainer().set(shorn, PersistentDataType.INTEGER, day);
                        hand.sound(Sound.ENTITY_SHEEP_SHEAR, 0.7f, 1);
                        done = true;
                    }
                    return true;
                }
            };
        }
        return null;
    }
}
