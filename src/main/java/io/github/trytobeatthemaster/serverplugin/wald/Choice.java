package io.github.trytobeatthemaster.serverplugin.wald;

import java.util.List;
import java.util.function.ToIntFunction;
import java.util.random.RandomGenerator;

/** Was aus einem Setzling wird. */
final class Choice {

    /** So oft bleibt es beim gewohnten Baum. */
    static final double USUAL = 0.45;

    private Choice() {
    }

    /**
     * @param square Vier gleiche Setzlinge stehen im Quadrat, dann wird es immer eine große Form.
     * @return null für den gewohnten Baum
     */
    static TreeKind pick(Wood wood, boolean square, RandomGenerator random) {
        if (!square && random.nextDouble() < USUAL) {
            return null;
        }
        ToIntFunction<TreeKind> weight = kind -> square ? kind.rarity().square : kind.rarity().single;
        List<TreeKind> kinds = TreeKind.of(wood);
        int left = random.nextInt(kinds.stream().mapToInt(weight).sum());
        for (TreeKind kind : kinds) {
            left -= weight.applyAsInt(kind);
            if (left < 0) {
                return kind;
            }
        }
        throw new IllegalStateException();
    }

    /** Die gewählte Form und danach alle kleineren, falls sie nicht hinpasst. */
    static List<TreeKind> withSmaller(TreeKind chosen) {
        List<TreeKind> kinds = TreeKind.of(chosen.wood());
        return kinds.subList(0, kinds.indexOf(chosen) + 1).reversed();
    }
}
