package io.github.trytobeatthemaster.serverplugin.teleport;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Gegenseitiges Teleportieren auf Anfrage: /tpa, /tphier, /tpja und /tpnein. Mit /tpall holt man alle zu sich. */
public final class TeleportModule implements TabExecutor, Listener {

    private final TeleportRequests requests = new TeleportRequests();
    private final Predicate<Player> locked;

    /** locked: Wer gerade nicht teleportiert werden darf, etwa mitten im Minispiel. */
    public TeleportModule(JavaPlugin plugin, Predicate<Player> locked) {
        this.locked = locked;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        for (String name : List.of("tpa", "tphier", "tpja", "tpnein", "tpall")) {
            var command = plugin.getCommand(name);
            command.setExecutor(this);
            command.setTabCompleter(this);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        requests.forget(event.getPlayer().getUniqueId());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Das geht nur im Spiel."));
            return true;
        }
        switch (command.getName()) {
            case "tpa", "tphier" -> {
                if (args.length != 1) {
                    return false;
                }
                ask(player, args[0], command.getName().equals("tphier"));
            }
            case "tpja" -> answer(player, args, true);
            case "tpall" -> gather(player);
            default -> answer(player, args, false);
        }
        return true;
    }

    private void ask(Player player, String name, boolean here) {
        Player other = find(name);
        if (other == null || other.equals(player)) {
            tell(player, other == null ? name + " ist nicht online." : "Bei dir bist du schon.");
            return;
        }
        requests.add(player.getUniqueId(), other.getUniqueId(), here, System.currentTimeMillis());
        tell(player, "Anfrage an " + other.getName() + " geschickt. Sie gilt 60 Sekunden.");
        other.sendMessage(Component.text("✈ ", NamedTextColor.AQUA)
            .append(Component.text(player.getName(), NamedTextColor.GOLD))
            .append(Component.text(here ? " möchte dich zu sich holen. " : " möchte sich zu dir teleportieren. ", NamedTextColor.WHITE))
            .append(button("[ANNEHMEN]", NamedTextColor.GREEN, "/tpja " + player.getName()))
            .append(Component.space())
            .append(button("[ABLEHNEN]", NamedTextColor.RED, "/tpnein " + player.getName())));
        other.playSound(other, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.5f);
    }

    private void answer(Player player, String[] args, boolean accept) {
        Player wanted = args.length == 0 ? null : find(args[0]);
        TeleportRequests.Request request = args.length > 0 && wanted == null ? null
            : requests.take(player.getUniqueId(), wanted == null ? null : wanted.getUniqueId(), System.currentTimeMillis());
        Player asker = request == null ? null : Bukkit.getPlayer(request.sender());
        if (asker == null) {
            tell(player, "Es gibt keine offene Anfrage.");
            return;
        }
        if (!accept) {
            tell(player, "Abgelehnt.");
            tell(asker, player.getName() + " hat abgelehnt.");
            return;
        }
        Player traveller = request.here() ? player : asker;
        Player host = request.here() ? asker : player;
        String problem = problem(traveller, host);
        if (problem != null) {
            tell(player, problem);
            tell(asker, problem);
            return;
        }
        teleport(traveller, host);
    }

    /** Holt alle anderen ohne Anfrage her. Wer gerade nicht kann, bleibt, wo er ist. */
    private void gather(Player host) {
        int coming = 0;
        for (Player traveller : List.copyOf(Bukkit.getOnlinePlayers())) {
            if (traveller.equals(host)) {
                continue;
            }
            String problem = problem(traveller, host);
            if (problem != null) {
                tell(host, traveller.getName() + " bleibt da: " + problem);
                continue;
            }
            teleport(traveller, host);
            tell(traveller, host.getName() + " hat alle zu sich geholt.");
            coming++;
        }
        tell(host, coming == 0 ? "Es kommt niemand." : coming == 1 ? "1 Spieler kommt zu dir." : coming + " Spieler kommen zu dir.");
    }

    private static void teleport(Player traveller, Player host) {
        Location from = traveller.getLocation();
        traveller.leaveVehicle();
        traveller.eject();
        traveller.teleportAsync(host.getLocation()).thenAccept(done -> {
            if (!done) {
                tell(traveller, "Der Teleport wurde verhindert.");
                return;
            }
            traveller.setFallDistance(0);
            from.getWorld().spawnParticle(Particle.SNOWFLAKE, from.add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.05);
            traveller.getWorld().spawnParticle(Particle.SNOWFLAKE, traveller.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.05);
            traveller.getWorld().playSound(traveller.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.4f);
        });
    }

    private String problem(Player traveller, Player host) {
        if (locked.test(traveller) || locked.test(host)) {
            return "Während eines Spiels geht das nicht.";
        }
        if (traveller.isDead() || host.isDead()) {
            return "Einer von euch ist gerade tot.";
        }
        if (host.isFlying() || host.isGliding()) {
            return host.getName() + " ist gerade in der Luft. Bitte erst landen.";
        }
        return null;
    }

    /** Findet Spieler unter ihrem Nickname und unter ihrem echten Namen. */
    private static Player find(String name) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getName().equalsIgnoreCase(name)) {
                return player;
            }
        }
        return Bukkit.getPlayerExact(name);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1 || command.getName().equals("tpall")) {
            return List.of();
        }
        String typed = args[0].toLowerCase(Locale.ROOT);
        return Bukkit.getOnlinePlayers().stream().filter(player -> !player.equals(sender)).map(Player::getName)
            .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }

    private static Component button(String text, NamedTextColor color, String command) {
        return Component.text(text, color, TextDecoration.BOLD).clickEvent(ClickEvent.runCommand(command));
    }

    private static void tell(Player player, String text) {
        player.sendMessage(Component.text("✈ ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE)));
    }
}
