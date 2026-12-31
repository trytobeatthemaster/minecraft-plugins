package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** /bitten: was man wem versprochen hat, mit Weg dorthin und Knopf zum Zurückgeben. */
public final class FavorCommand implements TabExecutor {

    private static final String BACK = "zurueck";

    private final Supplier<Fellowship> fellowship;

    /** @param fellowship null, solange die Bewohner abgeschaltet sind */
    public FavorCommand(Supplier<Fellowship> fellowship) {
        this.fellowship = fellowship;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Das geht nur im Spiel."));
            return true;
        }
        Fellowship current = fellowship.get();
        FavorDesk desk = current == null ? null : current.favors();
        if (desk == null) {
            player.sendMessage(FavorDesk.info("Die Dorfbewohner haben gerade keine Bitten."));
            return true;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase(BACK)) {
            giveBack(player, desk, args[1]);
            return true;
        }
        List<Favor> favors = desk.of(player);
        if (favors.isEmpty()) {
            player.sendMessage(FavorDesk.info("Du hast nichts versprochen. Mit Dorfbewohnern redest du per Rechtsklick, bei Händlern dabei schleichen."));
            return true;
        }
        player.sendMessage(FavorDesk.info("Das hast du versprochen:"));
        for (Favor favor : favors) {
            Component line = Component.text(favor.residentName() + ": ", NamedTextColor.GOLD)
                .append(Component.text(favor.summary(), NamedTextColor.WHITE)).append(Component.text(details(player, desk, favor), NamedTextColor.GRAY));
            player.sendMessage(favor.isDone() ? line
                : line.append(Component.space()).append(link("[Zurückgeben]", "/bitten " + BACK + " " + favor.resident())));
        }
        return true;
    }

    private static String details(Player player, FavorDesk desk, Favor favor) {
        Location there = desk.where(favor);
        Location here = player.getLocation();
        String way = there == null || there.getWorld() != here.getWorld() ? ""
            : " " + Compass.describe(there.getX() - here.getX(), there.getZ() - here.getZ()) + ".";
        long days = Math.round(Math.ceil(desk.daysLeft(favor)));
        return favor.isDone() ? way : way + (days <= 1 ? " Noch höchstens einen Spieltag Zeit." : " Noch " + days + " Spieltage Zeit.");
    }

    private static void giveBack(Player player, FavorDesk desk, String id) {
        if (!desk.plays(player)) {
            player.sendMessage(FavorDesk.info("Zurückgeben geht nur, während du normal in der Survival-Welt spielst.").append(Component.space())
                .append(link("[Zur Survival-Welt]", "/survival")));
            return;
        }
        boolean done;
        try {
            done = desk.cancel(UUID.fromString(id.toLowerCase(Locale.ROOT)), player.getUniqueId());
        } catch (IllegalArgumentException e) {
            done = false;
        }
        player.sendMessage(FavorDesk.info(done ? "Zurückgegeben. Das nimmt dir niemand übel." : "Das ist schon erledigt oder nicht mehr offen."));
    }

    static Component link(String text, String command) {
        return Component.text(text, NamedTextColor.GREEN, TextDecoration.BOLD).clickEvent(ClickEvent.runCommand(command));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }
}
