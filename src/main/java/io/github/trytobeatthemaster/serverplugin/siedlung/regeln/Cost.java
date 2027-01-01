package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/** Baukosten in Lasten. Mehr Güter als diese vier braucht kein Bau. */
public record Cost(int wood, int stone, int wool, int metal) {

    static final Good[] GOODS = {Good.HOLZ, Good.STEIN, Good.WOLLE, Good.METALL};

    public Cost {
        if (wood < 0 || stone < 0 || wool < 0 || metal < 0) {
            throw new IllegalArgumentException("Kosten unter null");
        }
    }

    public int of(Good good) {
        return switch (good) {
            case HOLZ -> wood;
            case STEIN -> stone;
            case WOLLE -> wool;
            case METALL -> metal;
            default -> 0;
        };
    }

    public int total() {
        return wood + stone + wool + metal;
    }
}
