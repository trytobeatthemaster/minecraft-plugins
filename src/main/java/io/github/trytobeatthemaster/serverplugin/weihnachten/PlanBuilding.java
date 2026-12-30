package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/** Eingebaute Struktur aus einem Bauplan. */
record PlanBuilding(Design design, int weight, Figures figures) implements Building {

    @Override
    public String id() {
        return design.id();
    }

    @Override
    public String title() {
        return design.title();
    }

    @Override
    public Shape shape(Random random, int quarterTurns) {
        Plan plan = new Plan().insert(design.plan(random), 0, 0, 0, quarterTurns);
        var blocks = plan.blocks();
        Set<Column> columns = new HashSet<>();
        int height = 0;
        for (Plan.Pos pos : blocks.keySet()) {
            columns.add(new Column(pos.x(), pos.z()));
            height = Math.max(height, pos.y());
        }
        int top = height;
        long seed = random.nextLong();
        return new Shape() {
            @Override
            public Set<Column> columns() {
                return columns;
            }

            @Override
            public int height() {
                return top;
            }

            @Override
            public void place(Area area, int x, int y, int z) {
                blocks.forEach((pos, block) -> area.set(x + pos.x(), y + pos.y(), z + pos.z(), block));
                Random content = new Random(seed);
                plan.loot().forEach(pos -> Gifts.fill(area, x + pos.x(), y + pos.y(), z + pos.z(), content));
                plan.actors().forEach(actor -> figures.spawn(area, actor, x, y, z));
            }
        };
    }
}
