package io.github.trytobeatthemaster.serverplugin.pokern;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bewohner.BewohnerModule;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.Residents;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import io.github.trytobeatthemaster.serverplugin.hausbau.Den;
import io.github.trytobeatthemaster.serverplugin.hausbau.Dens;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Layer;
import io.github.trytobeatthemaster.serverplugin.rauchen.Occasion;
import io.github.trytobeatthemaster.serverplugin.rauchen.SmokeModule;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BellRingEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Bewohner, die abends in versteckten Räumen pokern. Zu sehen nur für den, der sie findet, zu holen gibt es dort nichts. */
public final class PokerModule implements Listener {

    private static final int CHECK_TICKS = 5 * 20;
    private static final int FROM = 9000;
    /** Später lohnt sich der Weg nicht mehr */
    private static final int LATEST = 10_800;
    private static final double RANGE = 40;

    private final JavaPlugin plugin;
    private final Dens dens;
    private final BewohnerModule dwellers;
    private final SmokeModule smoking;
    private final NamespacedKey marker;
    private final NamespacedKey dayKey;
    private final Sayings sayings;
    private final Grudges grudges;
    private final int share;
    private final List<Evening> evenings = new ArrayList<>();

    public PokerModule(JavaPlugin plugin, Dens dens, BewohnerModule dwellers, SmokeModule smoking) {
        this.plugin = plugin;
        this.dens = dens;
        this.dwellers = dwellers;
        this.smoking = smoking;
        marker = new NamespacedKey(plugin, "pokern_hilfe");
        dayKey = new NamespacedKey(plugin, "pokern_tag");
        grudges = new Grudges(new NamespacedKey(plugin, "pokern_verlierer"));
        sayings = loadSayings();
        FileConfiguration config = plugin.getConfig();
        share = Math.clamp(config.getInt("pokern.abende"), 0, 100);
        boolean active = config.getBoolean("pokern.aktiv");
        Bukkit.getWorlds().forEach(world -> Table.sweep(world, marker));
        PluginCommand command = plugin.getCommand("pokern");
        PokerCommand executor = new PokerCommand(this, active);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
        if (active) {
            plugin.getServer().getPluginManager().registerEvents(this, plugin);
            Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
            Bukkit.getScheduler().runTaskTimer(plugin, this::check, CHECK_TICKS, CHECK_TICKS);
        }
    }

    /** Ohne Sprüche wird eben schweigend gespielt, das darf den Rest nicht mitreißen. */
    private Sayings loadSayings() {
        try {
            return Sayings.load();
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Sprüche fürs Pokern nicht lesbar: " + e.getMessage());
            return new Sayings(List.of());
        }
    }

    private void tick() {
        for (Evening evening : List.copyOf(evenings)) {
            try {
                evening.tick();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Pokerrunde abgebrochen", e);
                evening.end(Reason.BROKEN);
            }
        }
        evenings.removeIf(Evening::over);
    }

    /** Läutet es, ist etwas los: Alarm, Überfall oder ein Fest. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBell(BellRingEvent event) {
        Location bell = event.getBlock().getLocation();
        evenings.stream().filter(evening -> evening.hears(bell)).forEach(evening -> evening.end(Reason.DANGER));
    }

    /** Alle paar Sekunden: Ist in der Nähe eines Spielers ein Raum, in dem heute gespielt wird? */
    private void check() {
        Residents residents = dwellers.residents();
        if (residents == null || !SurvivalWorld.isOpen()) {
            return;
        }
        World world = SurvivalWorld.world();
        grudges.grumble(world, residents).ifPresent(this::grumble);
        if (world.getTime() < FROM || world.getTime() > LATEST) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (residents.real().actor(player).isPresent() && player.getWorld().equals(world)) {
                dens.near(player.getLocation(), RANGE).stream().filter(den -> tonight(world, den)).forEach(den -> start(world, den));
            }
        }
    }

    private void grumble(Resident loser) {
        sayings.pick(Evening.nature(loser), Sayings.Occasion.MORGEN, ThreadLocalRandom.current())
            .ifPresent(saying -> loser.hand().bubbles().announce(loser.villager(),
                Layer.EVERYDAY, loser.mind().name(), saying.text()));
    }

    /** Steht mit dem Tag fest, und mehr als einmal am Abend wird nicht gespielt, auch nicht nach einem Neustart. */
    private boolean tonight(World world, Den den) {
        Pos table = den.table().getFirst();
        long day = Grudges.day(world);
        return Dice.roll(new UUID(table.x(), table.z()), "pokern", day) * 100 < share
            && chunk(world, den).getPersistentDataContainer().getOrDefault(dayKey, PersistentDataType.LONG, -1L) != day;
    }

    private static Chunk chunk(World world, Den den) {
        Pos table = den.table().getFirst();
        return world.getChunkAt(table.x() >> 4, table.z() >> 4);
    }

    // --------------------------------------------------------------- Für den Befehl

    /** false, wenn dort schon gespielt wird, der Tisch fehlt oder zu wenige Bewohner Zeit haben. */
    boolean start(World world, Den den) {
        Residents residents = dwellers.residents();
        Evening evening = residents == null || evenings.stream().anyMatch(one -> one.at(den)) ? null
            : Evening.begin(this, residents, world, den);
        if (evening == null) {
            return false;
        }
        evenings.add(evening);
        chunk(world, den).getPersistentDataContainer().set(dayKey, PersistentDataType.LONG, Grudges.day(world));
        return true;
    }

    /** Gerade erst geladen: Es stehen genug Leute da, aber noch kennt sie keiner. */
    boolean isWaking(Location viewer, Den den) {
        Residents residents = dwellers.residents();
        return residents != null && Evening.isWaking(residents, viewer, den);
    }

    List<Den> near(Location spot, double radius) {
        return dens.near(spot, radius);
    }

    /** Wie weit die Runde an diesem Tisch ist, null wenn dort niemand spielt. */
    String describe(Den den) {
        return evenings.stream().filter(one -> one.at(den)).map(Evening::describe).findFirst().orElse(null);
    }

    int stopAll() {
        int count = evenings.size();
        evenings.forEach(evening -> evening.end(Reason.CANCELLED));
        evenings.clear();
        return count;
    }

    // --------------------------------------------------------------- Für den Abend

    /** Er hat alles verspielt und geht erst einmal eine rauchen. Klappt das nicht, geht er heim. */
    void sulk(Residents residents, Resident loser, PlayAct act) {
        residents.dismiss(loser, act, Reason.NOTHING_LEFT);
        smoking.start(List.of(loser.villager()), Occasion.ALLEIN, end -> { });
    }

    JavaPlugin plugin() {
        return plugin;
    }

    NamespacedKey marker() {
        return marker;
    }

    Sayings sayings() {
        return sayings;
    }

    Grudges grudges() {
        return grudges;
    }

    public void disable() {
        stopAll();
    }
}
