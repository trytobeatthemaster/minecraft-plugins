package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/** Erfundenes, hügeliges Gelände, je Charakter eine andere Gegend. */
record FakeTerrain(Nature nature, long seed, boolean snowy) implements Terrain {

    @Override
    public int height(int x, int z) {
        double height = 6 * smooth(x / 23.0, z / 23.0, 1) + 2 * smooth(x / 9.0, z / 9.0, 2);
        double flat = Math.min(1, Math.hypot(x, z) / 30);
        double mountain = nature == Nature.BERG && z < -12 ? (-z - 12) * 0.35 : nature == Nature.BURG && x > 25 ? (x - 25) * 0.25 : 0;
        return 64 + (int) Math.round(height * flat + mountain);
    }

    @Override
    public Ground ground(int x, int z) {
        if (nature == Nature.HAFEN && x > 24 + 7 * Math.sin(z / 14.0 + seed % 7)) {
            return Ground.WASSER;
        }
        double patch = smooth(x / 12.0, z / 12.0, 3);
        if (nature == Nature.BERG && z < -14) {
            return patch > 0.75 ? Ground.ERZ : Ground.FELS;
        }
        if (nature == Nature.BURG && x > 25 || patch > 0.9) {
            return patch > 0.96 ? Ground.ERZ : Ground.FELS;
        }
        boolean clearing = Math.hypot(x, z) < 18;
        double forest = nature == Nature.WALD ? 0.35 : 0.72;
        return !clearing && smooth(x / 15.0, z / 15.0, 4) > forest ? Ground.WALD : Ground.WIESE;
    }

    /** Im Südwesten wohnt jemand. */
    @Override
    public boolean closed(int x, int z) {
        return x < -38 && z > 38;
    }

    @Override
    public boolean castle() {
        return nature == Nature.BURG;
    }

    private double smooth(double x, double z, int layer) {
        int x0 = (int) Math.floor(x);
        int z0 = (int) Math.floor(z);
        double fx = x - x0;
        double fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double north = value(x0, z0, layer) * (1 - fx) + value(x0 + 1, z0, layer) * fx;
        double south = value(x0, z0 + 1, layer) * (1 - fx) + value(x0 + 1, z0 + 1, layer) * fx;
        return north * (1 - fz) + south * fz;
    }

    private double value(int x, int z, int layer) {
        long mix = seed + x * 0x9E3779B97F4A7C15L + z * 0xBF58476D1CE4E5B9L + layer * 0x94D049BB133111EBL;
        mix = (mix ^ mix >>> 30) * 0xBF58476D1CE4E5B9L;
        mix = (mix ^ mix >>> 27) * 0x94D049BB133111EBL;
        return ((mix ^ mix >>> 31) >>> 11) * 0x1.0p-53;
    }
}
