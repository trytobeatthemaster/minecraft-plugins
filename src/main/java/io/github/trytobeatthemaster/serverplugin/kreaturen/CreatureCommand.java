package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.GroupPlan;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Plans;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** Befehl /kreatur für Admins, mit Koordinaten auch von der Konsole aus. */
final class CreatureCommand implements TabExecutor {

    private static final int MAX_AMOUNT = 10;

    private final Creatures creatures;
    private final EventManager events;

    CreatureCommand(Creatures creatures, EventManager events) {
        this.creatures = creatures;
        this.events = events;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "status" -> status(sender);
            case "ende" -> say(sender, events.stop() ? "Ereignis beendet." : "Es läuft gerade kein Ereignis.");
            case "weiter" -> {
                if (events.current() == null) {
                    say(sender, "Es läuft gerade kein Ereignis.");
                } else if (!events.current().probe()) {
                    say(sender, "Das ist keine Probe, überspringen geht nicht. /kreatur ende bricht ohne Wertung ab.");
                } else {
                    events.skip();
                    say(sender, "Weiter: " + (events.current() == null ? "Ereignis zu Ende" : events.current().status()));
                }
            }
            case "weg" -> say(sender, creatures.removeFree() + " Kreaturen entfernt.");
            default -> {
                GroupPlan plan = Plans.ALL.stream().filter(entry -> entry.id().equals(action)).findFirst().orElse(null);
                Kind kind = Kind.of(action);
                if (plan == null && kind == null) {
                    return false;
                }
                return plan != null ? start(sender, plan, args) : spawn(sender, kind, args);
            }
        }
        return true;
    }

    private boolean start(CommandSender sender, GroupPlan plan, String[] args) {
        Location spot = location(sender, args, 1);
        if (spot == null) {
            return false;
        }
        String problem = events.start(plan, spot, true);
        say(sender, problem == null ? plan.title() + " als Probe gestartet, ohne Belohnung." : problem);
        return true;
    }

    private boolean spawn(CommandSender sender, Kind kind, String[] args) {
        int amount = 1;
        int next = 1;
        // Eine einzelne Zahl oder eine vor drei Koordinaten ist die Anzahl
        if (args.length == 2 || args.length >= 5 && isNumber(args[4])) {
            try {
                amount = Math.clamp(Integer.parseInt(args[1]), 1, MAX_AMOUNT);
            } catch (NumberFormatException e) {
                return false;
            }
            next = 2;
        }
        Location spot = location(sender, args, next);
        if (spot == null) {
            return false;
        }
        int spawned = 0;
        for (int i = 0; i < amount; i++) {
            if (creatures.spawn(kind, spot, false) != null) {
                spawned++;
            }
        }
        say(sender, spawned + "x " + kind.title() + " bei " + spot.getBlockX() + " " + spot.getBlockY() + " "
            + spot.getBlockZ() + (spawned < amount ? ", mehr geht hier nicht (Obergrenze)" : ""));
        return true;
    }

    /** Ohne Koordinaten der Ort des Absenders, null wenn das nicht geht. */
    private static Location location(CommandSender sender, String[] args, int from) {
        Location here = sender instanceof Player player ? player.getLocation()
            : sender instanceof BlockCommandSender block ? block.getBlock().getLocation() : null;
        if (args.length <= from) {
            return here;
        }
        if (args.length < from + 3) {
            return null;
        }
        World world = args.length > from + 3 ? Bukkit.getWorld(args[from + 3])
            : here != null ? here.getWorld() : SurvivalWorld.world();
        try {
            return world == null ? null : new Location(world, Double.parseDouble(args[from]),
                Double.parseDouble(args[from + 1]), Double.parseDouble(args[from + 2]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isNumber(String text) {
        return text.matches("-?\\d+(\\.\\d+)?");
    }

    private void status(CommandSender sender) {
        say(sender, "Ereignis: " + (events.current() == null ? "keins" : events.current().status()));
        for (Creatures.Creature creature : creatures.all()) {
            Location spot = creature.mob.getLocation();
            say(sender, "- " + creature.kind.title() + " " + spot.getBlockX() + " " + spot.getBlockY() + " "
                + spot.getBlockZ() + " " + spot.getWorld().getName() + ", Leben " + (int) Math.ceil(creature.mob.getHealth())
                + (creature.event ? ", im Ereignis" : ""));
        }
    }

    private static void say(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.AQUA));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return Stream.concat(Stream.of("status", "weiter", "ende", "weg"),
                    Stream.concat(Plans.ALL.stream().map(GroupPlan::id), Arrays.stream(Kind.values()).map(Kind::id)))
                .filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        return List.of();
    }
}
