package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.github.trytobeatthemaster.serverplugin.AbortCommand;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.GroupPlan;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Plans;
import io.github.trytobeatthemaster.serverplugin.musik.MusicPlayer;
import io.github.trytobeatthemaster.serverplugin.weihnachten.ChristmasModule.Place;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/** Klügere Dorfbewohner, Händler und Illager, eigene Weihnachts-Mobs und Gruppenereignisse. */
public final class CreatureModule {

    private final Stage stage;
    private final Creatures creatures;
    private final Director director;
    private final Bubbles bubbles;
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
        stage = new Stage(plugin, settings, playing);
        director = new Director(stage);
        bubbles = new Bubbles(stage);
        creatures = new Creatures(stage, director);
        creatures.removeHelpers();
        // Die Bewohner nutzen Regie und Sprechblasen auch, wenn die Kreaturen aus sind
        Bukkit.getScheduler().runTaskTimer(plugin, director::tick, 1, 1);
        Bukkit.getScheduler().runTaskTimer(plugin, bubbles::prune, 20, 20);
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
        snowedIn = new SnowedIn(stage);
        VillageLife village = new VillageLife(stage, bubbles, director, creatures);
        events = new EventManager(stage, bubbles, director, creatures, snowedIn, music);
        TraderTalk traders = settings.traders() ? new TraderTalk(stage, bubbles, director, places) : null;
        illagers = settings.illagers() ? new Illagers(stage, bubbles, director, creatures) : null;
        WildSpawns wild = new WildSpawns(stage, creatures, places);
        CreatureRules rules = new CreatureRules(stage, creatures, director, snowedIn);
        for (Listener listener : new Listener[] {rules, village, events, traders, illagers}) {
            if (listener != null) {
                plugin.getServer().getPluginManager().registerEvents(listener, plugin);
            }
        }
        CreatureCommand executor = new CreatureCommand(creatures, events);
        command.setExecutor(executor);
        command.setTabCompleter(executor);

        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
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
        }, 20, 20);
        Bukkit.getScheduler().runTaskTimer(plugin, wild::tick, 100, WildSpawns.INTERVAL_SECONDS * 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, events::checkNight, 60, EventManager.NIGHT_CHECK_SECONDS * 20L);
    }

    // ------------------------------------------------- Für andere Pakete

    public Director director() {
        return director;
    }

    public Bubbles bubbles() {
        return bubbles;
    }

    public void setDwellers(Dwellers dwellers) {
        stage.dwellers = dwellers;
    }

    /** Nach einer neuen oder verlorenen Kennung an einem Dorfbewohner aufrufen, etwa wenn er Förster wird. */
    public void changed(Villager villager) {
        stage.dwellers.recheck(villager);
    }

    /** Wirft einen harmlosen Schneeball. */
    public void lob(LivingEntity thrower, Location target) {
        VillageLife.lob(stage, thrower, target, false);
    }

    /** Macht gerade bei einem Fest oder Raub mit. */
    public boolean inEvent(Entity entity) {
        return events != null && events.current() != null && events.current().includes(entity);
    }

    // ------------------------------------------------- Für die Geschichte

    /** Was gerade gegen einen Geschenkeraub an diesem Ort spricht, null wenn er starten kann. */
    public String raidProblem(Location table) {
        return events == null ? "Die Kreaturen sind in der config.yml abgeschaltet." : events.problem(Plans.RAID, table, false);
    }

    /**
     * Startet den Geschenkeraub an einem beliebigen Ort, gleich mit der Vorbereitung. Dorfbewohner und Golems in der
     * Nähe machen mit, nötig sind sie nicht. Nur aus dem Haupt-Thread aufrufen.
     *
     * @param table Boden in der Mitte, dort liegen die Geschenke
     * @param probe zum Ausprobieren: zählt auch Spieler im Kreativmodus, ohne Belohnung
     * @param done  bekommt genau einmal das Ergebnis, auch wenn das Plugin mitten im Raub abgeschaltet wird
     * @return Hinweis für die Spieler, warum es nicht geht, null wenn der Raub läuft
     */
    public String startRaid(Location table, boolean probe, Consumer<RaidReport> done) {
        return events == null ? raidProblem(table) : events.startRaid(table, probe, done);
    }

    public boolean raidRunning() {
        return running(Plans.RAID);
    }

    /** Bricht einen laufenden Geschenkeraub ohne Wertung ab. */
    public void abortRaid() {
        if (raidRunning()) {
            events.stop();
        }
    }

    /** Für /abbrechen: Wer dabei ist, darf das Ereignis für alle beenden. */
    public List<AbortCommand.Game> games() {
        return Plans.ALL.stream().map(plan -> new AbortCommand.Game(plan.title(),
            player -> running(plan) && events.current().takesPart(player), () -> running(plan),
            () -> events.stop())).toList();
    }

    private boolean running(GroupPlan plan) {
        return events != null && events.current() != null && events.current().plan() == plan;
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
