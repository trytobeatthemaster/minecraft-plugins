package io.github.trytobeatthemaster.serverplugin.siedlung.rat;

import io.github.trytobeatthemaster.serverplugin.siedlung.Pulse;
import io.github.trytobeatthemaster.serverplugin.siedlung.SettlementModule;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.Works;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Building;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Bulletin;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Settlement;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** Befehl /siedlung. Lesen darf jeder, eingreifen nur, wer das Recht dazu hat. Nötig ist er nie. */
public final class SettlementCommand implements TabExecutor {

    private static final String ADMIN = "siedlung.admin";
    private static final List<String> ACTIONS = List.of("stand", "planen", "wachstum", "anhalten", "weiter", "tag", "tempo", "zurück", "gründen");
    /** Ab hier zählen die Wege, die es im Ort einfach gibt */
    private static final int PATHS = 1_000_000;
    private static final int MOST_DAYS = 12;
    private static final int MOST_TEMPO = 20;

    private final SettlementModule module;

    public SettlementCommand(SettlementModule module) {
        this.module = module;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            read(sender);
            return true;
        }
        String action = args[0].toLowerCase(Locale.ROOT).replace("ue", "ü");
        if (!sender.hasPermission(ADMIN)) {
            tell(sender, "Den Aushang liest du mit /siedlung. Alles andere macht der Ort selbst.", NamedTextColor.GRAY);
            return true;
        }
        if (!ACTIONS.contains(action)) {
            return false;
        }
        if (action.equals("gründen")) {
            tell(sender, args.length < 2 ? "Welcher Ort? " + (module.unfounded().isEmpty() ? "Alle mit Plan sind schon gegründet."
                : String.join(", ", module.unfounded())) : module.found(args[1].toLowerCase(Locale.ROOT)), NamedTextColor.YELLOW);
            return true;
        }
        Pulse pulse = module.pulse();
        if (pulse == null || module.towns().isEmpty()) {
            tell(sender, module.problem() != null ? module.problem() : nothing(), NamedTextColor.YELLOW);
            return true;
        }
        switch (action) {
            case "planen" -> {
                Township town = args.length == 2 ? GrowthDesk.find(module.towns(), args[1]).orElse(null)
                    : args.length == 1 && module.towns().size() == 1 ? module.towns().iterator().next() : null;
                tell(sender, town == null ? "Welcher Ort? /siedlung planen <Ort>" : module.plan(town), NamedTextColor.YELLOW);
            }
            case "stand" -> module.towns().forEach(town -> report(sender, town, pulse));
            case "wachstum" -> growth(sender, List.of(args).subList(1, args.length));
            case "anhalten" -> {
                module.rest(true);
                tell(sender, "Alle Orte halten an, auch nach einem Neustart. Weiter mit /siedlung weiter", NamedTextColor.GREEN);
            }
            case "weiter" -> {
                module.rest(false);
                tell(sender, "Es geht weiter, die Pause zählt nicht mit.", NamedTextColor.GREEN);
            }
            case "tag" -> days(sender, args);
            case "tempo" -> tempo(sender, args, pulse);
            default -> takeBack(sender, args, pulse);
        }
        return true;
    }

    private String nothing() {
        return module.unfounded().isEmpty() ? "Hier gibt es noch keinen Ort. Pläne kommen mit der Karte."
            : "Noch nicht gegründet: " + String.join(", ", module.unfounded())
                + ". Das geschieht gleich von selbst.";
    }

    private static void tell(CommandSender sender, String text, TextColor color) {
        sender.sendMessage(Component.text(text, color));
    }

    /** Für Spieler als Buch, für die Konsole als Text. */
    private void read(CommandSender sender) {
        if (module.pulse() == null || module.towns().isEmpty()) {
            tell(sender, sender.hasPermission(ADMIN) && module.problem() != null ? module.problem()
                : module.towns().isEmpty() ? nothing() : "Der Ort macht gerade Pause.", NamedTextColor.YELLOW);
            return;
        }
        if (sender instanceof Player player) {
            Township town = module.towns().stream().min(Comparator.comparingDouble(one ->
                Math.hypot(one.town().x() - player.getX(), one.town().z() - player.getZ()))).orElseThrow();
            player.openBook(module.board(town).book(town));
            return;
        }
        for (Township town : module.towns()) {
            tell(sender, town.town().name(), NamedTextColor.GOLD);
            module.board(town).sections(town).forEach(section ->
                tell(sender, section.title() + ": " + String.join(" ", section.lines()).replace("\n", "; "), NamedTextColor.WHITE));
        }
    }

    private void report(CommandSender sender, Township town, Pulse pulse) {
        var settlement = town.settlement();
        tell(sender, town.town().name() + ", " + settlement.rank().title() + " am Tag " + Math.max(0, pulse.realm().state().lastDay()) + ", "
            + Math.round(pulse.share() * 100) + " Prozent des Tages sind zu sehen" + (pulse.resting() ? ", angehalten" : "")
            + (pulse.tempo() > 1 ? ", Tempo " + pulse.tempo() : ""), NamedTextColor.GOLD);
        long ruins = settlement.buildings().stream().filter(Building::ruin).count();
        tell(sender, settlement.heads() + " Leute, " + settlement.buildings().size() + " Bauten, davon verfallen " + ruins
            + ". Vorrat für " + Math.round(settlement.foodDays()) + " Tage", NamedTextColor.GRAY);
        tell(sender, module.gathering(town), NamedTextColor.GRAY);
        tell(sender, "Stadtplanung: " + (town.page().planning.isEmpty() ? "noch keine" : town.page().planning), NamedTextColor.GRAY);
        tell(sender, GrowthDesk.line(town), settlement.pace() == Settlement.NORMAL_PACE ? NamedTextColor.GRAY : NamedTextColor.AQUA);
        String sites = module.works().sites(town.town()).stream().filter(site -> site.building() < PATHS)
            .filter(site -> site.state() != Works.State.WARTET || site.shown() < 1)
            .map(site -> Bulletin.name(pulse.realm(), settlement, site.building()) + " (" + site.building() + ") "
                + site.state().name().toLowerCase(Locale.ROOT) + " " + Math.round(site.shown() * 100) + " %").collect(Collectors.joining(", "));
        tell(sender, "Baustellen: " + (sites.isEmpty() ? "keine" : sites), NamedTextColor.GRAY);
        List<String> away = module.travelling(town);
        if (!away.isEmpty()) {
            tell(sender, "Noch unterwegs: " + String.join(", ", away), NamedTextColor.GRAY);
        }
        if (Bulletin.waitsForVisit(settlement) && !town.page().visited) {
            tell(sender, "Der Rat wartet, bis wieder ein Spieler vorbeikommt", NamedTextColor.GRAY);
        }
        module.problems(town).forEach(problem -> tell(sender, problem, NamedTextColor.YELLOW));
    }

    private void days(CommandSender sender, String[] args) {
        Integer days = args.length < 2 ? Integer.valueOf(1) : number(args[1]);
        if (days == null || days < 1 || days > MOST_DAYS) {
            tell(sender, "Zwischen 1 und " + MOST_DAYS + " Tagen auf einmal.", NamedTextColor.YELLOW);
            return;
        }
        int done = module.advance(days);
        tell(sender, done + (done == 1 ? " Tag" : " Tage") + " gerechnet. Zu sehen ist alles, sobald es gebaut ist.", NamedTextColor.GREEN);
    }

    /** {@code [Ort] [Zahl] [Grund]}. Gibt es nur einen Ort, darf der Name fehlen. */
    private void growth(CommandSender sender, List<String> words) {
        List<Township> towns = List.copyOf(module.towns());
        Township town = words.isEmpty() ? null : GrowthDesk.find(towns, words.getFirst()).orElse(null);
        List<String> rest = town == null ? words : words.subList(1, words.size());
        if (rest.isEmpty()) {
            (town == null ? towns : List.of(town)).forEach(one ->
                tell(sender, one.town().name() + ": " + GrowthDesk.line(one), NamedTextColor.GOLD));
            tell(sender, "Ändern: /siedlung wachstum <Ort> <0 bis " + Settlement.FASTEST_PACE + "> [Grund], "
                + Settlement.NORMAL_PACE + " ist normal, 0 hält den Ausbau an.", NamedTextColor.GRAY);
            return;
        }
        Integer percent = GrowthDesk.percent(rest.getFirst());
        town = town == null && towns.size() == 1 && rest.getFirst().matches("[-0-9].*") ? towns.getFirst() : town;
        if (town == null) {
            tell(sender, "Welcher Ort? " + towns.stream().map(Township::id).collect(Collectors.joining(", ")), NamedTextColor.YELLOW);
            return;
        }
        if (percent == null) {
            tell(sender, "Das Wachstum geht von 0 bis " + Settlement.FASTEST_PACE + " Prozent, " + Settlement.NORMAL_PACE + " ist normal.",
                NamedTextColor.YELLOW);
            return;
        }
        int before = town.settlement().pace();
        if (before == percent) {
            tell(sender, town.town().name() + " wächst schon mit " + percent + " Prozent.", NamedTextColor.YELLOW);
            return;
        }
        module.setPace(town, GrowthDesk.change(town, percent, sender instanceof Player ? sender.getName() : "Konsole",
            String.join(" ", rest.subList(1, rest.size()))));
        tell(sender, town.town().name() + " wächst jetzt mit " + percent + " statt " + before + " Prozent, auch nach einem Neustart.",
            NamedTextColor.GREEN);
        if (!GrowthDesk.meaning(percent).isEmpty()) {
            tell(sender, GrowthDesk.meaning(percent), NamedTextColor.GRAY);
        }
    }

    private void tempo(CommandSender sender, String[] args, Pulse pulse) {
        Integer tempo = args.length < 2 ? null : number(args[1]);
        if (tempo == null || tempo < 1 || tempo > MOST_TEMPO) {
            tell(sender, "Tempo 1 bis " + MOST_TEMPO + ", 1 ist normal. Gerade: " + pulse.tempo()
                + ". Das dreht die Uhr aller Orte und ist nur zum Testen. Schneller wachsen: /siedlung wachstum", NamedTextColor.YELLOW);
            return;
        }
        pulse.setTempo(tempo);
        tell(sender, tempo == 1 ? "Wieder im gewohnten Tempo." : "Tempo " + tempo + " bis zum Neustart.", NamedTextColor.GREEN);
    }

    private void takeBack(CommandSender sender, String[] args, Pulse pulse) {
        Integer number = args.length < 2 ? null : number(args[1].split("-")[0]);
        for (Township town : module.towns()) {
            if (number != null && town.settlement().building(number).isPresent()) {
                String name = Bulletin.name(pulse.realm(), town.settlement(), number);
                tell(sender, module.takeBack(town, number) ? NoticeBoard.upper(name) + " wird zurückgenommen."
                    : "Dazu gibt es in der Welt nichts zurückzunehmen.", NamedTextColor.GREEN);
                return;
            }
        }
        tell(sender, "Welcher fertige Bau? Die Nummern stehen in der Vervollständigung mit Tab.", NamedTextColor.YELLOW);
    }

    private static Integer number(String text) {
        return text.matches("[0-9]{1,6}") ? Integer.valueOf(text) : null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(ADMIN)) {
            return List.of();
        }
        boolean growth = args.length == 3 && args[0].equalsIgnoreCase("wachstum");
        Stream<String> all = args.length == 1 ? ACTIONS.stream() : growth ? Stream.of("100", "0", "50", "150", "200") : args.length != 2 ? Stream.of()
            : switch (args[0].toLowerCase(Locale.ROOT)) {
                case "wachstum", "planen" -> module.towns().stream().map(Township::id);
                case "tag" -> Stream.of("1", "3", "12");
                case "tempo" -> Stream.of("1", "5", "20");
                case "gründen" -> module.unfounded().stream();
                case "zurück" -> module.towns().stream().flatMap(town -> town.settlement().buildings().stream())
                    .filter(building -> building.x() != 0 || building.z() != 0).map(building -> building.number() + "-" + building.work());
                default -> Stream.of();
            };
        String begun = args[args.length - 1].toLowerCase(Locale.ROOT);
        return all.filter(word -> word.startsWith(begun)).toList();
    }
}
