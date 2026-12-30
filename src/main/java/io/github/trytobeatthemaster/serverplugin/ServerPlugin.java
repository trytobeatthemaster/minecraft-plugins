package io.github.trytobeatthemaster.serverplugin;

import io.github.trytobeatthemaster.serverplugin.musik.MusicModule;
import io.github.trytobeatthemaster.serverplugin.nick.NickModule;
import io.github.trytobeatthemaster.serverplugin.rennen.RaceModule;
import io.github.trytobeatthemaster.serverplugin.schneeball.SnapshotStore;
import io.github.trytobeatthemaster.serverplugin.schneeball.SnowballModule;
import io.github.trytobeatthemaster.serverplugin.teleport.TeleportModule;
import io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt.MarketModule;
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

    private HomeFlight homeFlight;
    private SnowballModule snowball;
    private RaceModule races;
    private NickModule nick;
    private MarketModule market;

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(new Menu.Clicks(), this);
        MusicModule music = new MusicModule(this);
        SnapshotStore snapshots = new SnapshotStore(this);
        homeFlight = new HomeFlight(this, snapshots);
        snowball = new SnowballModule(this, music.player(), homeFlight);
        races = new RaceModule(this, snapshots, music.player(), snowball::isPlaying, homeFlight);
        snowball.setBusyElsewhere(races::isPlaying);
        music.player().setInGame(this::isPlaying);
        List<AbortCommand.Game> games = new ArrayList<>(races.games());
        games.add(snowball.game());
        new AbortCommand(this, games);
        List<GameMenu.Entry> entries = new ArrayList<>();
        entries.add(snowball.entry());
        entries.addAll(races.entries());
        new GameMenu(this, entries, this::isPlaying);
        homeFlight.rescueStranded(this::isPlaying);
        nick = new NickModule(this, this::isPlaying);
        new TeleportModule(this, this::isPlaying);
        market = new MarketModule(this);
        new StatusCommand(this);
        getLogger().info("ServerPlugin " + getPluginMeta().getVersion() + " geladen");
    }

    @Override
    public void onDisable() {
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
