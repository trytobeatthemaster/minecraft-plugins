package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.auftrag.Action;
import io.github.trytobeatthemaster.serverplugin.auftrag.Notation;
import io.github.trytobeatthemaster.serverplugin.auftrag.Performer;
import io.github.trytobeatthemaster.serverplugin.auftrag.Refusal;
import io.github.trytobeatthemaster.serverplugin.auftrag.Sheet;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deeds;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Memory;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Section;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Will;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Level;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;

/** /bewohner für Admins, nur /bewohner ki ist für alle da. Nichts davon verändert Gedächtnis oder Freundschaften. */
final class BewohnerCommand implements TabExecutor {

    static final String PERMISSION = "bewohner.admin";
    private static final int REACH = 20;
    private static final int SHOWN_MEMORIES = 5;
    private static final int SHOWN_BONDS = 5;

    private final BewohnerModule module;

    BewohnerCommand(BewohnerModule module) {
        this.module = module;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
        if (action.equals("ki")) {
            freeSpeech(sender, args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "");
            return true;
        }
        if (!sender.hasPermission(PERMISSION)) {
            problem(sender, "Für dich gibt es hier /" + label + " ki an und /" + label + " ki aus.");
            return true;
        }
        switch (action) {
            case "an" -> {
                module.setActive(true);
                say(sender, "Die Bewohner leben auf. Das dauert einen Moment.");
                return true;
            }
            case "aus" -> {
                module.setActive(false);
                say(sender, "Alle sind wieder ganz normale Villager. Was sie wissen, bleibt gespeichert.");
                return true;
            }
            default -> { }
        }
        if (module.residents() == null) {
            say(sender, "Die Bewohner sind abgeschaltet. Einschalten mit /" + label + " an");
            return true;
        }
        switch (action) {
            case "info" -> info(sender, args.length > 1 ? args[1] : null);
            case "liste" -> list(sender);
            case "tu" -> act(sender, args);
            case "holen" -> bringBack(sender, rest(args, 1));
            case "zeit" -> say(sender, module.residents().toggleFreeClock()
                ? "Die Dorfzeit läuft jetzt so schnell wie der Server, zum Testen mit /tick sprint."
                : "Die Dorfzeit läuft wieder höchstens in echter Geschwindigkeit.");
            case "steckbrief" -> portrait(sender, rest(args, 1));
            case "auftrag" -> order(sender, rest(args, 1));
            case "leitung" -> {
                if (!(sender instanceof Player player)) {
                    problem(sender, "Nur Spieler können eine Gruppe leiten.");
                } else if (args.length == 1) {
                    say(sender, module.leads().list());
                } else {
                    try {
                        say(sender, "Leitung " + module.lead(player, rest(args, 1)) + " beginnt.");
                    } catch (IllegalArgumentException e) {
                        problem(sender, e.getMessage());
                    }
                }
            }
            case "beispiel" -> sample(sender, rest(args, 1));
            case "beenden" -> {
                String id = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : null;
                boolean ended = module.leads().cancel(id);
                if (module.desk().cancel(id) || ended) {
                    say(sender, "Beendet.");
                } else {
                    problem(sender, "Den gibt es nicht. " + module.desk().list() + " " + module.leads().list());
                }
            }
            case "marke" -> {
                module.desk().signal(rest(args, 1).toLowerCase(Locale.ROOT));
                say(sender, "Marke gesetzt.");
            }
            case "sag" -> speak(sender, args.length > 1 ? args[1] : "", rest(args, 2));
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Ob Bewohner diesem Spieler frei antworten oder nur aus dem Buch. */
    private void freeSpeech(CommandSender sender, String choice) {
        if (!(sender instanceof Player player)) {
            problem(sender, "Das entscheidet jeder Spieler für sich. Für alle schaltet es /ki gespräche aus.");
            return;
        }
        if (choice.equals("an") || choice.equals("aus")) {
            module.optOut().set(player, choice.equals("aus"));
        }
        say(player, module.optOut().has(player)
            ? "Was du Dorfbewohnern sagst, bleibt auf diesem Server. Sie antworten aus ihrem Antwortbuch. Freie Antworten: /bewohner ki an"
            : (module.freeReplies(player) ? "" : "Gerade antworten Dorfbewohner nur aus ihrem Antwortbuch. Sonst gilt: ")
                + "Was du Dorfbewohnern sagst, geht an einen KI-Dienst (Anthropic), damit sie frei antworten können, dazu Stichworte, was "
                + "sie an dir sehen und von dir wissen. Dein Name und der übrige Chat bleiben hier. Abschalten: /bewohner ki aus");
    }

    // ------------------------------------------------------------------ Info

    private void info(CommandSender sender, String key) {
        Residents residents = module.residents();
        Villager villager = null;
        if (key == null && sender instanceof Player player && player.getTargetEntity(REACH) instanceof Villager target) {
            villager = target;
        } else if (key != null) {
            Optional<Resident> found = find(key);
            if (found.isEmpty()) {
                problem(sender, "Niemand hier heißt " + key + ". Alle zeigt /bewohner liste");
                return;
            }
            villager = found.get().villager();
        }
        if (villager == null) {
            overview(sender);
            return;
        }
        Optional<Resident> found = residents.of((Entity) villager);
        if (found.isEmpty()) {
            say(sender, "Dieser Villager lebt nicht in der Survival-Welt und bleibt Vanilla.");
            return;
        }
        Resident resident = found.get();
        if (resident.mind() == null) {
            title(sender, "Villager ohne eigenes Leben");
            line(sender, "Einstufung", resident.handling().title() + ", " + resident.verdict);
            return;
        }
        describe(sender, resident);
    }

    private void describe(CommandSender sender, Resident resident) {
        Residents residents = module.residents();
        Mind mind = resident.mind();
        long now = residents.clock().time();
        Choice choice = resident.will().current();
        title(sender, mind.title() + ", " + mind.mood(now).title());
        line(sender, "Einstufung", resident.handling().title() + ", " + resident.verdict + (resident.near ? "" : ", gerade fern"));
        line(sender, "Wesen", mind.traits().describe() + ". Marotte: " + mind.quirk());
        line(sender, "Bedürfnisse", Arrays.stream(Need.values())
            .map(need -> need.name().toLowerCase(Locale.ROOT) + " " + Math.round(mind.needs().get(need))).collect(Collectors.joining(", ")));
        line(sender, "Steuert", resident.held ? Priority.VORRANG.title() : resident.priority().title());
        line(sender, "Ziel", resident.agenda.current() != null ? "Auftrag: " + resident.agenda.current().purpose()
            : choice == null ? "keins, Vanilla-Zeit" : choice.deed().title() + " (" + choice.deed().id() + ") bei " + choice.place()
            + ", " + Math.round(choice.score()) + " Punkte");
        line(sender, "Warum", resident.will().why());
        line(sender, "Heute geplant", Arrays.stream(Section.values()).filter(section -> mind.plan().at(section) != null)
            .map(section -> section.title() + " " + mind.plan().at(section)).collect(Collectors.joining(", ")));
        line(sender, "Zuletzt", String.join(", ", resident.will().diary().reversed().stream().limit(8).toList()));
        String memories = mind.memories().all().stream()
            .sorted(Comparator.comparingDouble((Memory memory) -> -memory.strength(now))).limit(SHOWN_MEMORIES)
            .map(memory -> residents.describe(memory) + " (" + Math.round(memory.strength(now)) + ")").collect(Collectors.joining(" | "));
        line(sender, "Weiß noch", memories.isEmpty() ? "nichts Besonderes" : memories);
        String bonds = mind.bonds().all().entrySet().stream()
            .sorted(Comparator.comparingDouble(entry -> -Math.abs(entry.getValue().value()))).limit(SHOWN_BONDS)
            .filter(entry -> Math.round(entry.getValue().value()) != 0)
            .map(entry -> residents.nameOf(entry.getKey()) + " " + Math.round(entry.getValue().value()) + " ("
                + mind.bonds().standing(entry.getKey()).title() + ")").collect(Collectors.joining(", "));
        line(sender, "Beziehungen", bonds.isEmpty() ? "noch keine" : bonds);
    }

    private void overview(CommandSender sender) {
        Residents residents = module.residents();
        title(sender, "Bewohner");
        line(sender, "Einstufung", residents.all().stream()
            .collect(Collectors.groupingBy(resident -> resident.verdict.equals(Resident.UNCHECKED)
                ? resident.verdict : resident.handling().title(), Collectors.counting())).entrySet().stream()
            .map(entry -> entry.getValue() + " " + entry.getKey()).collect(Collectors.joining(", ")));
        line(sender, "Gerade aktiv", String.valueOf(residents.nearCount()));
        line(sender, "Rechenzeit", String.format(Locale.GERMAN, "%.2f ms je Tick, Spitze %.1f ms%s", residents.pace().average(),
            residents.pace().peak(), residents.pace().everyday() ? "" : ", Alltag ruht"));
        line(sender, "Seit dem Start", residents.results().entrySet().stream().map(entry -> {
            int[] ends = entry.getValue();
            int failed = ends[Will.End.FAILED.ordinal()];
            return entry.getKey() + " " + Arrays.stream(ends).sum() + (failed == 0 ? "" : " (" + failed + " nicht hingekommen)");
        }).collect(Collectors.joining(", ")));
        line(sender, "Dorfzeit", "Tag " + residents.clock().day() + ", " + residents.clock().time() % VillageClock.DAY);
    }

    private void list(CommandSender sender) {
        List<Resident> living = module.residents().living();
        title(sender, living.size() + " Bewohner");
        living.stream().sorted(Comparator.comparing(resident -> resident.mind().key())).forEach(resident -> {
            Location at = resident.villager().getLocation();
            Choice choice = resident.will().current();
            sender.sendMessage(Component.text(resident.mind().title(), NamedTextColor.WHITE)
                .append(Component.text(" " + at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ() + ", "
                    + (choice == null ? resident.priority().title() : choice.deed().title())
                    + (resident.near ? "" : ", fern"), NamedTextColor.GRAY))
                .clickEvent(ClickEvent.runCommand("/bewohner info " + resident.mind().key())));
        });
    }

    // --------------------------------------------------------------- Eingriffe

    /** /bewohner tu <Handlung> [Name] */
    private void act(CommandSender sender, String[] args) {
        Optional<Resident> resident = args.length > 2 ? find(args[2])
            : sender instanceof Player player && player.getTargetEntity(REACH) instanceof Villager target
            ? module.residents().of(target).filter(Resident::alive) : Optional.empty();
        if (args.length < 2 || Deeds.find(args[1]).isEmpty()) {
            problem(sender, "Möglich sind: " + Deeds.ALL.stream().map(deed -> deed.id()).collect(Collectors.joining(", ")));
        } else if (resident.isEmpty()) {
            problem(sender, "Sieh einen Bewohner an oder nenne seinen Namen.");
        } else {
            String reason = module.residents().demonstrate(resident.get(), Deeds.find(args[1]).get());
            if (reason == null) {
                say(sender, resident.get().mind().name() + " zeigt es dir. Das hinterlässt keine Erinnerung.");
            } else {
                problem(sender, reason);
            }
        }
    }

    private static String rest(String[] args, int from) {
        return String.join(" ", Arrays.asList(args).subList(Math.min(from, args.length), args.length));
    }

    private void portrait(CommandSender sender, String key) {
        Performer performer = key.isEmpty() && sender instanceof Player player && player.getTargetEntity(REACH) instanceof Villager target
            ? module.residents().of(target).filter(Resident::alive).map(found -> module.desk().find(found.mind().key())).orElse(null)
            : module.desk().find(key);
        if (performer == null) {
            problem(sender, "Sieh einen Bewohner an oder nenne seinen Namen.");
            return;
        }
        Sheet sheet = performer.sheet();
        title(sender, sheet.name() + " (" + sheet.id() + "), " + sheet.role() + ", " + sheet.mood());
        line(sender, "Gerade", sheet.doing() + (sheet.busy() ? ", nimmt nichts Neues an" : ""));
        sheet.notes().forEach(note -> sender.sendMessage(Component.text("  " + note, NamedTextColor.WHITE)));
    }

    private void order(CommandSender sender, String text) {
        if (text.isEmpty()) {
            title(sender, "Aufträge");
            line(sender, "Läuft", module.desk().list());
            line(sender, "Geben", "/bewohner auftrag " + OrderLine.HELP);
            line(sender, "Schritte", Arrays.stream(Skill.values()).filter(skill -> OrderBody.SKILLS.contains(skill))
                .map(Skill::usage).collect(Collectors.joining(", ")));
            line(sender, "Dazu", "| bis <Bedingung> | höchstens <Sekunden> | sonst weiter oder sonst ende. Bedingungen: "
                + Notation.CONDITIONS);
            line(sender, "Ziele", Notation.TARGETS);
            return;
        }
        try {
            say(sender, module.desk().assign(text, report -> line(sender, "Auftrag", report)));
        } catch (IllegalArgumentException e) {
            problem(sender, e.getMessage());
        }
    }

    private void sample(CommandSender sender, String word) {
        Sample sample = Arrays.stream(Sample.values()).filter(one -> one.word().equalsIgnoreCase(word)).findFirst().orElse(null);
        if (sample == null) {
            title(sender, "Beispiele");
            for (Sample one : Sample.values()) {
                sender.sendMessage(Component.text(one.word(), NamedTextColor.WHITE)
                    .append(Component.text(" " + one.about(), NamedTextColor.GRAY))
                    .clickEvent(ClickEvent.runCommand("/bewohner beispiel " + one.word())));
            }
            return;
        }
        Player player = sender instanceof Player self ? self : Bukkit.getOnlinePlayers().stream().findFirst().orElse(null);
        List<String> cast = player == null ? List.of() : module.desk().nearby(player.getLocation(), sample.people());
        if (cast.size() < sample.people()) {
            problem(sender, "Dafür braucht es " + sample.people() + " freie Bewohner in 48 Blöcken, hier sind " + cast.size() + ".");
            return;
        }
        order(sender, sample.text(cast));
    }

    private void speak(CommandSender sender, String key, String text) {
        Performer performer = module.desk().find(key);
        if (performer == null || text.isBlank()) {
            problem(sender, "So geht es: /bewohner sag <Name> <Text>");
            return;
        }
        try {
            Refusal refusal = performer.rehearse(Action.clean(text));
            if (refusal != null) {
                problem(sender, performer.sheet().name() + " " + refusal.text() + ".");
            }
        } catch (IllegalArgumentException e) {
            problem(sender, e.getMessage());
        }
    }

    /** Bringt zurück, wer nur beim Ausprobieren getötet wurde. Mit Namen auch jemanden, der im Spiel gestorben ist. */
    private void bringBack(CommandSender sender, String name) {
        Location spot = sender instanceof Player player ? player.getLocation() : null;
        if (spot == null || !module.residents().real().home(spot.getWorld())) {
            problem(sender, "Stell dich dorthin, wo sie erscheinen sollen, in der Survival-Welt.");
            return;
        }
        module.store().graves().whenComplete((lost, failure) -> Bukkit.getScheduler().runTask(module.plugin(), () -> {
            if (failure != null) {
                module.plugin().getLogger().log(Level.WARNING, "Archiv nicht lesbar", failure);
                problem(sender, "Das Archiv ließ sich nicht lesen, der Grund steht im Server-Log.");
            } else if (module.residents() != null) {
                bringBack(sender, name, spot, lost);
            }
        }));
    }

    private void bringBack(CommandSender sender, String name, Location spot, List<MindStore.Lost> lost) {
        Residents residents = module.residents();
        List<String> back = new ArrayList<>();
        List<String> others = new ArrayList<>();
        for (MindStore.Lost one : lost) {
            String who = Objects.requireNonNullElse(residents.nameOf(one.id()), "?");
            if (residents.stands(one.id())) {
                // Nach einem Absturz lebt er schon wieder, dann gäbe es ihn zweimal
                module.store().recall(one.id());
            } else if (name.isEmpty() ? !one.tried() : !who.equalsIgnoreCase(name)) {
                others.add(who);
            } else if (Bukkit.getEntityFactory().createEntitySnapshot(one.snapshot()).createEntity(spot.getWorld()) instanceof Villager villager) {
                // Der Schnappschuss stammt vom Moment des Todes
                villager.setHealth(20);
                if (villager.spawnAt(spot)) {
                    module.store().recall(one.id());
                    back.add(who);
                }
            }
        }
        say(sender, back.isEmpty() ? name.isEmpty() ? "Beim Ausprobieren ist niemand verloren gegangen." : "Niemand mit diesem Namen fehlt."
            : "Zurückgeholt mit allen Erinnerungen: " + String.join(", ", back) + ".");
        if (!others.isEmpty()) {
            line(sender, "Fehlen noch", String.join(", ", others) + ". Einzeln: /bewohner holen <Name>");
        }
    }

    private Optional<Resident> find(String key) {
        return module.residents().living().stream().filter(resident -> resident.mind().key().equalsIgnoreCase(key)
            || resident.mind().name().equalsIgnoreCase(key)).findFirst();
    }

    // ---------------------------------------------------------------- Ausgabe

    private static void title(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.GOLD));
    }

