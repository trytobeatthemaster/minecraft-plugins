package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.auftrag.Performer;
import io.github.trytobeatthemaster.serverplugin.auftrag.Troupes;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Acts;
import io.github.trytobeatthemaster.serverplugin.bewohner.leitung.Leads;
import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.FavorCommand;
import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.Fellowship;
import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Muse;
import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.OptOut;
import io.github.trytobeatthemaster.serverplugin.geld.Purse;
import io.github.trytobeatthemaster.serverplugin.ki.AiLeader;
import io.github.trytobeatthemaster.serverplugin.ki.AiTalks;
import io.github.trytobeatthemaster.serverplugin.koennen.Skills;
import io.github.trytobeatthemaster.serverplugin.kreaturen.CreatureModule;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Dwellers;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Dorfbewohner mit eigenem Leben. Lässt sich im Betrieb an- und ausschalten. */
public final class BewohnerModule {

    private static final int ATTENTION_TICKS = 10;
    private static final int ATTENTION_REACH = 4;

    private final JavaPlugin plugin;
    private final CreatureModule creatures;
    private final RealPlay real;
    private Prompter prompter = Prompter.NONE;
    private Labour labour = Labour.NONE;
    private final OrderDesk desk;
    private final GroupGuide guide;
    private final Supplier<List<Location>> festive;
    private final Purse purse;
    private final AiTalks ai;
    private final Function<UUID, List<String>> aliases;
    private final OptOut optOut;
    private Skills skills = id -> Set.of();
    private BiConsumer<UUID, String> spoke = (id, topic) -> { };
    private Residents residents;
    private MindStore store;
    private Happenings happenings;
    private Fellowship fellowship;
    private List<BukkitTask> tasks = List.of();

    /**
     * @param troupes  alle Figuren, die Aufträge annehmen
     * @param purse    zahlt den Lohn für Bitten
     * @param playing  ist gerade in einem Minispiel
     * @param festive  Mitten von Weihnachtsbaum, Krippe, Markt und Ähnlichem zum Bestaunen
     * @param ai       für freie Antworten im Gespräch
     * @param leader   für Gruppenaufträge
     * @param aliases  wie ein Spieler sonst noch heißt: Konto und Nick
     */
    public BewohnerModule(JavaPlugin plugin, CreatureModule creatures, Troupes troupes, Purse purse,
                          Predicate<Player> playing, Supplier<List<Location>> festive, AiTalks ai, AiLeader leader,
                          Function<UUID, List<String>> aliases) {
        this.festive = festive;
        this.plugin = plugin;
        this.creatures = creatures;
        this.purse = purse;
        this.ai = ai;
        this.aliases = aliases;
        optOut = new OptOut(plugin);
        real = new RealPlay(playing);
        desk = new OrderDesk(troupes);
        guide = new GroupGuide(this, leader);
        Acts.check(plugin.getLogger());
        BewohnerCommand command = new BewohnerCommand(this);
        plugin.getCommand("bewohner").setExecutor(command);
        plugin.getCommand("bewohner").setTabCompleter(command);
        FavorCommand favors = new FavorCommand(() -> fellowship);
        plugin.getCommand("bitten").setExecutor(favors);
        plugin.getCommand("bitten").setTabCompleter(favors);
        if (BewohnerSettings.load(plugin.getConfig()).active()) {
            start();
        }
    }

    /** null, solange alles abgeschaltet ist. */
    public Residents residents() {
        return residents;
    }

    /** Wer Aufträge annimmt, leer solange alles abgeschaltet ist. */
    public List<Performer> performers() {
        return residents == null ? List.of() : residents.performers();
    }

    /** Merkt sich die Einstellung in der config.yml. */
    void setActive(boolean active) {
        plugin.getConfig().set(BewohnerSettings.ACTIVE, active);
        plugin.saveConfig();
        if (active && residents == null) {
            start();
        } else if (!active) {
            disable();
        }
    }

