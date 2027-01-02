package io.github.trytobeatthemaster.serverplugin.ki;

import io.github.trytobeatthemaster.serverplugin.bewohner.leitung.Direction;
import io.github.trytobeatthemaster.serverplugin.bewohner.leitung.Leads;
import io.github.trytobeatthemaster.serverplugin.bewohner.leitung.Leads.Answer;
import io.github.trytobeatthemaster.serverplugin.bewohner.leitung.Outlook;
import io.github.trytobeatthemaster.serverplugin.siedlung.planer.PlanningBudget;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/** Der Schalter gilt auch für laufende Leitungen. Nur Verbrauch und Reservierungen überleben den Kartenwechsel. */
public final class AiLeader implements Leads.Model {
    private final String instructions = Direction.instructions();
    private final PlanningBudget budget;
    private final Supplier<AiClient> client;
    private final AiKey key;
    private final AiModel model;
    private final double limit;
    private final double maximum;
    private final Executor background;
    private volatile boolean on;
    private volatile int generation;
    private Runnable stop = () -> { };

    AiLeader(PlanningBudget budget, Supplier<AiClient> client, AiKey key, AiModel model, double limit, boolean on,
             Executor background) {
        this.budget = budget;
        this.client = client;
        this.key = key;
        this.model = model;
        this.limit = limit;
        this.on = on;
        this.background = background;
        maximum = model.cost(0, 0, 3 * Outlook.LIMIT + 8192, AiClient.LEAD_TOKENS);
    }

    public void onChange(Runnable stop) {
        this.stop = stop;
    }

    void reset() {
        generation++;
        stop.run();
    }

    void switchOn(boolean active) {
        on = active;
        reset();
        if (active) {
            budget.rejected(false);
        }
    }

    String status() {
        String problem = problem();
        return "Leitung " + model.key() + ", " + (on ? "an" : "aus") + ", heute " + AiChat.cents(budget.spent())
            + " von " + AiChat.cents(limit) + (on && problem != null ? ". " + problem : "");
    }

    @Override
    public String problem() {
        return !on ? "Die Leitung ist ausgeschaltet." : !key.isUsable() ? "Für die Leitung fehlt ein gültiger Schlüssel."
            : budget.problem(maximum, limit);
    }

    @Override
    public CompletableFuture<Answer> ask(String text) {
        int started = generation;
        return CompletableFuture.supplyAsync(() -> request(text, started), background);
    }

    private Answer request(String text, int started) {
        double cost = 0;
        try {
            String problem = problem();
            if (problem != null || started != generation) {
                return new Answer(null, problem != null ? problem : "Die Leitung ist beendet.", 0);
            }
            AiClient connection = client.get();
            var booking = budget.reserve(maximum, limit);
            if (booking == null) {
                return new Answer(null, "Für heute reicht das Guthaben nicht mehr.", 0);
            }
            try {
                if (started != generation) {
                    return new Answer(null, "Die Leitung ist beendet.", 0);
                }
                cost = maximum;
                var reply = connection.lead(model, instructions, Direction.SCHEMA, text);
                cost = reply.cost();
                return new Answer(reply.complete() ? reply.json() : "", null, cost);
            } catch (AiClient.Failure failure) {
                if (failure.trouble() == AiClient.Trouble.KEY && started == generation) {
                    budget.rejected(true);
                }
                if (failure.trouble() != AiClient.Trouble.LOST) {
                    cost = 0;
                }
                return new Answer(null, failure.getMessage(), cost);
            } finally {
                budget.settle(booking, cost);
            }
        } catch (IOException | RuntimeException | LinkageError e) {
            return new Answer(null, "Die Anfrage ist fehlgeschlagen.", cost);
        }
    }
}
