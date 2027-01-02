package io.github.trytobeatthemaster.serverplugin.bewohner.leitung;

import io.github.trytobeatthemaster.serverplugin.auftrag.GroupAssignment.Part;
import io.github.trytobeatthemaster.serverplugin.auftrag.GroupRun;
import io.github.trytobeatthemaster.serverplugin.auftrag.Performer;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.auftrag.Refusal;
import io.github.trytobeatthemaster.serverplugin.auftrag.Report;
import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Masks;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Nur im Haupt-Thread. Der Hintergrund bekommt einen Text und liefert genau eine Antwort. */
public final class Leads {
    static final int ROUNDS = 5;
    static final int SECONDS = 20 * 60;
    private static final long PAUSE = 10_000;
    private static final String NOBODY = "Hier ist weit und breit kein Bewohner.";

    public interface Game {
        Masks masks(UUID player);
        Outlook look(UUID player, Masks masks);
        Performer find(String id);
        boolean item(String name);
        void tell(UUID player, String sentence);
    }

    public interface Model {
        String problem();
        CompletableFuture<Answer> ask(String text);
    }

    public record Answer(String json, String problem, double cost) {
    }

    public record Round(int number, String status, String sentence, Map<String, String> roles, List<String> reports) {
    }

    public record Summary(String id, String status, List<Round> rounds) {
        public String line() {
            String roles = rounds.reversed().stream().map(Round::roles).filter(cast -> !cast.isEmpty()).findFirst()
                .map(cast -> cast.entrySet().stream().map(e -> e.getKey() + " ist " + e.getValue())
                    .collect(Collectors.joining(", ", ", ", ""))).orElse("");
            return id + ", Runde " + rounds.size() + ", " + status + roles;
        }
    }

    private final Game game;
    private final Model model;
    private final LongSupplier time;
    private final Consumer<String> log;
    private final Map<String, Lead> running = new LinkedHashMap<>();
    private final List<Summary> past = new ArrayList<>();
    private int lastId;

    public Leads(Game game, Model model, LongSupplier time, Consumer<String> log) {
        this.game = game;
        this.model = model;
        this.time = time;
        this.log = log;
    }

    public String start(UUID player, String goal) {
        if (goal.isBlank() || goal.length() > 300) {
            throw new IllegalArgumentException("Das Ziel braucht 1 bis 300 Zeichen.");
        }
        String problem = model.problem();
        if (problem != null) {
            throw new IllegalArgumentException(problem);
        }
        if (running.values().stream().anyMatch(lead -> lead.player.equals(player))) {
            throw new IllegalArgumentException("Für dich läuft schon eine Leitung.");
        }
        if (running.size() >= 2) {
            throw new IllegalArgumentException("Es laufen schon zwei Leitungen.");
        }
        Masks masks = game.masks(player);
        Outlook view = game.look(player, masks);
        if (view.deserted()) {
            throw new IllegalArgumentException(NOBODY);
        }
        Lead lead = new Lead("l" + ++lastId, player, Outlook.hide(goal, masks));
        lead.begin(masks, view);
        running.put(lead.id, lead);
        return lead.id;
    }

    public List<String> ids() {
        return List.copyOf(running.keySet());
    }

    public String list() {
        return running.isEmpty() ? "Gerade läuft keine Leitung." : running.values().stream()
            .map(lead -> lead.summary().line()).collect(Collectors.joining(" | "));
    }

    public List<Summary> runs() {
        return Stream.concat(running.values().stream().map(Lead::summary), past.stream()).toList();
    }

    public void tick() {
        for (Lead lead : List.copyOf(running.values())) {
            lead.tick(time.getAsLong());
        }
    }

    public boolean cancel(String id) {
        if (id != null && !running.containsKey(id)) {
            return false;
        }
        List.copyOf(running.values()).stream().filter(lead -> id == null || lead.id.equals(id))
            .forEach(lead -> lead.end("abgebrochen", ""));
        return true;
    }

    public void quit(UUID player) {
        List.copyOf(running.values()).stream().filter(lead -> lead.player.equals(player))
            .forEach(lead -> lead.end("Spieler fort", ""));
    }

    private final class Lead {
        final String id;
        final UUID player;
        final String goal;
        final long until = time.getAsLong() + SECONDS * 1000L;
        final List<Round> rounds = new ArrayList<>();
        final Set<String> used = new HashSet<>();
        GroupRun group;
        CompletableFuture<Answer> pending;
        Outlook view;
        long earliest;
        String trigger = "";
        boolean retry;
        double cost;
        String state;

        Lead(String id, UUID player, String goal) {
            this.id = id;
            this.player = player;
            this.goal = goal;
        }

        Summary summary() {
            return new Summary(id, state, rounds.stream().map(r -> new Round(r.number(), r.status(), r.sentence(),
                Map.copyOf(r.roles()), List.copyOf(r.reports()))).toList());
        }

        void begin(Masks masks, Outlook now) {
            retry = false;
            cost = 0;
            rounds.add(new Round(rounds.size() + 1, "angefragt", "", Map.of(), List.of()));
            view = now;
            ask(masks, "");
        }