    public void setSkills(Skills skills, BiConsumer<UUID, String> spoke) {
        this.skills = skills;
        this.spoke = spoke;
        if (residents != null) {
            residents.replies().setSkills(skills, spoke);
        }
    }

    private void start() {
        store = new MindStore(plugin.getDataFolder().toPath().resolve("bewohner"), plugin.getLogger());
        BewohnerSettings settings = BewohnerSettings.load(plugin.getConfig());
        residents = new Residents(plugin, settings, real, creatures, store, festive);
        residents.replies().setSkills(skills, spoke);
        residents.hearing().setPrompter(prompter);
        residents.setLabour(labour);
        happenings = new Happenings(plugin, residents, creatures);
        plugin.getServer().getPluginManager().registerEvents(happenings, plugin);
        plugin.getServer().getPluginManager().registerEvents(residents.hearing(), plugin);
        creatures.setDwellers(residents);
        guide.muse = new Muse(residents, ai, optOut, aliases);
        plugin.getServer().getPluginManager().registerEvents(guide, plugin);
        fellowship = new Fellowship(plugin, residents, purse, settings.favors(), settings.visits(), guide.muse);
        for (World world : Bukkit.getWorlds()) {
            world.getEntitiesByClass(Villager.class).forEach(residents::welcome);
        }
        tasks = List.of(Bukkit.getScheduler().runTaskTimer(plugin, residents::tick, 1, 1),
            Bukkit.getScheduler().runTaskTimer(plugin, guide.leads::tick, 1, 5),
            Bukkit.getScheduler().runTaskTimer(plugin, this::attention, ATTENTION_TICKS, ATTENTION_TICKS));
    }

    private void attention() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (real.watches(player)) {
                Entity target = player.getTargetEntity(ATTENTION_REACH);
                if (target instanceof Villager) {
                    residents.of(target).filter(Resident::alive).ifPresent(resident -> {
                        residents.attend(resident, player);
                        fellowship.lookedAt(resident, player);
                    });
                }
            }
        }
    }

    /** Vor den Kreaturen abschalten, deren Regie wird hier noch gebraucht. */
    public void disable() {
        if (residents == null) {
            return;
        }
        tasks.forEach(BukkitTask::cancel);
        HandlerList.unregisterAll(guide);
        guide.leads.cancel(null);
        guide.muse = null;
        HandlerList.unregisterAll(happenings);
        happenings.close();
        HandlerList.unregisterAll(residents.hearing());
        creatures.setDwellers(Dwellers.UNKNOWN);
        fellowship.close();
        fellowship = null;
        residents.close();
        desk.close();
        store.close();
        residents = null;
    }

    OptOut optOut() {
        return optOut;
    }

    /** Das Sprachmodell ist an und erreichbar, und für heute ist die Grenze dieses Spielers nicht erreicht. */
    boolean freeReplies(Player player) {
        return ai.ready(player.getUniqueId());
    }

    /** Ab jetzt kann er den Bewohnern vorsagen, {@link Prompter#NONE} für niemanden. */
    public void setPrompter(Prompter prompter) {
        this.prompter = prompter;
        desk.setPlaces(prompter);
        if (residents != null) {
            residents.hearing().setPrompter(prompter);
        }
    }

    /** Ab jetzt können Bewohner im Auftrag auch arbeiten, {@link Labour#NONE} nimmt es wieder weg. */
    public void setLabour(Labour labour) {
        this.labour = labour;
        if (residents != null) {
            residents.setLabour(labour);
        }
    }

    public String lead(Player player, String goal) {
        if (residents == null || !player.isOnline() || !player.hasPermission(BewohnerCommand.PERMISSION)) {
            throw new IllegalArgumentException("Die Leitung braucht aktive Bewohner und einen angemeldeten Admin.");
        }
        return guide.leads.start(player.getUniqueId(), goal);
    }

    public Leads leads() {
        return guide.leads;
    }

    OrderDesk desk() {
        return desk;
    }

    MindStore store() {
        return store;
    }

    JavaPlugin plugin() {
        return plugin;
    }
}