    private static void line(CommandSender sender, String name, String text) {
        sender.sendMessage(Component.text(name + ": ", NamedTextColor.GRAY).append(Component.text(text, NamedTextColor.WHITE)));
    }

    private static void say(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.GREEN));
    }

    private static void problem(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.RED));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        Stream<String> options = Stream.empty();
        if (args.length == 2 && args[0].equalsIgnoreCase("ki")) {
            options = Stream.of("an", "aus");
        } else if (!sender.hasPermission(PERMISSION)) {
            options = args.length == 1 ? Stream.of("ki") : options;
        } else if (args.length == 1) {
            options = Stream.of("info", "liste", "an", "aus", "tu", "holen", "zeit", "steckbrief", "auftrag", "leitung", "beispiel", "beenden",
                "marke", "sag", "ki");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("beispiel")) {
            options = Arrays.stream(Sample.values()).map(Sample::word);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("beenden")) {
            options = Stream.concat(module.desk().ids().stream(), module.leads().ids().stream());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("tu")) {
            options = Deeds.ALL.stream().filter(deed -> !deed.shared()).map(deed -> deed.id());
        } else if (module.residents() != null && (args.length == 2 && List.of("info", "steckbrief", "sag").contains(args[0].toLowerCase(Locale.ROOT))
            || args.length == 3 && args[0].equalsIgnoreCase("tu"))) {
            options = module.residents().living().stream().map(resident -> resident.mind().key());
        }
        String start = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(option -> option.toLowerCase(Locale.ROOT).startsWith(start)).toList();
    }
}
