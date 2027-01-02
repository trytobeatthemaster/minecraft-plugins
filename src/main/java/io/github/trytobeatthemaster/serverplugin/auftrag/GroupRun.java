package io.github.trytobeatthemaster.serverplugin.auftrag;

import io.github.trytobeatthemaster.serverplugin.auftrag.GroupAssignment.Part;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/** Verteilt einen Gruppenauftrag, sorgt für Ersatz und merkt, wann alle fertig sind. */
public final class GroupRun {

    private static final class Member {
        final Part part;
        final Set<String> tried = new HashSet<>();
        Performer performer;
        /** So viele Schritte hatten die Vorgänger schon hinter sich. */
        int offset;
        int hire;

        Member(Part part) {
            this.part = part;
        }
    }

    private final GroupAssignment group;
    private final Function<String, Performer> find;
    private final Consumer<Report> reports;
    private final Crew crew = new Crew();
    private final Map<String, Member> active = new HashMap<>();
    private boolean started;
    /** Wenigstens eine Rolle hat ihren Teil geschafft. */
    private boolean achieved;
    private boolean closed;

    /**
     * @param find    Figur zur Kennung oder null, meist {@link Troupes#find}
     * @param reports Rückmeldungen aller Mitglieder, zuletzt genau eine mit leerer Kennung für die Gruppe
     */
    public GroupRun(GroupAssignment group, Function<String, Performer> find, Consumer<Report> reports) {
        this.group = group;
        this.find = find;
        this.reports = reports;
        for (Part part : group.parts()) {
            for (Step step : part.steps()) {
                if (step.action() instanceof Action.Mark(String name)) {
                    crew.expect(part.role(), name);
                }
            }
        }
    }

    /** @return null, wenn alle nötigen Rollen besetzt sind. Sonst läuft nichts, und es kommt auch keine Rückmeldung */
    public Refusal start() {
        return start(false);
    }

    /** Erst die ganze Besetzung prüfen, bevor schon der erste Wechsel eine nötige Rolle frei macht. */
    public Refusal startReplacing(GroupRun previous) {
        if (previous != null && !previous.closed()) {
            Refusal refusal = new GroupRun(group, find, reports).start(true);
            if (refusal != null) {
                return refusal;
            }
            // Wer nicht wieder mitkommt, darf den Heimweg antreten.
            previous.cancel(Reason.CANCELLED);
        }
        return start();
    }

    private Refusal start(boolean check) {
        for (Part part : group.parts()) {
            Member member = new Member(part);
            List<String> refusals = new ArrayList<>();
            if (hire(member, refusals, check)) {
                active.put(part.role(), member);
            } else if (part.required()) {
                closed = true;
                if (!check) {
                    release(Reason.CANCELLED);
                }
                return new Refusal(Reason.UNABLE, "Niemand übernimmt die Rolle " + part.role() + ". "
                    + (refusals.isEmpty() ? "Es ist keine Figur dafür genannt." : String.join(". ", refusals) + "."));
            }
        }
        if (active.isEmpty()) {
            closed = true;
            return new Refusal(Reason.UNABLE, "Niemand übernimmt eine Rolle.");
        }
        started = true;
        return null;
    }

    /** Siehe {@link Crew#signal}. */
    public void signal(String name) {
        crew.signal(name);
    }

    public void cancel(Reason reason) {
        finish(Report.Kind.FAILED, reason);
    }

    public boolean closed() {
        return closed;
    }

    /** Wer gerade welche Rolle hat, nach Rolle. */
    public Map<String, String> cast() {
        Map<String, String> cast = new HashMap<>();
        active.forEach((role, member) -> cast.put(role, member.performer.brief().id()));
        return cast;
    }

    private boolean hire(Member member, List<String> refusals, boolean check) {
        for (String id : member.part.candidates()) {
            if (!member.tried.add(id)) {
                continue;
            }
            Performer performer = find.apply(id);
            if (performer == null) {
                refusals.add(id + " ist nicht da");
                continue;
            }
            Target.Being figure = performer.brief().target();
            if (crew.has(figure)) {
                refusals.add(id + " hat schon eine Rolle");
                continue;
            }
            List<Step> steps = member.part.steps();
            Assignment assignment = new Assignment(group.id(), group.by(), group.purpose(), group.rank(),
                member.part.role(), group.probe(), group.seconds(), steps.subList(member.offset, steps.size()));
            int hire = ++member.hire;
            Refusal refusal = check ? performer.check(assignment) : performer.accept(assignment, crew, report -> {
                // Späte Meldungen eines Vorgängers gehen niemanden mehr etwas an
                if (member.hire == hire) {
                    receive(member, report);
                }
            });
            if (refusal == null) {
                member.performer = performer;
                crew.cast(member.part.role(), figure);
                return true;
            }
            refusals.add(id + " " + refusal.text());
        }
        return false;
    }

    private void receive(Member member, Report report) {
        if (closed || !started) {
            return;
        }
        Report shifted = new Report(group.id(), report.figure(), report.role(), report.kind(),
            report.step() + member.offset, report.reason(), report.text());
        if (!report.last()) {
            reports.accept(shifted);
            return;
        }
        String role = member.part.role();
        if (report.kind() == Report.Kind.DONE) {
            achieved = true;
            active.remove(role);
            reports.accept(shifted);
        } else if (report.reason().dropsOut()) {
            crew.drop(role);
            member.offset += report.step() - 1;
            boolean replaced = hire(member, new ArrayList<>(), false);
            if (!replaced) {
                active.remove(role);
            }
            reports.accept(new Report(group.id(), report.figure(), role, Report.Kind.RECAST, shifted.step(),
                report.reason(), replaced ? member.performer.brief().id() : ""));
            if (!replaced && member.part.required()) {
                finish(Report.Kind.FAILED, report.reason());
            }
        } else {
            active.remove(role);
            crew.drop(role);
            reports.accept(shifted);
            if (member.part.required()) {
                finish(Report.Kind.FAILED, report.reason());
            }
        }
        if (active.isEmpty()) {
            finish(achieved ? Report.Kind.DONE : Report.Kind.FAILED, achieved ? null : report.reason());
        }
    }

    private void finish(Report.Kind kind, Reason reason) {
        if (closed || !started) {
            return;
        }
        closed = true;
        release(reason);
        reports.accept(new Report(group.id(), "", "", kind, 1, reason, ""));
    }

    private void release(Reason reason) {
        List.copyOf(active.values()).forEach(member -> member.performer.cancel(group.id(), reason));
        active.clear();
    }
}
