package io.github.trytobeatthemaster.serverplugin;

import io.github.trytobeatthemaster.serverplugin.mcp.EventLog;
import io.github.trytobeatthemaster.serverplugin.mcp.McpConfig;
import io.github.trytobeatthemaster.serverplugin.mcp.McpServer;
import io.github.trytobeatthemaster.serverplugin.mcp.ServerTools;
import io.github.trytobeatthemaster.serverplugin.musik.MusicModule;
import io.github.trytobeatthemaster.serverplugin.nick.NickModule;
import io.github.trytobeatthemaster.serverplugin.rennen.RaceModule;
import io.github.trytobeatthemaster.serverplugin.schneeball.SnapshotStore;
import io.github.trytobeatthemaster.serverplugin.schneeball.SnowballModule;
import io.github.trytobeatthemaster.serverplugin.teleport.TeleportModule;
import io.github.trytobeatthemaster.serverplugin.weihnachten.ChristmasModule;
import io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt.MarketModule;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Wird auf dem Server im laufenden Betrieb neu geladen. Deshalb muss onDisable alles
 * zurücknehmen, und onEnable muss mit Spielern umgehen, die schon online sind.
 */
public final class ServerPlugin extends JavaPlugin implements Listener {

    private SnowballModule snowball;
    private RaceModule races;
    private McpServer mcpServer;
    private NickModule nick;
    private ChristmasModule christmas;
    private MarketModule market;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(new Menu.Clicks(), this);
        MusicModule music = new MusicModule(this);
        snowball = new SnowballModule(this, music.player());
        races = new RaceModule(this, new SnapshotStore(this), music.player(), snowball::isPlaying);
        snowball.setBusyElsewhere(races::isPlaying);
        music.player().setInGame(this::isPlaying);
        List<AbortCommand.Game> games = new ArrayList<>(races.games());
        games.add(snowball.game());
        new AbortCommand(this, games);
        nick = new NickModule(this, this::isPlaying);
        new TeleportModule(this, this::isPlaying);
        christmas = new ChristmasModule(this, nick::festiveTexture);
        market = new MarketModule(this);
        new StatusCommand(this);
        startMcp();
        getLogger().info("ServerPlugin " + getPluginMeta().getVersion() + " geladen");
    }

    @Override
    public void onDisable() {
        if (mcpServer != null) {
            mcpServer.close();
            mcpServer = null;
        }
        Menu.closeAll();
        if (snowball != null) {
            snowball.disable();
        }
        if (races != null) {
            races.disable();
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
                new ServerTools(this, config, events).all(), getLogger());
            getServer().getPluginManager().registerEvents(events, this);
            getLogger().info("MCP-Zugang läuft auf " + config.host() + ":" + config.port() + "/mcp für "
                + String.join(", ", config.tokens().keySet())
                + (config.readOnly() ? " (nur lesen)" : ""));
        } catch (IOException | IllegalArgumentException e) {
            getLogger().severe("MCP-Zugang konnte nicht starten: " + e.getMessage());
        }
    }

    private boolean isPlaying(Player player) {
        return snowball.isPlaying(player) || races.isPlaying(player);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        event.getPlayer().sendMessage(
            Component.text("Willkommen auf dem Server, ", NamedTextColor.GREEN)
                .append(Component.text(event.getPlayer().getName(), NamedTextColor.GOLD))
                .append(Component.text("!", NamedTextColor.GREEN)));
    }
}
