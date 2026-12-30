package io.github.trytobeatthemaster.serverplugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class ServerPlugin extends JavaPlugin implements Listener {

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("ServerPlugin " + getPluginMeta().getVersion() + " geladen");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        event.getPlayer().sendMessage(
            Component.text("Willkommen auf dem Server, ", NamedTextColor.GREEN)
                .append(Component.text(event.getPlayer().getName(), NamedTextColor.GOLD))
                .append(Component.text("!", NamedTextColor.GREEN)));
    }
}
