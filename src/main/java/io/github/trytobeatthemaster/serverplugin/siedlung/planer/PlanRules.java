package io.github.trytobeatthemaster.serverplugin.siedlung.planer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.Strictness;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.DraftCheck;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts.Note;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts.Plan;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.LayoutCheck;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Schema;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownDraft;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Intent;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Work;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Dieselbe Prüfung für Modell und Spielleitung. Eine Antwort ist nie ein fertiger Plan. */
public final class PlanRules {
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static final Schema RESPONSE = new Schema("planer");

    public record Result(Plan next, String status, String encoded) {
        public static Result unchanged(String status) {
            return new Result(null, status, null);
        }
    }

    private record Step(String aktion, String id, String bau, String wo, String etappe) {
        boolean empty() {
            return bau.isEmpty() && wo.isEmpty() && etappe.isEmpty();
        }
    }

    private final Situation town;
    private final String reason;
    private final JsonArray fresh = new JsonArray();
    private final JsonArray changed = new JsonArray();
    private final JsonArray cut = new JsonArray();
    private final List<Note> notes = new ArrayList<>();
    private final Set<String> seen = new HashSet<>();
    private final Predicate<Goal> room;
    private int skipped;

    private PlanRules(Situation town, String reason) {
        this.town = town;
        this.reason = reason;
        room = town.land().trial();
    }

    public static JsonObject schema() {
        return RESPONSE.json();
    }

    public static Result evaluate(Situation town, String response, boolean complete) {
        if (!complete) {
            return Result.unchanged("Antwort abgeschnitten oder verweigert.");
        }
        try {
            if (response.length() > 16_000) {
                return Result.unchanged("Antwort zu lang.");
            }
            JsonObject answer = JSON.fromJson(response, JsonObject.class);
            if (answer == null || !RESPONSE.errors(answer).isEmpty()) {
                return Result.unchanged("Antwort passt nicht zum Schema.");
            }
            String reason = answer.get("grund").getAsString();
            if (!DraftCheck.sentence(reason, town.players()) || reason.matches("(?iu).*\\b(KI|Sonnet|Claude|Modell|JSON)\\b.*")
                || reason.contains(" - ")) {
                return Result.unchanged("Grund für den Aushang unzulässig.");
            }
            JsonArray steps = answer.getAsJsonArray("schritte");
            if (steps.size() > 2 || answer.get("aenderung").getAsBoolean() == steps.isEmpty()) {
                return Result.unchanged("Höchstens zwei Änderungen, passend zur Angabe.");
            }
            if (steps.isEmpty()) {
                return Result.unchanged("Unverändert. " + reason);
            }
            PlanRules rules = new PlanRules(town, reason);
            for (var item : steps) {
                String problem = rules.add(JSON.fromJson(item, Step.class));
                if (problem != null) {
                    return Result.unchanged(problem);
                }
            }
            return rules.check();
        } catch (RuntimeException e) {
            return Result.unchanged("Antwort oder Entwurf nicht lesbar.");
        }
    }

