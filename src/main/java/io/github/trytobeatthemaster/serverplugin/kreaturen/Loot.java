package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Formation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;

/** Päckchen an der Glocke. Träger holen sie, Spieler bringen fallen gelassene per Rechtsklick zurück. */
final class Loot extends EventPart {

    private enum State { HOME, CARRIED, DROPPED, GONE }

    private static final class Piece {
        final Location home;
        final PresentLook look;
        final Interaction button;
        Location spot;
        State state = State.HOME;
        UUID carrier;

        Piece(Location home, PresentLook look, Interaction button) {
            this.home = home;
            this.look = look;
            this.button = button;
            this.spot = home;
        }
    }

    private final List<Piece> pieces = new ArrayList<>();
    private final float clickSize;

    Loot(Stage stage, GroupEvent event, int count, float size) {
        super(stage, event);
        clickSize = size + 0.4f;
        Location center = event.center();
        for (int i = 0; i < count; i++) {
            Formation.Offset offset = Formation.circle(i, count, 2, 30);
            Location ground = Stage.ground(center, center.getX() + offset.x(), center.getZ() + offset.z(), 3);
            Location home = ground != null ? ground : center.clone().add(offset.x(), 0, offset.z());
            Interaction button = stage.helper(home, Interaction.class, area -> {
                size(area, clickSize);
                area.setResponsive(true);
            });
            pieces.add(new Piece(home, new PresentLook(stage, home, size, 0), button));
            Stage.particles(home.clone().add(0, 0.5, 0), Particle.HAPPY_VILLAGER, 8, 0.3);
        }
    }

    /** Noch da, egal ob an der Glocke, unterwegs oder fallen gelassen. */
    int remaining() {
        return (int) pieces.stream().filter(piece -> piece.state != State.GONE).count();
    }

    boolean complete() {
        return remaining() == pieces.size();
    }

    /** Nächstes freies Päckchen, null wenn keins herumliegt. */
    Location nearestFree(Location from) {
        return pieces.stream().filter(Loot::free).map(piece -> piece.spot)
            .min(Comparator.comparingDouble(spot -> spot.distanceSquared(from))).orElse(null);
    }

    private static boolean free(Piece piece) {
        return piece.state == State.HOME || piece.state == State.DROPPED;
    }

    boolean carries(Mob mob) {
        return pieces.stream().anyMatch(piece -> mob.getUniqueId().equals(piece.carrier));
    }

    boolean take(Mob mob) {
        Piece piece = pieces.stream().filter(Loot::free)
            .filter(candidate -> Director.flatDistance(candidate.spot, mob.getLocation()) < 2.5)
            .findFirst().orElse(null);
        if (piece == null || carries(mob)) {
            return false;
        }
        piece.state = State.CARRIED;
        piece.carrier = mob.getUniqueId();
        size(piece.button, 0);
        piece.look.ride(mob);
        Stage.sound(mob.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 0.6f);
        return true;
    }

    /** Der Träger ist gefallen oder hat genug. */
    void drop(Mob mob) {
        for (Piece piece : pieces) {
            if (mob.getUniqueId().equals(piece.carrier)) {
                Location here = mob.getLocation();
                Location ground = Stage.ground(here, here.getX(), here.getZ(), 6);
                place(piece, ground != null ? ground : here, State.DROPPED);
                Stage.sound(here, Sound.BLOCK_WOOL_FALL, 0.6f, 0.7f);
            }
        }
    }

    private void place(Piece piece, Location spot, State state) {
        piece.carrier = null;
        piece.state = state;
        piece.spot = spot;
        piece.look.moveTo(spot);
        piece.button.teleport(spot);
        size(piece.button, clickSize);
    }

    /** Getragene Päckchen sind nicht anklickbar. */
    private static void size(Interaction button, float size) {
        button.setInteractionWidth(size);
        button.setInteractionHeight(size);
    }

    /** Entkommen, das Päckchen ist verloren. */
    void lose(Mob mob) {
        for (Piece piece : pieces) {
            if (mob.getUniqueId().equals(piece.carrier)) {
                piece.state = State.GONE;
                piece.carrier = null;
                piece.look.remove();
                piece.button.remove();
            }
        }
    }

    @Override
    void second(int seconds) {
        for (Piece piece : pieces) {
            if (piece.state == State.DROPPED) {
                Stage.particles(piece.spot.clone().add(0, 0.8, 0), Particle.WAX_ON, 4, 0.3);
            }
        }
    }

    @Override
    boolean broken() {
        return pieces.stream().anyMatch(piece -> piece.state != State.GONE && !piece.button.isValid());
    }

    @Override
    boolean click(Entity entity, Player player) {
        for (Piece piece : pieces) {
            if (piece.button.equals(entity)) {
                if (piece.state == State.DROPPED) {
                    place(piece, piece.home, State.HOME);
                    Stage.sound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.6f);
                    Stage.particles(piece.home.clone().add(0, 0.6, 0), Particle.HAPPY_VILLAGER, 12, 0.4);
                    event.giftReturned(player);
                }
                return true;
            }
        }
        return false;
    }

    @Override
    void stop(boolean finished) {
        for (Piece piece : pieces) {
            piece.look.remove();
            piece.button.remove();
        }
    }
}
