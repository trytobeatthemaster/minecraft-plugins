package io.github.trytobeatthemaster.serverplugin;

import io.github.trytobeatthemaster.serverplugin.auftrag.Troupes;
import io.github.trytobeatthemaster.serverplugin.bewohner.BewohnerModule;
import io.github.trytobeatthemaster.serverplugin.effekte.CannonModule;
import io.github.trytobeatthemaster.serverplugin.effekte.EffectModule;
import io.github.trytobeatthemaster.serverplugin.gebiet.RegionModule;
import io.github.trytobeatthemaster.serverplugin.geld.GeldModule;
import io.github.trytobeatthemaster.serverplugin.geld.Shop;
import io.github.trytobeatthemaster.serverplugin.hausbau.Dens;
import io.github.trytobeatthemaster.serverplugin.hausbau.HouseModule;
import io.github.trytobeatthemaster.serverplugin.ki.AiModule;
import io.github.trytobeatthemaster.serverplugin.koennen.Skills;
import io.github.trytobeatthemaster.serverplugin.koennen.SkillsModule;
import io.github.trytobeatthemaster.serverplugin.kreaturen.CreatureModule;
import io.github.trytobeatthemaster.serverplugin.mcp.EventLog;
import io.github.trytobeatthemaster.serverplugin.mcp.McpConfig;
import io.github.trytobeatthemaster.serverplugin.mcp.McpServer;
import io.github.trytobeatthemaster.serverplugin.mcp.ServerTools;
import io.github.trytobeatthemaster.serverplugin.musik.MusicModule;
import io.github.trytobeatthemaster.serverplugin.nick.NickModule;
import io.github.trytobeatthemaster.serverplugin.punkte.CheckpointModule;
import io.github.trytobeatthemaster.serverplugin.pokern.PokerModule;
import io.github.trytobeatthemaster.serverplugin.rauchen.SmokeModule;
import io.github.trytobeatthemaster.serverplugin.rennen.RaceModule;
import io.github.trytobeatthemaster.serverplugin.roulette.RouletteModule;
import io.github.trytobeatthemaster.serverplugin.schneeball.SnapshotStore;
import io.github.trytobeatthemaster.serverplugin.schneeball.SnowballModule;
import io.github.trytobeatthemaster.serverplugin.siedlung.SettlementModule;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.WorksModule;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.GroundsModule;
import io.github.trytobeatthemaster.serverplugin.siedlung.planer.PlanningBudget;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.ski.SkiModule;
import io.github.trytobeatthemaster.serverplugin.teleport.TeleportModule;
import io.github.trytobeatthemaster.serverplugin.wald.Foresters;
import io.github.trytobeatthemaster.serverplugin.wald.PlacedLogs;
import io.github.trytobeatthemaster.serverplugin.wald.WaldModule;
import io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt.MarketModule;
import io.github.trytobeatthemaster.serverplugin.weihnachten.ChristmasModule;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Discoveries;
import io.github.trytobeatthemaster.serverplugin.welten.IslandModule;
import io.github.trytobeatthemaster.serverplugin.welten.WorldModule;
import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Wird auf dem Server im laufenden Betrieb neu geladen. Deshalb muss onDisable alles
 * zurücknehmen, und onEnable muss mit Spielern umgehen, die schon online sind.
 */
public final class ServerPlugin extends JavaPlugin implements Listener {

    private static final int WORKER_SECONDS = 5;

    private GeldModule geld;
    private HomeFlight homeFlight;
    private SnowballModule snowball;
    private RaceModule races;
    private McpServer mcpServer;
    private NickModule nick;
    private MarketModule market;
    private ChristmasModule christmas;
    private EffectModule effects;
    private CannonModule cannons;
    private WorldModule worlds;
    private IslandModule island;
    private RegionModule regions;
    private CreatureModule creatures;
    private BewohnerModule residents;
    private WaldModule wald;
    private Foresters foresters;
    private AiModule ai;
    private PlanningBudget planning;
    private PlanningBudget leading;
    private HouseModule houses;
    private SmokeModule smoking;
    private GroundsModule grounds;
    private WorksModule works;
    private SettlementModule settlements;
    private PokerModule poker;
    private SkiModule skis;
    private RouletteModule roulette;
    private SkillsModule skills;

    @Override
    public void onEnable() {
        start();
    }