    private String add(Step step) {
        if (!step.id.matches("[a-z][a-z0-9_]{1,39}") || !seen.add(step.id)
            || town.players().contains(step.id)) {
            return "Doppelte oder unzulässige Kennung.";
        }
        boolean add = step.aktion.equals("neu");
        Intent old = town.open().stream().filter(one -> one.id().equals(step.id)).findFirst().orElse(null);
        if (!add && old == null || town.begun().contains(step.id) || town.dropped().contains(step.id)
            || add && town.plan().town().plan().intents().stream().anyMatch(one -> one.id().equals(step.id))) {
            return "Vorhaben schon begonnen, erledigt oder Kennung unpassend.";
        }
        if (old != null && old.weight() == Intent.Weight.KERN && !step.aktion.equals("vorziehen")) {
            return "Kernvorhaben dürfen nur vorgezogen werden.";
        }
        String id = step.bau.isEmpty() && old != null ? old.work() : step.bau;
        Work work = town.catalog().find(id).filter(town::allowed).orElse(null);
        if (work == null || old != null && town.catalog().find(old.work()).filter(town::allowed).isEmpty()) {
            return "Bau unbekannt oder geschützt.";
        }
        String noun = work.noun().accusative();
        JsonObject patch = new JsonObject();
        patch.addProperty("id", step.id);
        switch (step.aktion) {
            case "streichen" -> {
                if (!step.empty()) {
                    return "Beim Streichen genügt die Kennung.";
                }
                cut.add(step.id);
                note("Wir lassen " + noun + " weg.");
            }
            case "vorziehen" -> {
                if (!step.empty() || old.phase() <= 1) {
                    return "Vorziehen geht nur um eine Etappe.";
                }
                patch.addProperty("etappe", TownDraft.PHASES.get(old.phase() - 1));
                changed.add(patch);
                note("Wir bauen " + noun + " früher.");
            }
            default -> {
                if (step.empty() || add && (step.wo.isEmpty() || step.etappe.isEmpty())) {
                    return "Unvollständiges Vorhaben.";
                }
                if (!step.wo.isEmpty()) {
                    if (town.plan().sheet() == null || !step.wo.matches("[a-z][a-z0-9_]{0,63}") || town.players().contains(step.wo)) {
                        return "Ort nicht prüfbar.";
                    }
                    JsonArray where = new JsonArray();
                    where.add(step.wo);
                    patch.add("wo", where);
                }
                if (!step.etappe.isEmpty()) {
                    patch.addProperty("etappe", step.etappe);
                }
                if (!step.bau.isEmpty()) {
                    patch.addProperty("bau", step.bau);
                }
                patch.addProperty("warum", reason);
                if (add) {
                    Intent intent = new Intent(step.id, TownDraft.PHASES.indexOf(step.etappe), id, 1, "", List.of(step.wo),
                        List.of(), Intent.Weight.GUT, Intent.When.IMMER, reason);
                    if (!town.sites().fits(intent, -seen.size(), room)) {
                        skipped++;
                        return null;
                    }
                    patch.addProperty("art", "neubau");
                    fresh.add(patch);
                    note("Wir planen " + work.noun().a() + ".");
                } else {
                    int phase = step.etappe.isEmpty() ? old.phase() : TownDraft.PHASES.indexOf(step.etappe);
                    if (!old.work().equals(id)) {
                        note("Wir ersetzen " + town.catalog().find(old.work()).orElseThrow().noun().accusative() + " durch " + work.noun().a() + ".");
                    } else if (!step.wo.isEmpty() && !old.where().equals(List.of(step.wo)) && !old.raises().equals(step.wo)) {
                        note("Wir planen " + noun + " an einem anderen Ort.");
                    } else if (phase != old.phase()) {
                        note("Wir bauen " + noun + (phase < old.phase() ? " früher." : " später."));
                    } else {
                        return "Das steht bereits so im Plan.";
                    }
                    changed.add(patch);
                }
            }
        }
        return null;
    }

    private void note(String what) {
        notes.add(new Note(town.day(), what, reason));
    }

    private Result check() {
        Plan plan = town.plan();
        long recent = plan.history().cuts().stream().filter(day -> day > town.day() - 7).count();
        if (!cut.isEmpty() && 4 * (recent + cut.size()) > town.open().size()) {
            return Result.unchanged("Streichgrenze für sieben Dorftage erreicht.");
        }
        if (notes.isEmpty()) {
            return Result.unchanged("Kein freier Bauplatz.");
        }
        JsonObject draft = plan.draft();
        JsonObject amendment = new JsonObject();
        amendment.addProperty("format", 2);
        amendment.add("ort", draft.get("ort"));
        amendment.add("stand", draft.get("stand"));
        amendment.addProperty("zu_fassung", plan.base());
        amendment.addProperty("grund", reason);
        amendment.add("neu", fresh);
        amendment.add("aendern", changed);
        amendment.add("streichen", cut);
        var setting = new DraftCheck.Setting(plan.sheet(), town.catalog(), town.begun(), town.players());
        var report = DraftCheck.amend(draft, amendment, setting);
        if (!report.accepted()) {
            return Result.unchanged(report.lines().getFirst());
        }
        if (report.findings().stream().anyMatch(finding -> finding.text().startsWith("Text gestrichen"))) {
            return Result.unchanged("Unzulässiger Ortstext.");
        }
        Plan next = plan.amended(report.draft(), plan.history().added(town.day(), notes, cut.size()));
        var findings = LayoutCheck.check(next.layout(), next.town().plan(), town.catalog());
        if (!LayoutCheck.accepts(findings)) {
            return Result.unchanged(new DraftCheck.Report(null, findings).lines().getFirst());
        }
        String status = notes.stream().map(Note::what).collect(Collectors.joining(" ")) + " " + reason
            + (skipped == 0 ? "" : " Ein Neubau entfällt wegen Platzmangel.");
        return new Result(next, status, Drafts.encoded(next));
    }
}
