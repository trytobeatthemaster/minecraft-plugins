package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Charakter eines Orts. Er folgt aus dem Gelände, nie aus dem Namen.
 *
 * @param strong   davon gibt es viel
 * @param weak     daran fehlt es
 * @param landmark Kennung des Wahrzeichens im Katalog
 */
public record Nature(String id, String title, Good strong, Good weak, String landmark) {

    public static final Nature HAFEN = new Nature("hafen", "Hafen", Good.NAHRUNG, Good.STEIN, "werft");
    public static final Nature BERG = new Nature("berg", "Berg", Good.METALL, Good.NAHRUNG, "grosser_stollen");
    public static final Nature WALD = new Nature("wald", "Wald", Good.HOLZ, Good.STEIN, "saegewerk");
    public static final Nature BURG = new Nature("burg", "Burg", Good.STEIN, Good.WOLLE, "burg");
    public static final Nature MARKT = new Nature("markt", "Markt", Good.NAHRUNG, Good.METALL, "muehle");
    public static final List<Nature> ALL = List.of(HAFEN, BERG, WALD, BURG, MARKT);

    private static final int STEP = 4;

    static Nature find(String id) {
        return ALL.stream().filter(nature -> nature.id.equals(id)).findFirst().orElse(MARKT);
    }

    public static Nature of(Terrain terrain) {
        if (terrain.castle()) {
            return BURG;
        }
        Map<Terrain.Ground, Integer> count = new EnumMap<>(Terrain.Ground.class);
        int all = 0;
        for (int x = -Sites.REACH; x <= Sites.REACH; x += STEP) {
            for (int z = -Sites.REACH; z <= Sites.REACH; z += STEP) {
                count.merge(terrain.ground(x, z), 1, Integer::sum);
                all++;
            }
        }
        if (count.getOrDefault(Terrain.Ground.WASSER, 0) > all / 8) {
            return HAFEN;
        }
        int rock = count.getOrDefault(Terrain.Ground.FELS, 0) + count.getOrDefault(Terrain.Ground.ERZ, 0);
        if (count.getOrDefault(Terrain.Ground.ERZ, 0) > 0 && rock > all / 6) {
            return BERG;
        }
        return count.getOrDefault(Terrain.Ground.WALD, 0) > all / 3 ? WALD : MARKT;
    }
}
