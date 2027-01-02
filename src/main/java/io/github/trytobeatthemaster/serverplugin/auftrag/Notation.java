package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Kurze Schreibweise für Schritte, eine Zeile je Schritt:
 *
 * <pre>
 * geh tor eilig
 * warte | bis nah spieler 6 | höchstens 90 | sonst weiter
 * sag zu Tom: Da bist du ja!
 * </pre>
 *
 * <p>Fehler nennen den Schritt, das Problem und was stattdessen ginge.
 */
public final class Notation {

    public static final String CONDITIONS = "nah <wer> <blöcke>, nah <wer> an <ziel> <blöcke>, angesprochen, verletzt <prozent>, "
        + "nacht, marke <name>, alle <marke>, nicht <bedingung>, verbunden mit \"und\" oder \"oder\"";
    public static final String TARGETS = "Namen von Bewohnern und Spielern, x,y,z, ich, spieler, zuhause, rolle:<name>";

    private static final Pattern SAY_TO = Pattern.compile("zu (\\S+?): *(.+)", Pattern.CASE_INSENSITIVE);
    private static final int GUARD_RADIUS = 8;
    private static final int SEARCH_RADIUS = 10;

    private final Function<String, Target> names;
    private final Set<String> roles;
    private final Target player;

    /**
     * @param names Orte, Spieler und Figuren nach Namen, auch Koordinaten. null für Unbekanntes
     * @param roles Rollen der Gruppe, leer bei einem einzelnen Auftrag
     */
    public Notation(Function<String, Target> names, Set<String> roles) {
        this(names, roles, Target.PLAYER);
    }

    public Notation(Function<String, Target> names, Set<String> roles, Target player) {
        this.player = player;
        this.names = names;
        this.roles = roles.stream().map(role -> role.strip().toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
    }

    /** @throws IllegalArgumentException mit einem fertigen Satz für den Auftraggeber */
    public List<Step> steps(List<String> lines) {
        List<Step> steps = new ArrayList<>();
        for (String line : lines) {
            try {
                steps.add(step(line));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Schritt " + (steps.size() + 1) + " (\"" + line.strip() + "\"): "
                    + e.getMessage());
            }
        }
        return steps;
    }

    private Step step(String line) {
        String[] parts = line.split("\\|", -1);
        Action action = action(parts[0].strip());
        Condition until = null;
        String seconds = null;
        Step.Otherwise otherwise = null;
        for (int i = 1; i < parts.length; i++) {
            String[] words = parts[i].strip().split("\\s+", 2);
            String rest = words.length > 1 ? words[1] : "";
            switch (words[0].toLowerCase(Locale.ROOT)) {
                case "bis" -> until = condition(rest);
                case "höchstens" -> seconds = rest;
                case "sonst" -> otherwise = switch (rest.toLowerCase(Locale.ROOT)) {
                    case "weiter" -> Step.Otherwise.GO_ON;
                    case "ende" -> Step.Otherwise.GIVE_UP;
                    default -> throw new IllegalArgumentException("Nach \"sonst\" kommt \"weiter\" oder \"ende\".");
                };
                default -> throw new IllegalArgumentException("Nach | kommt \"bis <bedingung>\", \"höchstens <sekunden>\" "
                    + "oder \"sonst weiter\" oder \"sonst ende\".");
            }
        }
        Step standard = Step.until(action, until);
        return new Step(action, until, seconds == null ? standard.seconds() : number(seconds),
            otherwise == null ? standard.otherwise() : otherwise);
    }

    private Action action(String text) {
        String[] split = text.split("\\s+", 2);
        String verb = split[0].toLowerCase(Locale.ROOT);
        Skill skill = Arrays.stream(Skill.values()).filter(candidate -> candidate.word().equals(verb)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("\"" + split[0] + "\" gibt es nicht. Möglich sind: "
                + Arrays.stream(Skill.values()).map(Skill::usage).collect(Collectors.joining(", ")) + "."));
        String rest = split.length > 1 ? split[1] : "";
        if (skill == Skill.SAY) {
            Matcher to = SAY_TO.matcher(rest);
            return to.matches() ? new Action.Say(to.group(2), target(to.group(1))) : new Action.Say(rest, null);
        }
        Words words = new Words(rest, "So geht es: " + skill.usage() + ".");
        Action action = switch (skill) {
            case GO -> new Action.Go(target(words.next()), pace(words));
            case FOLLOW -> new Action.Follow(target(words.next()));
            case LEAD -> {
                Target whom = target(words.next());
                words.expect("nach");
                yield new Action.Lead(whom, target(words.next()));
            }
            case GUARD -> new Action.Guard(target(words.next()), words.hasNext() ? number(words.next()) : GUARD_RADIUS);
            case STAY -> new Action.Stay();
            case SHOW -> {
                String item = words.next();
                yield new Action.Show(item.equalsIgnoreCase("nichts") ? "" : item.toLowerCase(Locale.ROOT));
            }
            case GESTURE -> new Action.Gesticulate(gesture(words.next()));
            case LOOK -> new Action.Look(target(words.next()));
            case SEARCH -> new Action.Search(target(words.next()), words.hasNext() ? number(words.next()) : SEARCH_RADIUS);
            case HIDE -> new Action.Hide(target(words.next()));
            case FLEE -> new Action.Flee(target(words.next()));
            case GATHER -> new Action.Gather(target(words.next()));
            case ATTACK -> new Action.Attack(target(words.next()));
            case COLLECT -> {
                String what = words.next().toLowerCase(Locale.ROOT);
                int amount = number(words.next());
                Target around = Target.SELF;
                if (words.hasNext()) {
                    words.expect("bei");
                    around = target(words.next());
                }
                yield new Action.Collect(what, amount, around);
            }
            case BRING -> {
                String what = words.next().toLowerCase(Locale.ROOT);
                int amount = number(words.next());
                words.expect("nach");
                yield new Action.Bring(what, amount, target(words.next()));
            }
            case BUILD -> new Action.Build(words.next());
            case MARK -> new Action.Mark(words.next().toLowerCase(Locale.ROOT));
            case SAY -> throw new IllegalStateException();
        };
        words.end();
        return action;
    }

    private static Action.Pace pace(Words words) {
        if (!words.hasNext()) {
            return Action.Pace.NORMAL;
        }
        return switch (words.next().toLowerCase(Locale.ROOT)) {
            case "langsam" -> Action.Pace.SLOW;
            case "eilig" -> Action.Pace.FAST;
            default -> throw words.wrong();
        };
    }

    private static Action.Gesture gesture(String word) {
        return Arrays.stream(Action.Gesture.values()).filter(gesture -> gesture.word().equalsIgnoreCase(word)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Die Geste \"" + word + "\" gibt es nicht. Möglich sind: "
                + Arrays.stream(Action.Gesture.values()).map(Action.Gesture::word).collect(Collectors.joining(", ")) + "."));
    }

