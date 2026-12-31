package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.Residents;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Layer;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Was alle Teile des Miteinanders brauchen. Nur im Haupt-Thread. */
record Kit(JavaPlugin plugin, Residents residents, Replies replies, FavorBook favors, RandomGenerator random) {

    /** So weit trägt eine Stimme. */
    static final double EARSHOT = 12;

    Words words() {
        return replies.words();
    }

    long now() {
        return residents.clock().time();
    }

    Optional<Actor> actor(Player player) {
        return residents.real().actor(player);
    }

    /** Gut hörbar für alle in der Nähe. */
    void loud(Resident resident, String text) {
        resident.hand().bubbles().announce(resident.villager(), Layer.EVERYDAY, resident.mind().name(), Replies.bubble(text));
    }

    void loud(Resident resident, String topic, Player to) {
        words().say(topic, resident.mind()).to(to == null ? null : to.getUniqueId()).bubble()
            .ifPresent(text -> loud(resident, text));
    }

    /** Beiläufig, nur für Leute, die länger nichts gehört haben. */
    void murmur(Resident resident, String topic, Player to) {
        words().say(topic, resident.mind()).to(to == null ? null : to.getUniqueId()).bubble()
            .ifPresent(text -> resident.hand().say(resident.mind().name(), text));
    }

    /** Unendlich, wenn sie in verschiedenen Welten sind. */
    static double distance(Resident resident, Player player) {
        Location at = player.getLocation();
        Location here = resident.villager().getLocation();
        return at.getWorld() == here.getWorld() ? at.distance(here) : Double.POSITIVE_INFINITY;
    }

    /** Der Spieler, wenn er da ist und wirklich spielt, sonst null. */
    Player playing(UUID id) {
        Player player = id == null ? null : Bukkit.getPlayer(id);
        return player != null && player.isValid() && actor(player).isPresent() ? player : null;
    }

    static long tick() {
        return Bukkit.getCurrentTick();
    }
}
