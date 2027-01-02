package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** Figur für Tests. Eine Handlung ist fertig, sobald ihr Können in done steht. */
final class Puppet implements Performer, Body {

    final String id;
    final UUID entity = UUID.randomUUID();
    final Agenda agenda;
    final Map<Skill, Status> outcome = new HashMap<>();
    final List<String> played = new ArrayList<>();
    Set<Skill> skills = Set.of(Skill.values());
    double playerDistance = 100;
    int running;
    long now;

    Puppet(String id) {
        this.id = id;
        agenda = new Agenda(id, this);
    }

    Puppet done(Skill... skills) {
        for (Skill skill : skills) {
            outcome.put(skill, Status.DONE);
        }
        return this;
    }

    /** Lässt so viele Sekunden vergehen. */
    void run(int seconds, Reason hold) {
        for (int i = 0; i <= seconds; i++) {
            agenda.tick(now, hold);
            now += i < seconds ? 1000 : 0;
        }
    }

    @Override
    public Sheet sheet() {
        return new Sheet(id, entity, id, "Test", "ruhig", "nichts", new Spot("welt", 0, 0, 0), skills, List.of(), false);
    }

    @Override
    public Refusal say(String text, Target.Being to, Rank rank) {
        return null;
    }

    @Override
    public Refusal check(Assignment assignment) {
        return agenda.check(assignment, skills);
    }

    @Override
    public Refusal accept(Assignment assignment, Crew crew, Consumer<Report> reports) {
        return agenda.accept(assignment, skills, crew, reports);
    }

    @Override
    public void cancel(String assignment, Reason reason) {
        agenda.cancel(assignment, reason);
    }

    @Override
    public Act begin(Action action, Assignment assignment) {
        running++;
        played.add(action instanceof Action.Follow(Target whom) ? "folge " + whom.label() : action.skill().word());
        return new Act() {
            @Override
            public Status tick() {
                return outcome.getOrDefault(action.skill(), Status.RUNNING);
            }

            @Override
            public void stop() {
                running--;
            }
        };
    }

    @Override
    public OptionalDouble distance(Target from, Target to) {
        return OptionalDouble.of(from == Target.PLAYER ? playerDistance : 0);
    }

    @Override
    public double health() {
        return 1;
    }

    @Override
    public long dayTime() {
        return 6000;
    }
}
