package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/**
 * Trampelpfade. Gezählt werden Schritte je Feld, wer oft geht, tritt einen Weg aus. Unbenutztes wächst zu, nur Pflaster
 * bleibt.
 */
public final class Tracks {

    public enum Path { WIESE, PFAD, KIES, PFLASTER }

    private static final int WIDTH = 2 * Sites.REACH + 1;
    private static final int[] FROM = {0, 40, 200, 500};
    private static final int FADES_BELOW = 15;
    private static final int FADES_EVERY = 5;
    private static final int CHANGES_PER_DAY = 8;
    /** So weit um die Glocke bleibt der Platz frei */
    private static final int SQUARE = 6;

    private int[] steps = new int[WIDTH * WIDTH];
    private byte[] paths = new byte[WIDTH * WIDTH];

    /** Jemand geht hin und zurück. */
    void walk(int x1, int z1, int x2, int z2, int times) {
        int length = Math.max(1, Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1)));
        for (int i = 0; i <= length; i++) {
            int index = index(x1 + Math.round((x2 - x1) * i / (float) length), z1 + Math.round((z2 - z1) * i / (float) length));
            if (index >= 0) {
                steps[index] += times;
            }
        }
    }

    /** Liefert, wie viele Felder heute Pflaster wurden. Das kostet Stein. */
    int settle(long day, Terrain terrain, boolean stone) {
        int changes = 0;
        int paved = 0;
        for (int i = 0; i < steps.length && changes < CHANGES_PER_DAY; i++) {
            int level = paths[i];
            if (level < Path.PFLASTER.ordinal() && steps[i] >= FROM[level + 1] && open(i, terrain)) {
                if (level + 1 == Path.PFLASTER.ordinal() && !stone) {
                    continue;
                }
                paths[i]++;
                changes++;
                paved += paths[i] == Path.PFLASTER.ordinal() ? 1 : 0;
            }
        }
        if (day % FADES_EVERY == 0) {
            for (int i = 0; i < steps.length; i++) {
                if (steps[i] < FADES_BELOW && paths[i] > 0 && paths[i] < Path.PFLASTER.ordinal()) {
                    paths[i]--;
                }
                steps[i] /= 2;
            }
        }
        return paved;
    }

    Tracks snapshot() {
        Tracks copy = new Tracks();
        copy.paths = paths.clone();
        return copy;
    }

    public Path at(int x, int z) {
        int index = index(x, z);
        return Path.values()[index < 0 ? 0 : paths[index]];
    }

    public int count(Path path) {
        int count = 0;
        for (byte known : paths) {
            count += known == path.ordinal() ? 1 : 0;
        }
        return count;
    }

    private static boolean open(int index, Terrain terrain) {
        int x = index / WIDTH - Sites.REACH;
        int z = index % WIDTH - Sites.REACH;
        return Math.max(Math.abs(x), Math.abs(z)) > SQUARE && terrain.ground(x, z) != Terrain.Ground.WASSER
            && !terrain.closed(x, z);
    }

    private static int index(int x, int z) {
        return Math.abs(x) > Sites.REACH || Math.abs(z) > Sites.REACH ? -1 : (x + Sites.REACH) * WIDTH + z + Sites.REACH;
    }
}
