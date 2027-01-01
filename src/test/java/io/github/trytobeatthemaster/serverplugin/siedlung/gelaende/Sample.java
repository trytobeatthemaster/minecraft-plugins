package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Example;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.HarbourTown;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Chart.Survey;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Patch.Column;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Der Beispielort mit seinem Gelände, oder mit {@code -Dsiedlung.plan=<Ordner>} ein echter. */
final class Sample {

    static final TownLayout LAYOUT = TownLayout.read(Example.text("zielplan.json"));
    static final Field FIELD = field();

    private static final int LOWEST = 50;

    private Sample() {
    }

    /** Mit dem Gelände eines echten Orts passt die zweite Fassung nicht. */
    static boolean isInvented() {
        return System.getProperty("siedlung.plan") == null;
    }

    interface Ground {
        Column at(int x, int z);
    }

    static Field field(Area area, Ground ground) {
        Field empty = Field.around(area);
        Map<Long, Patch> patches = new HashMap<>();
        Area all = empty.area();
        for (int x = all.minX(); x <= all.maxX(); x += 16) {
            for (int z = all.minZ(); z <= all.maxZ(); z += 16) {
                Patch patch = new Patch();
                for (int i = 0; i < 256; i++) {
                    patch.set(x + i % 16, z + i / 16, ground.at(x + i % 16, z + i / 16));
                }
                patches.put(Field.key(x >> 4, z >> 4), patch);
            }
        }
        return empty.with(patches);
    }

    static Column meadow(int height) {
        return new Column(height, Patch.DRY, Terrain.Ground.WIESE, Patch.Surface.GEWACHSEN, false, true);
    }

    private static Field field() {
        List<String> rows = Example.text("gelaende.txt").lines().toList();
        int[] head = Arrays.stream(rows.getFirst().split(" ")).mapToInt(Integer::parseInt).toArray();
        int west = LAYOUT.bellX() + head[1];
        int north = LAYOUT.bellZ() + head[2];
        Area area = Area.of(west, north, rows.get(1).length() / 2 * head[0], (rows.size() - 1) * head[0]);
        return field(area, (x, z) -> {
            String row = rows.get(1 + Math.clamp((z - north) / head[0], 0, rows.size() - 2));
            int at = 2 * Math.clamp((x - west) / head[0], 0, row.length() / 2 - 1);
            int height = LOWEST + row.charAt(at) - 'A';
            return row.charAt(at + 1) == '~' ? new Column(height - 3, height, Terrain.Ground.WASSER, Patch.Surface.GEWACHSEN, false, false) : meadow(height);
        });
    }

    static Homes nobody(Field field) {
        Mask none = new Mask(field.area());
        return Homes.find(none, none, none);
    }

    /** Der Ort in seiner zweiten Fassung, mit Hafenanlagen und Wall. */
    static Survey harbour() {
        return new Survey(new HarbourTown().layout(), FIELD, nobody(FIELD), List.of(), List.of());
    }

    static Survey untouched() {
        return new Survey(LAYOUT, FIELD, nobody(FIELD), List.of(), List.of());
    }
}
