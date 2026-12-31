package io.github.trytobeatthemaster.serverplugin.hausbau;

import java.util.List;
import java.util.Optional;

/** Sorgt dafür, dass Häuser nebeneinander verwandt, aber nicht gleich aussehen. */
public final class Street {

    /** So viele Entwürfe werden verglichen, jeder kostet einige Millisekunden. */
    private static final int DRAFTS = 8;
    private static final long NEXT_DRAFT = 0x9e3779b97f4a7c15L;

    /**
     * Was man von der Straße aus als Erstes sieht.
     *
     * @param ridge   Höhe des Firsts über dem Boden des Grundstücks
     * @param roof    Dachdeckung
     * @param wall    Baustoff der Schauseite
     * @param gable   Giebel zur Straße, sonst Traufe
     * @param setback Abstand der Haustürwand zur Straße
     * @param porch   Laube oder Vorhalle
     */
    public record Front(int ridge, String roof, String wall, boolean gable, int setback, boolean porch) {

        /** Dasselbe Haus auf einem Grundstück, das um so viel höher liegt. */
        public Front raised(int blocks) {
            return new Front(ridge + blocks, roof, wall, gable, setback, porch);
        }
    }

    private Street() {
    }

    /**
     * Plant ein Haus, das sich von seinen Nachbarn abhebt: in Höhe, Dach, Wand, Firstrichtung und Abstand zur Straße.
     * Der gewählte Seed steht danach in {@code house.order()}, damit entsteht es jederzeit wieder.
     *
     * @param neighbours Häuser derselben Straße, das nächste zuerst. Mehr als zwei auf jeder Seite ändern nichts mehr
     */
    public static Optional<House> plan(Commission order, List<Front> neighbours) {
        House best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int draft = 0; draft < (neighbours.isEmpty() ? 1 : DRAFTS); draft++) {
            House house = House.plan(order.seed(order.seed() + draft * NEXT_DRAFT)).orElse(null);
            double score = house == null ? 0 : score(house.front(), neighbours);
            if (house != null && score > bestScore) {
                best = house;
                bestScore = score;
            }
        }
        return Optional.ofNullable(best);
    }

    /** Wie gut sich ein Haus von den Nachbarn abhebt, mehr ist besser. */
    public static double score(Front front, List<Front> neighbours) {
        double score = 0;
        for (int i = 0; i < neighbours.size(); i++) {
            Front other = neighbours.get(i);
            double weight = i < 2 ? 1 : 0.4;
            int step = Math.abs(front.ridge - other.ridge);
            score += weight * (step >= 2 && step <= 7 ? 3 : step >= 2 ? 1.5 : 0);
            score += weight * (front.roof.equals(other.roof) ? 0 : 2);
            score += weight * (front.wall.equals(other.wall) ? 0 : 2);
            score += weight * (front.gable == other.gable ? 0 : 1);
            score += weight * (front.setback == other.setback ? 0 : 1);
            // Höchstens jedes dritte Haus hat eine Vorhalle
            score -= front.porch && other.porch && i < 4 ? 5 : 0;
        }
        return score;
    }
}
