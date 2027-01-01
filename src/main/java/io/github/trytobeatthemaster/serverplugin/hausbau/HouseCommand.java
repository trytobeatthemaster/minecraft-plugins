package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** Befehl /haus. Das Recht dafür steht in plugin.yml. */
final class HouseCommand implements TabExecutor {

    private static final List<String> ACTIONS = List.of("liste", "bau", "sofort", "ausbau", "schmuck", "weg", "pruefen");
    /** Platz zwischen dem Spieler und dem Grundstück: die Straße. */
    private static final int GAP_TO_PLAYER = 2;
    /** So weit entfernt darf das Haus höchstens sein, um das es geht. */
    private static final double NEAR = 24;
    private static final int NARROWEST = 7;
    private static final int WIDEST = 2 * Site.MAX_EXTENT + 1;
    private static final int TESTED = 15;
    /** An beliebiger Stelle nach dem Stil: Das Haus bekommt sicher einen Pokerraum */
    private static final String DEN = "pokerraum";
    /** Ebenso: sicher mit oder sicher ohne Garten, sonst entscheidet das Los */
    private static final String GARDEN = "garten";
    private static final String BARE = "ohne-garten";

    private final HouseModule module;

    HouseCommand(HouseModule module) {
        this.module = module;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "liste" : args[0].toLowerCase(Locale.ROOT);
        List<String> rest = Stream.of(args).skip(1).map(word -> word.toLowerCase(Locale.ROOT)).toList();
        List<String> allowed = switch (action) {
            case "ausbau" -> List.of("sofort");
            case "schmuck" -> List.of("an", "aus", "sofort");
            case "weg" -> List.of("trotzdem");
            default -> rest;
        };
        Optional<String> unknown = rest.stream().filter(word -> !allowed.contains(word)).findFirst();
        if (unknown.isPresent()) {
            HouseModule.tell(sender, "„" + unknown.get() + "“ gibt es hier nicht, nur " + String.join(", ", allowed) + ".");
            return true;
        }
        switch (action) {
            case "liste" -> list(sender);
            case "bau" -> build(sender, rest, false);
            case "sofort" -> {
                if (!rest.isEmpty()) {
                    build(sender, rest, true);
                } else {
                    HouseModule.tell(sender, module.hurry() ? "Der Rest entsteht jetzt ohne die Villager."
                        : "Gerade wird kein Haus gebaut. Für ein neues: /haus sofort <Stil>");
                }
            }
            case "ausbau" -> nearest(sender).ifPresent(lot -> module.change(sender, lot, rest.contains("sofort"),
                house -> house.next().map(extension -> new Lot.State(extension.after().order().stage(), lot.now().festive())),
                "Das Haus ist ausgewachsen, mehr hat auf dem Grundstück nicht Platz."));
            case "schmuck" -> {
                boolean festive = !rest.contains("aus");
                nearest(sender).ifPresent(lot -> module.change(sender, lot, rest.contains("sofort"),
                    house -> lot.now().festive() == festive ? Optional.empty() : Optional.of(new Lot.State(lot.now().stage(), festive)),
                    festive ? "Das Haus ist schon geschmückt." : "Da hängt kein Schmuck."));
            }
            case "weg" -> nearest(sender).ifPresent(lot -> module.remove(sender, lot, rest.contains("trotzdem")));
            case "pruefen" -> check(sender);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void list(CommandSender sender) {
        HouseModule.tell(sender, "/haus bau <Stil> [Zweck] [Wohlstand 1-5] [Stufe 1-5] [Breite] [Seed] baut vor dir, die Haustür zeigt zu dir.");
        HouseModule.tell(sender, "Mit dem Wort " + DEN + " dahinter bekommt es sicher ein Hinterzimmer oder einen Keller zum Pokern, mit " + GARDEN
            + " sicher einen Garten, mit " + BARE + " keinen.");
        HouseModule.tell(sender, "Stile: " + String.join(", ", styles()) + ". Zwecke: " + String.join(", ", purposes()) + ".");
        for (Lot lot : module.lots()) {
            String state = switch (lot.work()) {
                case FERTIG -> "Stufe " + lot.now().stage() + (lot.now().festive() ? ", geschmückt" : "");
                case BAU, UMBAU -> "im Bau, " + (int) (module.progress(lot) * 100) + " %";
                case WEG -> "wird zurückgenommen";
            };
            HouseModule.tell(sender, lot.title() + " bei " + HouseModule.place(lot) + ": " + state);
        }
    }

    private static List<String> styles() {
        return Stream.of(Style.values()).map(Style::id).toList();
    }

    private static List<String> purposes() {
        return Stream.of(Purpose.values()).map(Purpose::id).toList();
    }

    /** Das Haus, vor dem der Spieler steht. In der Konsole das zuletzt gebaute. */
    private Optional<Lot> nearest(CommandSender sender) {
        Optional<Lot> found = sender instanceof Player player
            ? module.lots().stream().filter(lot -> Worksite.distance(lot, player.getLocation()) < NEAR)
                .min(Comparator.comparingDouble(lot -> Worksite.distance(lot, player.getLocation())))
            : module.lots().stream().reduce((first, second) -> second);
        if (found.isEmpty()) {
            HouseModule.tell(sender, "Hier steht kein Haus von /haus bau. Geh näher heran, alle stehen in /haus liste.");
        }
        return found;
    }

    // -------------------------------------------------------------------- Bauen

    private void build(CommandSender sender, List<String> args, boolean quick) {
        Optional<Style> style = args.isEmpty() ? Optional.empty() : Style.byId(args.getFirst());
        if (style.isEmpty()) {
            HouseModule.tell(sender, "Welcher Stil? Zur Wahl stehen " + String.join(", ", styles()) + ".");
            return;
        }
        List<String> rest = new ArrayList<>(args.subList(1, args.size()));
        boolean den = rest.removeIf(DEN::equals);
        boolean garden = rest.removeIf(GARDEN::equals);
        boolean bare = rest.removeIf(BARE::equals);
        Purpose purpose = Purpose.WOHNHAUS;
        if (!rest.isEmpty() && !rest.getFirst().matches("-?\\d+")) {
            Optional<Purpose> wanted = Purpose.byId(rest.removeFirst());
            if (wanted.isEmpty()) {
                HouseModule.tell(sender, "Welcher Zweck? Zur Wahl stehen " + String.join(", ", purposes()) + ".");
                return;
            }
            purpose = wanted.get();
        }
        Location spot = sender instanceof Player player ? player.getLocation() : null;
        long seed;
        int wealth;
        int stage;
        int width;
        try {
            wealth = rest.isEmpty() ? 3 : Integer.parseInt(rest.removeFirst());
            stage = rest.isEmpty() ? 3 : Integer.parseInt(rest.removeFirst());
            width = rest.isEmpty() ? 13 + 2 * wealth + (purpose.isHall() ? 4 : 0) : Integer.parseInt(rest.removeFirst());
            seed = rest.isEmpty() ? ThreadLocalRandom.current().nextInt(1_000_000) : Long.parseLong(rest.removeFirst());
            if (spot == null && rest.size() == 2) {
                // Konsole: Ort des Grundstücks, die Straße liegt im Süden
                spot = new Location(SurvivalWorld.world(), Integer.parseInt(rest.get(0)), 0, Integer.parseInt(rest.get(1)));
            }
        } catch (NumberFormatException e) {
            HouseModule.tell(sender, "Das ist keine Zahl. Reihenfolge: Stil, Zweck, Wohlstand, Stufe, Breite, Seed.");
            return;
        }
        if (wealth < 1 || wealth > 5 || stage < 1 || stage > Commission.STAGES || width < NARROWEST || width > WIDEST) {
            HouseModule.tell(sender, "Wohlstand und Stufe gehen von 1 bis 5, die Breite von " + NARROWEST + " bis " + WIDEST + ".");
            return;
        }
        if (spot == null) {
            HouseModule.tell(sender, "In der Konsole fehlen nach dem Seed noch die Koordinaten x und z.");
            return;
        }
        World world = spot.getWorld();
        if (world.getEnvironment() != World.Environment.NORMAL) {
            HouseModule.tell(sender, "Häuser gibt es nur in der Oberwelt.");
            return;
        }
        int half = width / 2;
        int back = Math.clamp(half, 8, 12);
        int x = spot.getBlockX();
        int z = spot.getBlockZ();
        Side street = Side.SOUTH;
        if (sender instanceof Player) {
            // Blickrichtung 0 ist Süden, dann geht es im Uhrzeigersinn weiter
            Side ahead = Side.SOUTH.turn(Math.round(spot.getYaw() / 90));
            x += ahead.dx * (back + GAP_TO_PLAYER);
            z += ahead.dz * (back + GAP_TO_PLAYER);
            street = ahead.opposite();
        }
        Lot lot = Lot.create(new Lot.Place(world.getUID(), x, 0, z, street, half, back), style.get(), purpose, wealth, seed,
            new Lot.State(stage, false), quick).garden(bare ? Garden.NONE : Garden.choose(seed, 2 * half + 1, 2 * back + 1, garden));
        // Ohne das Wort entscheidet das Los, und wer baut, erfährt davon nichts
        boolean lucky = !module.hasDenNear(new Location(world, x, spot.getY(), z)) && Den.fallsTo(lot.commission(Site.flat(width, 2 * back + 1), lot.now()));
        module.start(sender, lot.den(den || lucky), den, garden && !bare);
    }

    // ------------------------------------------------------------------- Prüfen

    /** Plant viele Häuser im Speicher und meldet Blöcke, die der Server nicht kennt. */
    private void check(CommandSender sender) {
        HouseModule.tell(sender, "Die Baupläne werden geprüft …");
        Bukkit.getScheduler().runTaskAsynchronously(module.plugin(), () -> {
            Set<String> blocks = new TreeSet<>();
            int count = 0;
            for (Style style : Style.values()) {
                for (Purpose purpose : Purpose.values()) {
                    for (int seed = 0; seed < TESTED; seed++) {
                        Commission order = new Commission(Site.flat(15 + seed % 3 * 6, 19), purpose, style, 1 + seed % 5, 1 + seed / 5 % 5, seed, seed % 2 == 0, seed % 3 == 0)
                            .garden(Garden.choose(seed, 15 + seed % 3 * 6, 19, seed % 2 == 1));
                        Optional<House> house = House.plan(order);
                        count += house.isPresent() ? 1 : 0;
                        house.ifPresent(found -> blocks.addAll(found.blocks().values()));
                    }
                }
            }
            Set<String> unknown = new TreeSet<>();
            for (String block : blocks) {
                try {
                    Bukkit.createBlockData(block);
                } catch (IllegalArgumentException e) {
                    unknown.add(block);
                }
            }
            String result = count + " Häuser mit " + blocks.size() + " verschiedenen Blöcken geprüft, "
                + (unknown.isEmpty() ? "alle sind gültig." : "ungültig: " + String.join(", ", unknown));
            if (module.plugin().isEnabled()) {
                Bukkit.getScheduler().runTask(module.plugin(), () -> HouseModule.tell(sender, result));
            }
        });
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        String action = args[0].toLowerCase(Locale.ROOT);
        boolean build = action.equals("bau") || action.equals("sofort");
        List<String> options = switch (args.length) {
            case 1 -> ACTIONS;
            case 2 -> build ? styles() : switch (action) {
                case "ausbau" -> List.of("sofort");
                case "schmuck" -> List.of("an", "aus");
                case "weg" -> List.of("trotzdem");
                default -> List.of();
            };
            case 3 -> build ? purposes() : action.equals("schmuck") ? List.of("sofort") : List.of();
            case 4, 5 -> build ? IntStream.rangeClosed(1, 5).mapToObj(String::valueOf).toList() : List.of();
            default -> List.of();
        };
        if (build && args.length > 3) {
            List<String> said = List.of(args).subList(3, args.length - 1);
            options = Stream.concat(options.stream(), Stream.of(DEN, GARDEN, BARE).filter(word -> !said.contains(word))).toList();
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.startsWith(typed)).toList();
    }
}