    private void start() {
        saveDefaultConfig();
        IslandModule.openCurrent(this);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(new Menu.Clicks(), this);
        geld = new GeldModule(this, this::isPlaying);
        MusicModule music = new MusicModule(this);
        SnapshotStore snapshots = new SnapshotStore(this);
        homeFlight = new HomeFlight(this, snapshots);
        snowball = new SnowballModule(this, snapshots, music.player(), homeFlight);
        races = new RaceModule(this, snapshots, music.player(), snowball::isPlaying, homeFlight);
        snowball.setBusyElsewhere(races::isPlaying);
        music.player().setInGame(this::isPlaying);
        List<AbortCommand.Game> games = new ArrayList<>(races.games());
        games.add(snowball.game());
        List<GameMenu.Entry> entries = new ArrayList<>();
        entries.add(snowball.entry());
        entries.addAll(races.entries());
        // Vor allem, was Welten beim Start durchgeht oder Spieler nach Hause bringt
        worlds = new WorldModule(this, snapshots, this::isPlaying);
        snowball.removeLeftovers();
        snapshots.setSpawn(worlds::spawn);
        snowball.setMayPlay(worlds::isCreative);
        races.setMayPlay(worlds::isCreative);
        new GameMenu(this, entries, this::isPlaying, worlds::isCreative);
        new TimeCommand(this, worlds::isCreative);
        new CheckpointModule(this, this::isPlaying);
        homeFlight.rescueStranded(this::isPlaying);
        nick = new NickModule(this, this::isPlaying);
        new TeleportModule(this, this::isPlaying);
        market = new MarketModule(this, geld.purse(), geld.menu()::open, this::isPlaying);
        geld.setMarket(market::isAtMarket, market::way);
        christmas = new ChristmasModule(this, nick::festiveTexture);
        regions = new RegionModule(this, this::isPlaying);
        christmas.setRegions(regions);
        market.setRegions(regions);
        christmas.setWayToMarket(market::way);
        christmas.setQuiet(player -> market.isAtMarket(player) || geld.purse().isShowing(player));
        new Discoveries(this, christmas, geld.purse(), this::isPlaying);
        worlds.setOnCreated(christmas::attach);
        island = new IslandModule(this, worlds, player -> isPlaying(player) || snapshots.exists(player), this::restart);
        PlacedLogs placedLogs = new PlacedLogs(this);
        wald = new WaldModule(this, placedLogs, regions);
        cannons = new CannonModule(this, this::isPlaying, regions);
        effects = new EffectModule(this, this::isPlaying, cannons);
        skis = new SkiModule(this, this::isPlaying);
        if (planning == null) {
            leading = new PlanningBudget(getDataPath().resolve("ki-leitung.json"), Clock.systemDefaultZone());
            planning = new PlanningBudget(getDataPath().resolve("ki-stadtplanung.json"), Clock.systemDefaultZone());
        }
        ai = new AiModule(this, planning, leading);
        creatures = new CreatureModule(this, music.player(), this::isPlaying, christmas::places);
        foresters = new Foresters(this, placedLogs, creatures);
        smoking = new SmokeModule(this, creatures, this::isPlaying);
        christmas.setOnBuilt(smoking::built);
        games.addAll(creatures.games());
        // Alle Figuren, die Aufträge annehmen
        Troupes troupes = new Troupes();
        residents = new BewohnerModule(this, creatures, troupes, geld.purse(), this::isPlaying, this::festivePlaces,
            ai.talks(), ai.leader(), nick::names);
        troupes.register(residents::performers);
        Dens dens = new Dens(this);
        houses = new HouseModule(this, placedLogs, regions, dens);
        poker = new PokerModule(this, dens, residents, smoking);
        grounds = new GroundsModule(this, Catalog::standard);
        works = new WorksModule(this, placedLogs, dens, Catalog.standard(), grounds, grounds::look, List.of(grounds.draftsman()));
        grounds.setHelp(works::isHelping);
        settlements = new SettlementModule(this, grounds, works, works.labour(), Catalog.standard().only(works::draws), residents,
            geld.purse(), foresters.woodland(), ai.planner());
        roulette = new RouletteModule(this, geld.purse(), regions, this::isPlaying);
        skills = new SkillsModule(this, this::isPlaying, regions, residents, foresters, placedLogs);
        new AbortCommand(this, games);
        new StatusCommand(this);
        new FreeCommand(this);
        new Shop(this, geld, christmas.planStore(), this::isPlaying);
        startMcp();
        getLogger().info("ServerPlugin " + getPluginMeta().getVersion() + " geladen");
    }

    /** Wie Neuladen, nur ohne neue Klassen: Für den Umzug auf eine andere Karte müssen alle Module kurz aus sein. */
    private void restart(Runnable between) {
        stop();
        HandlerList.unregisterAll((Plugin) this);
        getServer().getScheduler().cancelTasks(this);
        awaitWorkers();
        // Was sie eben noch angestoßen haben
        getServer().getScheduler().cancelTasks(this);
        getServer().getWorlds().forEach(world -> world.removePluginChunkTickets(this));
        try {
            between.run();
        } finally {
            start();
        }
    }

