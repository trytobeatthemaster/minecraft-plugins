package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Formation;
import io.github.trytobeatthemaster.serverplugin.musik.MusicPlayer;
import io.github.trytobeatthemaster.serverplugin.musik.Songs;
import java.util.Comparator;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;

/** Kleine Bausteine, die nur aus Klang, Licht oder einem Wurf bestehen. */
final class Moments {

    private Moments() {
    }

    /** Glockentöne ohne echtes Läuten, das würde Dorfbewohner ins Haus schicken. */
    static final class Chimes extends EventPart {
        Chimes(Stage stage, GroupEvent event) {
            super(stage, event);
        }

        @Override
        void second(int seconds) {
            if (seconds % 5 == 1) {
                Stage.sound(event.center(), Sound.BLOCK_BELL_USE, 0.6f, seconds % 10 == 1 ? 1 : 1.2f);
                Stage.particles(event.center().clone().add(0, 1.2, 0), Particle.NOTE, 4, 0.5);
            }
        }
    }

    /** Musik zum Mittanzen. Wer im Kreis springt, hebt die Stimmung. */
    static final class Music extends EventPart {
        private static final double RADIUS = 9;
        private final MusicPlayer player;
        private final Set<UUID> jumped = new HashSet<>();
        private int songEnds;

        Music(Stage stage, GroupEvent event, MusicPlayer player) {
            super(stage, event);
            this.player = player;
        }

        @Override
        void second(int seconds) {
            jumped.clear();
            if (seconds >= songEnds) {
                Songs.Song song = Songs.WE_WISH_YOU;
                int ticks = song.notes().stream().mapToInt(Songs.Note::units).sum() * song.ticksPerUnit();
                songEnds = seconds + ticks / 20 + 4;
                stage.playersNear(event.center(), 32).forEach(listener -> player.interlude(listener, song));
            }
            Stage.particles(event.center().clone().add(0, 2, 0), Particle.NOTE, 5, 2.5);
        }

        /** Je Spieler zählt höchstens ein Sprung in der Sekunde. */
        void jump(Player dancer) {
            if (dancer.getLocation().distance(event.center()) <= RADIUS && jumped.add(dancer.getUniqueId())) {
                Stage.particles(dancer.getLocation(), Particle.NOTE, 2, 0.4);
                event.cheerUp(1.5);
            }
        }
    }

    static final class Fireworks extends EventPart {
        private static final Color[] COLORS = {
            Color.RED, Color.LIME, Color.fromRGB(0xFFD27A), Color.AQUA, Color.WHITE};

        Fireworks(Stage stage, GroupEvent event) {
            super(stage, event);
        }

        @Override
        void second(int seconds) {
            if (seconds % 5 != 2 || seconds > 25) {
                return;
            }
            int index = seconds / 5;
            Formation.Offset offset = Formation.circle(index, COLORS.length, 6, 0);
            Location spot = event.center().clone().add(offset.x(), 3, offset.z());
            // Als Hilfsentität markiert, und die richten nie Schaden an
            stage.helper(spot, Firework.class, rocket -> {
                var meta = rocket.getFireworkMeta();
                meta.addEffect(FireworkEffect.builder().withColor(COLORS[index]).withFade(Color.WHITE).withFlicker()
                    .with(index % 2 == 0 ? FireworkEffect.Type.STAR : FireworkEffect.Type.BALL_LARGE).build());
                meta.setPower(1);
                rocket.setFireworkMeta(meta);
            });
        }
    }

    /** Horn aus der Richtung, aus der die Bande kommt. */
    static final class Horn extends EventPart {
        Horn(Stage stage, GroupEvent event) {
            super(stage, event);
        }

        @Override
        void second(int seconds) {
            if (seconds % 10 != 2) {
                return;
            }
            for (Player player : stage.playersNear(event.center(), event.plan().radius())) {
                Location ear = player.getLocation();
                Formation.Offset way = Formation.circle(0, 1, 10, event.heading());
                player.playSound(ear.add(way.x(), 0, way.z()), Sound.ITEM_GOAT_HORN_SOUND_2, 0.6f, 0.8f);
            }
        }
    }

    static final class Bread extends EventPart {
        /** Gegenstände verschwinden bei 6000 Ticks */
        private static final int FADING = 5900;

        Bread(Stage stage, GroupEvent event) {
            super(stage, event);
        }

        @Override
        void second(int seconds) {
            if (seconds % 6 != 2) {
                return;
            }
            for (Player player : stage.playersNear(event.center(), event.plan().radius())) {
                Stage.villagers(player.getLocation(), 32).stream().filter(Villager::isAdult).min(Comparator.comparingDouble(
                        villager -> villager.getLocation().distanceSquared(player.getLocation())))
                    .ifPresent(villager -> {
                        Item bread = Presents.toss(hand(villager, player), player.getLocation(),
                            new ItemStack(Material.BREAD, 2));
                        if (event.probe()) {
                            // Nur zum Ansehen, nach fünf Sekunden ist es weg
                            bread.setCanPlayerPickup(false);
                            bread.setTicksLived(FADING);
                        }
                        Stage.sound(villager.getLocation(), Sound.ENTITY_VILLAGER_YES, 0.6f, 1.1f);
                    });
            }
        }

        /** Wer im Haus oder weit weg steht, wirft aus der Richtung seiner Tür. */
        private static Location hand(Villager villager, Player player) {
            Location eye = villager.getEyeLocation();
            if (eye.distance(player.getEyeLocation()) <= 10 && villager.hasLineOfSight(player)) {
                return eye;
            }
            Location near = player.getEyeLocation();
            return near.add(eye.toVector().subtract(near.toVector()).setY(0).normalize().multiply(3));
        }
    }
}
