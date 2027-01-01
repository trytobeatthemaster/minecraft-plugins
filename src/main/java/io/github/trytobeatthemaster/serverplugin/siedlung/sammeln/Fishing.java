package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;

final class Fishing {

    private final Township town;
    private Location bank;
    private Location water;
    private int turn;

    Fishing(Township town) {
        this.town = town;
    }

    void tick(Parcel pier) {
        if (water != null) {
            if (!Work.loaded(bank) || !bank.getBlock().isPassable() || !bank.getBlock().getRelative(0, -1, 0).isSolid()
                || !open(water)) {
                water = null;
            } else if (pier == null || Math.hypot(pier.x() - bank.getX(), pier.z() - bank.getZ()) <= 18) {
                return;
            }
        }
        World world = town.world();
        int n = turn++;
        boolean nearby = pier != null && n % 2 == 0;
        if (!nearby && water != null) {
            return;
        }
        int size = nearby ? 25 : 151;
        int at = Math.floorMod((nearby ? n / 2 : n) * 391, size * size);
        int x = (nearby ? pier.x() : town.town().x()) + at % size - size / 2;
        int z = (nearby ? pier.z() : town.town().z()) + at / size - size / 2;
        if (!Work.loaded(world, x, z, 4)) {
            return;
        }
        int y = world.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE);
        Location surface = new Location(world, x + 0.5, y, z + 0.5);
        if (!open(surface)) {
            return;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (world.getType(x + dx, y, z + dz) != Material.WATER || !world.getType(x + dx, y + 1, z + dz).isAir()) {
                    return;
                }
            }
        }
        for (int[] step : new int[][] {{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
            Location stand = town.outdoors(x + step[0] + 0.5, z + step[1] + 0.5);
            if (stand != null && stand.getY() > y && stand.getY() <= y + 3) {
                bank = stand;
                water = surface;
                return;
            }
        }
    }

    private static boolean open(Location water) {
        return Work.loaded(water) && water.getBlock().getType() == Material.WATER
            && water.getBlock().getRelative(0, -1, 0).getType() == Material.WATER
            && water.getWorld().getHighestBlockYAt(water, HeightMap.WORLD_SURFACE) == water.getBlockY();
    }

    Work work() {
        if (water == null || !open(water) || !Work.loaded(bank)) {
            return null;
        }
        Location surface = water;
        Location splash = surface.clone().add(0, 0.95, 0);
        return new Work(new Point(bank.getBlockX(), bank.getBlockZ()), bank) {
            private ItemDisplay fish;
            private int next;

            @Override
            boolean step(Stagehand hand, int elapsed) {
                if (!open(surface)) {
                    return false;
                }
                hand.look(() -> splash);
                if (elapsed >= next) {
                    next = elapsed + 45;
                    splash.getWorld().spawnParticle(Particle.SPLASH, splash, 14, 0.25, 0.1, 0.25, 0);
                    hand.sound(Sound.ENTITY_FISHING_BOBBER_SPLASH, 0.5f, 1);
                }
                if (elapsed >= 210) {
                    if (fish == null) {
                        fish = splash.getWorld().spawn(splash, ItemDisplay.class, display -> {
                            display.setPersistent(false);
                            display.setItemStack(new ItemStack(Material.COD));
                            display.setTeleportDuration(3);
                        });
                    }
                    double t = Math.min(1, (elapsed - 210) / 26.0);
                    Location at = splash.clone().add(hand.villager().getEyeLocation().subtract(splash).multiply(t))
                        .add(0, 5 * t * (1 - t), 0);
                    if (loaded(at)) {
                        fish.teleport(at);
                    }
                }
                return true;
            }

            @Override
            void end() {
                if (fish != null) {
                    fish.remove();
                }
            }
        };
    }
}