    /** Was im Hintergrund schon läuft, schreibt vielleicht noch in den Ordner der alten Karte. */
    private void awaitWorkers() {
        long until = System.nanoTime() + WORKER_SECONDS * 1_000_000_000L;
        while (getServer().getScheduler().getActiveWorkers().stream().anyMatch(worker -> worker.getOwner() == this)) {
            if (System.nanoTime() > until) {
                getLogger().warning("Im Hintergrund läuft noch etwas, der Umzug wartet nicht länger darauf");
                return;
            }
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    @Override
    public void onDisable() {
        stop();
    }

    private void stop() {
        if (island != null) {
            island.disable();
        }
        if (mcpServer != null) {
            mcpServer.close();
            mcpServer = null;
        }
        if (skills != null) {
            skills.disable();
        }
        // Zahlt offene Einsätze aus, also lange vor dem Konto
        if (roulette != null) {
            roulette.disable();
        }
        // Solange die Bewohner noch da sind, sonst bliebe das Tuch auf dem Tisch
        if (poker != null) {
            poker.disable();
        }
        // Vor den Bewohnern, die Bürger gehören beiden
        if (settlements != null) {
            settlements.disable();
        }
        if (works != null) {
            works.disable();
        }
        if (grounds != null) {
            grounds.disable();
        }
        if (residents != null) {
            residents.disable();
        }
        if (foresters != null) {
            foresters.disable();
        }
        if (smoking != null) {
            smoking.disable();
        }
        if (creatures != null) {
            creatures.disable();
        }
        Menu.closeAll();
        if (snowball != null) {
            snowball.disable();
        }
        if (races != null) {
            races.disable();
        }
        if (homeFlight != null) {
            homeFlight.landAll();
        }
        if (nick != null) {
            nick.disable();
        }
        if (market != null) {
            market.disable();
        }
        if (christmas != null) {
            christmas.disable();
        }
        if (regions != null) {
            regions.disable();
        }
        if (wald != null) {
            wald.disable();
        }
        if (worlds != null) {
            worlds.disable();
        }
        if (effects != null) {
            effects.disable();
        }
        if (cannons != null) {
            cannons.disable();
        }
        if (skis != null) {
            skis.disable();
        }
        if (ai != null) {
            ai.disable();
        }
        if (houses != null) {
            houses.disable();
        }
        if (geld != null) {
            geld.disable();
        }
    }

    // Ein Fehler hier darf den Rest des Plugins nicht mitreißen
    private void startMcp() {
        try {
            McpConfig config = McpConfig.load(getConfig());
            if (config.tokens().isEmpty()) {
                getLogger().info("MCP-Zugang ist aus (kein MCP_TOKEN gesetzt)");
                return;
            }
            EventLog events = new EventLog();
            mcpServer = new McpServer(config, getPluginMeta().getVersion(),
                new ServerTools(this, config, events, regions, foresters, settlements, residents).all(), getLogger());
            getServer().getPluginManager().registerEvents(events, this);
            getLogger().info("MCP-Zugang läuft auf " + config.host() + ":" + config.port() + "/mcp für "
                + String.join(", ", config.tokens().keySet())
                + (config.readOnly() ? " (nur lesen)" : ""));
        } catch (IOException | IllegalArgumentException e) {
            getLogger().severe("MCP-Zugang konnte nicht starten: " + e.getMessage());
        }
    }

    /** Weihnachtsstrukturen und der gebaute Markt, ohne Höhe. */
    private List<Location> festivePlaces() {
        List<Location> places = new ArrayList<>();
        for (ChristmasModule.Place place : christmas.places()) {
            World world = getServer().getWorld(place.world());
            if (world != null) {
                places.add(new Location(world, place.x(), 0, place.z()));
            }
        }
        Location middle = market.middle();
        if (middle != null) {
            places.add(middle);
        }
        return places;
    }

    public Skills skills() {
        return skills;
    }

    private boolean isPlaying(Player player) {
        return snowball.isPlaying(player) || races.isPlaying(player) || homeFlight.isFlying(player);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        event.getPlayer().sendMessage(
            Component.text("Willkommen auf dem Server, ", NamedTextColor.GREEN)
                .append(Component.text(event.getPlayer().getName(), NamedTextColor.GOLD))
                .append(Component.text("!", NamedTextColor.GREEN)));
    }
}
