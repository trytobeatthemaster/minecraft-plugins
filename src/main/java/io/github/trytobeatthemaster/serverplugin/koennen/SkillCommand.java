package io.github.trytobeatthemaster.serverplugin.koennen;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

final class SkillCommand implements TabExecutor {
    private final SkillsModule module;

    SkillCommand(SkillsModule module) {
        this.module = module;
    }

    private static boolean admin(CommandSender sender) {
        return sender.isOp() && sender.hasPermission("koennen.admin");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!module.enabled) {
            tell(sender, "aus");
        } else if (args.length == 0 && sender instanceof Player player) {
            module.read(player.getUniqueId(), progress -> show(player, progress));
        } else if (!admin(sender)) {
            tell(sender, "privat");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("pruefen")
            || args.length == 4 && args[0].equalsIgnoreCase("setzen")) {
            OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[1]);
            if (target == null) {
                tell(sender, "unbekannt");
            } else {
                UUID id = target.getUniqueId();
                module.read(id, progress -> check(sender, args, id, progress));
            }
        } else {
            tell(sender, "hilfe");
        }
        return true;
    }

    private static void tell(CommandSender sender, String key) {
        sender.sendMessage(Component.text(Texts.get(key), NamedTextColor.GRAY));
    }

    private void show(Player player, Progress progress) {
        if (progress == null) {
            tell(player, "fehler");
            return;
        }
        if (progress.learned.isEmpty()) {
            tell(player, "anfang");
        }
        for (Talent t : progress.learned) {
            player.sendMessage(Component.text(Texts.get(t.id) + "  ", NamedTextColor.GOLD)
                .append(Component.text(Texts.get(t.id + ".wie"), NamedTextColor.WHITE)));
        }
        progress.hints(module.thresholds).forEach(t -> tell(player, t.id + ".ahnung"));
    }

    private void check(CommandSender sender, String[] args, UUID id, Progress progress) {
        if (progress == null) {
            tell(sender, "fehler");
            return;
        }
        if (args.length == 4) {
            try {
                Field field = Field.valueOf(args[2].toUpperCase(Locale.ROOT));
                progress.set(field, Double.parseDouble(args[3].replace(',', '.')));
                module.save(id, progress);
            } catch (IllegalArgumentException e) {
                tell(sender, "hilfe");
                return;
            }
        }
        sender.sendMessage(Component.text(args[1], NamedTextColor.GOLD));
        for (Field field : Field.values()) {
            sender.sendMessage(Component.text(String.format(Locale.GERMANY, Texts.get("stunden"), field.id(), progress.hours(field))));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!admin(sender) || !module.enabled) {
            return List.of();
        }
        List<String> choices = switch (args.length) {
            case 1 -> List.of("pruefen", "setzen");
            case 2 -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
            case 3 -> args[0].equalsIgnoreCase("setzen") ? Arrays.stream(Field.values()).map(Field::id).toList() : List.of();
            default -> List.of();
        };
        return choices.stream().filter(s -> s.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))).toList();
    }
}