    private Condition condition(String text) {
        boolean and = text.contains(" und ");
        if (and && text.contains(" oder ")) {
            throw new IllegalArgumentException("Entweder \"und\" oder \"oder\", nicht beides in einer Bedingung.");
        }
        List<Condition> parts = Arrays.stream(text.split(" und | oder ")).map(this::single).toList();
        return parts.size() == 1 ? parts.getFirst() : and ? new Condition.All(parts) : new Condition.Any(parts);
    }

    private Condition single(String text) {
        Words words = new Words(text, "Bedingungen sind: " + CONDITIONS + ".");
        String kind = words.next().toLowerCase(Locale.ROOT);
        if (kind.equals("nicht")) {
            return new Condition.Not(single(words.rest()));
        }
        Condition condition = switch (kind) {
            case "nah" -> {
                Target who = target(words.next());
                String next = words.next();
                Target to = Target.SELF;
                if (next.equalsIgnoreCase("an")) {
                    to = target(words.next());
                    next = words.next();
                }
                yield new Condition.Near(who, to, number(next));
            }
            case "angesprochen" -> new Condition.Addressed();
            case "verletzt" -> new Condition.Hurt(number(words.next()) / 100.0);
            case "nacht" -> new Condition.Night();
            case "marke" -> new Condition.Marked(words.next().toLowerCase(Locale.ROOT));
            case "alle" -> new Condition.Everyone(words.next().toLowerCase(Locale.ROOT));
            default -> throw words.wrong();
        };
        words.end();
        return condition;
    }

    private Target target(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.startsWith("rolle:")) {
            String role = lower.substring("rolle:".length());
            if (!roles.contains(role)) {
                throw new IllegalArgumentException("Die Rolle \"" + role + "\" gibt es nicht. "
                    + (roles.isEmpty() ? "Rollen hat nur ein Auftrag für eine Gruppe."
                    : "Möglich sind: " + roles.stream().sorted().collect(Collectors.joining(", ")) + "."));
            }
            return new Target.InRole(role);
        }
        Target target = switch (lower) {
            case "ich" -> Target.SELF;
            case "spieler" -> player;
            case "zuhause" -> Target.HOME;
            default -> names.apply(name);
        };
        if (target == null) {
            throw new IllegalArgumentException("Das Ziel \"" + name + "\" kenne ich nicht. Möglich sind: " + TARGETS + ".");
        }
        return target;
    }

    private static int number(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("\"" + text + "\" ist keine ganze Zahl.");
        }
    }

    /** Die Wörter einer Angabe der Reihe nach. */
    private static final class Words {
        private final List<String> words;
        private final String help;
        private int position;

        Words(String text, String help) {
            this.words = text.isBlank() ? List.of() : List.of(text.strip().split("\\s+"));
            this.help = help;
        }

        boolean hasNext() {
            return position < words.size();
        }

        String next() {
            if (!hasNext()) {
                throw new IllegalArgumentException("Da fehlt etwas. " + help);
            }
            return words.get(position++);
        }

        String rest() {
            return String.join(" ", words.subList(position, words.size()));
        }

        void expect(String word) {
            if (!next().equalsIgnoreCase(word)) {
                throw wrong();
            }
        }

        void end() {
            if (hasNext()) {
                position++;
                throw wrong();
            }
        }

        IllegalArgumentException wrong() {
            return new IllegalArgumentException("\"" + words.get(position - 1) + "\" passt hier nicht. " + help);
        }
    }
}
