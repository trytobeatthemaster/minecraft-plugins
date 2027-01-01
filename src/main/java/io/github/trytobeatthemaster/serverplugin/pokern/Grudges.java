package io.github.trytobeatthemaster.serverplugin.pokern;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.Residents;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.AttendAct;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

/** Wer zuletzt verloren hat und das am Tag danach noch loswerden muss. Steht an der Welt und übersteht so einen Neustart. */
final class Grudges {

    private static final double CLOSE = 6;
    private static final int MORNING = 500;
    private static final int EVENING = 9000;

    private final NamespacedKey key;

    Grudges(NamespacedKey key) {
        this.key = key;
    }

    void lost(World world, Resident loser) {
        world.getPersistentDataContainer().set(key, PersistentDataType.STRING, loser.mind().id() + " " + day(world));
    }

    static long day(World world) {
        return world.getFullTime() / 24_000;
    }

    /** Der Verlierer von gestern, wenn er gerade Zeit hat und jemand vor ihm steht. Danach ist es vergessen. */
    Optional<Resident> grumble(World world, Residents residents) {
        String saved = world.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (saved == null) {
            return Optional.empty();
        }
        String[] parts = saved.split(" ");
        long since = day(world) - Long.parseLong(parts[1]);
        if (since == 0 || since == 1 && (world.getTime() < MORNING || world.getTime() > EVENING)) {
            return Optional.empty();
        }
        // Wer die Zeit zurückstellt oder einen Tag lang niemanden trifft, trägt nichts mehr nach
        Optional<Resident> told = since != 1 ? Optional.empty() : residents.of(UUID.fromString(parts[0])).filter(loser -> tells(residents, loser));
        if (since != 1 || told.isPresent()) {
            world.getPersistentDataContainer().remove(key);
        }
        return told;
    }

    private static boolean tells(Residents residents, Resident loser) {
        if (!loser.alive() || loser.priority().above(Priority.ALLTAG)) {
            return false;
        }
        for (Player player : loser.villager().getLocation().getNearbyPlayers(CLOSE, residents.real()::watches)) {
            if (loser.villager().hasLineOfSight(player)) {
                return residents.take(loser, Priority.GESPRAECH, new AttendAct(loser.hand(), player), reason -> { });
            }
        }
        return false;
    }
}