        void ask(Masks masks, String error) {
            state = retry ? "Korrektur" : "angefragt";
            StringBuilder before = new StringBuilder();
            for (Round r : rounds.subList(0, rounds.size() - 1)) {
                before.append("Runde ").append(r.number()).append(" ").append(r.roles()).append(" ").append(r.sentence()).append("\n");
                int count = r.number() == rounds.size() - 1 ? 12 : 2;
                r.reports().stream().skip(Math.max(0, r.reports().size() - count)).forEach(line -> before.append(line).append("\n"));
            }
            if (!trigger.isEmpty()) {
                before.append("Schon eingesetzt: ").append(String.join(", ", used)).append("\nAnlass: ").append(trigger).append("\n");
            }
            pending = model.ask(view.question(goal, rounds.size(), before.toString(), error, masks))
                .exceptionally(failure -> new Answer(null, "Die Anfrage ist fehlgeschlagen.", 0));
        }

        void tick(long time) {
            if (time >= until) {
                end("Zeit abgelaufen", "Die zwanzig Minuten sind um.");
            } else if (pending != null) {
                if (pending.isDone()) {
                    Answer answer = pending.join();
                    pending = null;
                    receive(answer, time);
                }
            } else if (!trigger.isEmpty()) {
                if (rounds.size() >= ROUNDS) {
                    end("Rundengrenze", "Nach fünf Runden ist Schluss.");
                } else if (time >= earliest) {
                    String problem = model.problem();
                    Masks masks = game.masks(player);
                    Outlook now = problem == null ? game.look(player, masks) : null;
                    if (now != null && now.deserted()) {
                        problem = NOBODY;
                    }
                    if (problem == null) {
                        begin(masks, now);
                    } else {
                        end("angehalten", problem);
                    }
                }
            }
        }

        void receive(Answer answer, long now) {
            cost += answer.cost();
            if (answer.problem() != null) {
                end("Anfrage fehlgeschlagen", answer.problem());
                return;
            }
            Direction plan;
            List<String> reports = new ArrayList<>();
            Map<String, String> roles = new LinkedHashMap<>();
            try {
                plan = Direction.check(answer.json(), view, game::item, player, id, rounds.size(), used);
                if (plan.group() != null) {
                    group = start(plan, roles, reports);
                    roles.putAll(group.cast());
                    used.addAll(roles.values());
                }
            } catch (IllegalArgumentException e) {
                String problem = model.problem();
                if (!retry && problem == null) {
                    retry = true;
                    ask(game.masks(player), e.getMessage());
                } else {
                    end("verworfen", problem != null ? problem : "Auch der zweite Vorschlag war nicht brauchbar.");
                }
                return;
            }
            trigger = "";
            earliest = now + PAUSE;
            state = plan.status();
            rounds.set(rounds.size() - 1, new Round(rounds.size(), state, plan.sentence(), roles, reports));
            record(state, cost);
            if (plan.group() == null) {
                String fallback = state.equals("fertig") ? "Geschafft." : "Wir geben auf.";
                end(state, plan.sentence().isEmpty() ? fallback : plan.sentence());
            } else if (!plan.sentence().isEmpty()) {
                game.tell(player, plan.sentence());
            }
        }

        GroupRun start(Direction plan, Map<String, String> roles, List<String> reports) {
            Set<String> required = plan.group().parts().stream().filter(Part::required).map(Part::role).collect(Collectors.toSet());
            GroupRun next = new GroupRun(plan.group(), game::find, report -> {
                reports.add(report.sentence());
                if (report.kind() == Report.Kind.RECAST && !report.text().isEmpty()) {
                    roles.put(report.role(), report.text());
                    used.add(report.text());
                }
                if (report.kind() == Report.Kind.MARK && plan.ask().contains(report.text())
                    || report.kind() == Report.Kind.RECAST && required.contains(report.role())
                    || report.last() && report.figure().isEmpty() && trigger.isEmpty()) {
                    trigger = report.sentence();
                }
            });
            Refusal refusal = next.startReplacing(group);
            if (refusal != null) {
                throw new IllegalArgumentException(refusal.text());
            }
            return next;
        }

        void record(String result, double dollars) {
            log.accept("Leitung " + id + ", Runde " + rounds.size() + ", " + result + ", " + dollars + " US-Dollar");
        }

        void end(String result, String message) {
            running.remove(id);
            state = result;
            if (group != null) {
                group.cancel(Reason.CANCELLED);
            }
            if (rounds.getLast().status().equals("angefragt")) {
                rounds.set(rounds.size() - 1, new Round(rounds.size(), result, "", Map.of(), List.of()));
                // Späte Antworten zählen nur noch für die Abrechnung.
                if (pending == null) {
                    record(result, cost);
                } else {
                    pending.thenAccept(answer -> record(result, cost + answer.cost()));
                }
            }
            past.addFirst(summary());
            if (past.size() > 5) {
                past.removeLast();
            }
            if (!message.isEmpty()) {
                game.tell(player, message);
            }
        }
    }
}
