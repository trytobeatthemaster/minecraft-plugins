package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.github.trytobeatthemaster.serverplugin.musik.MusicPlayer;
import io.github.trytobeatthemaster.serverplugin.weihnachten.ChristmasModule.Place;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/** Klügere Dorfbewohner, Händler und Illager, eigene Weihnachts-Mobs und Gruppenereignisse. */
public final class CreatureModule {

    private final Creatures creatures;
    private final Director director;
    private SnowedIn snowedIn;
    private EventManager events;
    private Illagers illagers;

    /**
     * @param playing ist gerade in einem Minispiel und wird deshalb überall übergangen
     * @param places  bekannte Orte der Weihnachtsstrukturen
     */
    public CreatureModule(JavaPlugin plugin, MusicPlayer music, Predicate<Player> playing,
                          Supplier<List<Place>> places) {
        Settings settings = Settings.load(plugin.getConfig());
        Stage stage = new Stage(plugin, settings, playing);
        director = new Director(stage);
        creatures = new Creatures(stage, director);
        creatures.removeHelpers();
        PluginCommand command = plugin.getCommand("kreatur");
        if (!settings.active()) {
            creatures.removeStrays();
            command.setExecutor((sender, cmd, label, args) -> {
                sender.sendMessage(Component.text("Die Kreaturen sind in der config.yml abgeschaltet.", NamedTextColor.AQUA));
                return true;
            });
            return;
        }
        creatures.adopt();
        Bubbles bubbles = new Bubbles(stage);
        snowedIn = new SnowedIn(stage);
        VillageLife village = new VillageLife(stage, bubbles, director, creatures);
        events = new EventManager(stage, bubbles, director, creatures, snowedIn, music);
        TraderTalk traders = settings.traders() ? new TraderTalk(stage, bubbles, director, places) : null;
        illagers = settings.illagers() ? new Illagers(stage, bubbles, director, creatures) : null;
        WildSpawns wild = new WildSpawns(stage, creatures, places);
        for (Listener listener : new Listener[] {new CreatureRules(stage, creatures, snowedIn), village, events, traders,
            illagers}) {
            if (listener != null) {
                plugin.getServer().getPluginManager().registerEvents(listener, plugin);
            }
        }
        CreatureCommand executor = new CreatureCommand(creatures, events);
        command.setExecutor(executor);
        command.setTabCompleter(executor);

        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            director.tick();
            events.step();
            if (illagers != null) {
                illagers.fastTick();
            }
        }, Director.INTERVAL, Director.INTERVAL);
        Bukkit.getScheduler().runTaskTimer(plugin, snowedIn::tick, 10, 10);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            creatures.tick();
            events.second();
            village.tick();
            if (traders != null) {
                traders.tick();
            }
            if (illagers != null) {
                illagers.tick();
            }
            bubbles.prune();
        }, 20, 20);
        Bukkit.getScheduler().runTaskTimer(plugin, wild::tick, 100, WildSpawns.INTERVAL_SECONDS * 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, events::checkNight, 60, EventManager.NIGHT_CHECK_SECONDS * 20L);
    }

    /** Nimmt alles zurück, damit nach dem Neuladen niemand starr oder mit alten Zielen herumsteht. */
    public void disable() {
        if (events != null) {
            events.stop();
            snowedIn.freeAll();
            if (illagers != null) {
                illagers.disable();
            }
        }
        director.releaseAll();
        creatures.disable();
        creatures.removeHelpers();
    }
}
