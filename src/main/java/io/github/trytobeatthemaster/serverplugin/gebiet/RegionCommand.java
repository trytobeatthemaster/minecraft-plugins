package io.github.trytobeatthemaster.serverplugin.gebiet;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** Befehl /gebiet für Admins: Übersicht, öffnen, sperren, Baustelle und selbst überall bauen. */
final class RegionCommand implements TabExecutor {

    private static final Map<String, Access> ACTIONS = Map.of("oeffnen", Access.OPEN, "öffnen", Access.OPEN, "sperren", Access.LOCKED,
        "baustelle", Access.SITE);
    private static final Map<Access, NamedTextColor> COLORS = Map.of(Access.OPEN, NamedTextColor.GREEN, Access.LOCKED, NamedTextColor.YELLOW,
        Access.SITE, NamedTextColor.RED);

    private final RegionModule module;

    RegionCommand(RegionModule module) {
        this.module = module;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (module.problem() != null) {
            tell(sender, module.problem());
            return true;
        }
        String action = args.length == 0 ? "liste" : args[0].toLowerCase(Locale.ROOT);
        if (ACTIONS.containsKey(action)) {
            change(sender, action, args);
        } else if (action.equals("bauen")) {
            build(sender);
        } else {
            list(sender);
        }
        return true;
    }

    private void change(CommandSender sender, String action, String[] args) {
        boolean sure = args.length > 2 && args[args.length - 1].equalsIgnoreCase("ja");
        // Namen dürfen Leerzeichen haben
        String wanted = String.join(" ", Arrays.copyOfRange(args, 1, sure ? args.length - 1 : args.length));
        if (wanted.isBlank()) {
            tell(sender, "Welches Gebiet? Vorhanden: " + String.join(", ", module.regions().choices()));
            return;
        }
        Access next = ACTIONS.get(action);
        try {
            module.change(wanted, next.key, sure, sender.getName()).forEach(line -> tell(sender, line));
        } catch (IllegalArgumentException e) {
            tell(sender, e.getMessage() + ".");
            return;
        }
        Regions.Selection selection = module.regions().select(wanted);
        if (!sure && !module.regions().isDone(selection, next)) {
            sender.sendMessage(button("Ja, machen", "/gebiet " + action + " " + selection.id() + " ja", NamedTextColor.GREEN));
        }
    }

    private void build(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            tell(sender, "Das geht nur im Spiel.");
        } else if (module.toggleBuilding(player)) {
            tell(sender, "Du darfst jetzt auch in gesperrten Gebieten und auf Baustellen bauen, bis du dich abmeldest oder /gebiet bauen "
                + "noch einmal eingibst. Kartenstücke können dort noch ausgetauscht werden.");
        } else {
            tell(sender, "Für dich gelten wieder dieselben Grenzen wie für alle.");
        }
    }

    private void list(CommandSender sender) {
        Regions regions = module.regions();
        if (module.warning() != null) {
            tell(sender, module.warning());
        }
        if (sender instanceof Player player && module.here(player) != null) {
            tell(sender, "Du bist hier: " + module.here(player).name());
        }
        for (Region region : regions.map().regions().stream().sorted(Comparator.comparingInt(Region::stage)).toList()) {
            Access access = regions.access(region);
            Component line = Component.text("Etappe " + region.stage() + "  ", NamedTextColor.GRAY)
                .append(Component.text(region.name() + " ", NamedTextColor.WHITE))
                .append(Component.text(access.key + " ", COLORS.get(access)));
            line = access == Access.OPEN ? line.append(button("sperren", "/gebiet sperren " + region.id(), NamedTextColor.YELLOW))
                : line.append(button("öffnen", "/gebiet oeffnen " + region.id(), NamedTextColor.GREEN));
            sender.sendMessage(line);
        }
        tell(sender, "Eine ganze Etappe: /gebiet oeffnen etappe-2. Niemand hinein: /gebiet baustelle <Gebiet>. Selbst überall bauen: /gebiet bauen");
    }

    private static Component button(String text, String command, NamedTextColor color) {
        return Component.text("[" + text + "]", color, TextDecoration.BOLD).clickEvent(ClickEvent.runCommand(command));
    }

    private static void tell(CommandSender sender, String text) {
        sender.sendMessage(RegionModule.info(text));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (module.problem() != null) {
            return List.of();
        }
        List<String> options = args.length == 1 ? List.of("liste", "oeffnen", "sperren", "baustelle", "bauen")
            : args.length == 2 && ACTIONS.containsKey(args[0].toLowerCase(Locale.ROOT)) ? module.regions().choices() : List.of();
        return options.stream().filter(option -> option.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))).toList();
    }
}
