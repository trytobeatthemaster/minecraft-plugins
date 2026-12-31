package io.github.trytobeatthemaster.serverplugin.rauchen;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;

/** /rauchen ton für alle, für Admins auch Schachteln und Pausen. */
final class SmokeCommand implements TabExecutor {

    private static final int RANGE = 20;
    private static final String ADMIN = "rauchen.admin";
    private static final List<String> OPTIONS = List.of("ton", "schachtel", "pause", "allein", "mit", "ende");

    private final SmokeModule module;

    SmokeCommand(SmokeModule module) {
        this.module = module;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "schachtel" : args[0].toLowerCase(Locale.ROOT);
        if (!action.equals("ton") && !sender.hasPermission(ADMIN)) {
            say(sender, (module.offersVoices() ? "Mit /rauchen ton schaltest du die Stimmen der Dorfbewohner ein oder aus. " : "")
                + "Zigaretten drehst du aus Papier und Laub.");
            return true;
        }
        if (action.equals("ende")) {
            int count = module.stopAll();
            say(sender, count == 0 ? "Gerade raucht niemand." : "Schluss, alle zurück an die Arbeit.");
            return true;
        }
        if (!(sender instanceof Player player)) {
            say(sender, "Das geht nur als Spieler.");
            return true;
        }
        switch (action) {
            case "ton" -> module.toggleVoices(player);
            case "schachtel" -> {
                player.getInventory().addItem(module.cigarettes().pack()).values()
                    .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
                say(player, "Eine Schachtel für dich. Rechtsklick nimmt eine Zigarette heraus.");
            }
            case "pause", "allein", "mit" -> {
                if (!SurvivalWorld.is(player.getWorld())) {
                    say(player, "Die Dorfbewohner rauchen nur in der Survival-Welt: /survival");
                } else {
                    say(player, send(player, action) ? "Mach mal Pause: Da geht jemand eine rauchen."
                        : "Gerade geht das nicht. Es braucht freie, erwachsene Dorfbewohner im Trockenen, tagsüber, "
                            + "ohne Gegner in der Nähe, und je Dorf nur eine Runde.");
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private boolean send(Player player, String action) {
        if (action.equals("mit")) {
            return module.join(player, end -> { }).isPresent();
        }
        List<Villager> free = module.candidates(player.getLocation(), RANGE);
        if (free.isEmpty()) {
            return false;
        }
        Villager first = free.getFirst();
        Optional<Villager> second = action.equals("allein") ? Optional.empty() : module.partner(first);
        return second.isPresent() && module.start(List.of(first, second.get()), Occasion.ALLEIN, end -> { }).isPresent()
            || module.start(List.of(first), Occasion.ALLEIN, end -> { }).isPresent();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        String typed = args.length == 1 ? args[0].toLowerCase(Locale.ROOT) : "";
        return args.length == 1 ? OPTIONS.stream().filter(option -> option.startsWith(typed)
            && (option.equals("ton") ? module.offersVoices() : sender.hasPermission(ADMIN))).toList() : List.of();
    }

    private static void say(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.AQUA));
    }
}
