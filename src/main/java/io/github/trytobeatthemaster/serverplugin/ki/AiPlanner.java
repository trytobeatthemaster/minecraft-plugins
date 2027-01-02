package io.github.trytobeatthemaster.serverplugin.ki;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import io.github.trytobeatthemaster.serverplugin.siedlung.planer.PlanRules;
import io.github.trytobeatthemaster.serverplugin.siedlung.planer.PlanningBudget;
import io.github.trytobeatthemaster.serverplugin.siedlung.planer.Situation;
import io.github.trytobeatthemaster.serverplugin.siedlung.planer.TownMap;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/** Das Konto bleibt beim Kartenwechsel bestehen, ein Auftrag gehört immer nur zu dieser Karte. */
public final class AiPlanner {
    /** @param judge prüft die Antwort gegen den Stand, der beim Übernehmen gilt */
    public record Answer(Function<Situation, PlanRules.Result> judge, double cost) {

        private static Answer none(String status, double cost) {
            return new Answer(town -> PlanRules.Result.unchanged(status), cost);
        }
    }

    private final PlanningBudget budget;
    private final Supplier<AiClient> client;
    private final AiKey key;
    private final AiModel model;
    private final double limit;
    private final double maximum;
    private volatile boolean on;
    private volatile int generation;

    AiPlanner(PlanningBudget budget, Supplier<AiClient> client, AiKey key, AiModel model, double limit, boolean on) {
        this.budget = budget;
        this.client = client;
        this.key = key;
        this.model = model;
        this.limit = limit;
        this.on = on;
        // Selbst bei einem Token pro UTF-8-Byte, dazu Schema, Anweisung und Bild, alles zum Schreibpreis.
        maximum = model.cost(0, 0, 3 * Situation.LIMIT + 8192, AiClient.PLAN_TOKENS);
    }

    void switchOn(boolean active) {
        generation++;
        on = active;
        if (active) {
            budget.rejected(false);
        }
    }

    String status() {
        String problem = problem("", true);
        return "Stadtplanung " + model.key() + ", " + (on ? "an" : "aus") + ", heute " + AiChat.cents(budget.spent())
            + " von " + AiChat.cents(limit) + (on && problem != null ? ". " + problem : "");
    }

    public String problem(String place, boolean manual) {
        return !on ? "Stadtplanung ausgeschaltet." : !key.isUsable() ? key.status() : budget.problem(place, manual, maximum, limit);
    }

    public int generation() {
        return generation;
    }

    public boolean start() {
        return budget.start();
    }

    /** Im Hintergrund. Auch eine verworfene oder unvollständige Antwort kostet Geld. */
    public Answer ask(String place, boolean manual, int started, Situation town) {
        double cost = 0;
        try (var in = AiPlanner.class.getResourceAsStream("/siedlung/planer.txt")) {
            String instructions = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            Map<String, Object> schema = new Gson().fromJson(PlanRules.schema(), new TypeToken<Map<String, Object>>() {});
            String text = town.list();
            byte[] png = TownMap.png(town);
            if (!on || generation != started || !budget.reserve(place, manual, maximum, limit)) {
                return Answer.none("Planung ausgesetzt.", 0);
            }
            AiClient.Reply reply;
            cost = maximum;
            try {
                reply = client.get().plan(model, instructions, schema, text, png);
                cost = reply.cost();
            } catch (AiClient.Failure failure) {
                if (failure.trouble() == AiClient.Trouble.KEY) {
                    budget.rejected(true);
                }
                if (failure.trouble() != AiClient.Trouble.LOST) {
                    cost = 0;
                }
                return Answer.none(failure.getMessage(), cost);
            } finally {
                budget.settle(maximum, cost);
            }
            return new Answer(fresh -> PlanRules.evaluate(fresh, reply.json(), reply.complete()), cost);
        } catch (IOException | RuntimeException | LinkageError e) {
            return Answer.none("Planung fehlgeschlagen (" + e.getClass().getSimpleName() + ").", cost);
        } finally {
            budget.finish();
        }
    }
}
