package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.HashSet;
import java.util.Map;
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
    public PlanShape shape(Random random, int quarterTurns) {
        Plan plan = new Plan().insert(design.plan(random), 0, 0, 0, quarterTurns);
        return new PlanShape(this, plan, random.nextLong(), 0, quarterTurns);
    }

    @Override
    public PlanShape shape(long seed, int quarterTurns) {
        PlanShape shape = shape(new Random(seed), quarterTurns);
        return new PlanShape(this, shape.plan, shape.contentSeed, seed, quarterTurns);
    }

    static final class PlanShape implements Shape {

        private final PlanBuilding building;
        private final Plan plan;
        private final Map<Plan.Pos, String> blocks;
        private final Set<Column> columns = new HashSet<>();
        private final int height;
        private final long contentSeed;
        /** Damit lässt sich dieselbe Ausführung später wieder herstellen. */
        private final long seed;
        private final int quarterTurns;

        private PlanShape(PlanBuilding building, Plan plan, long contentSeed, long seed, int quarterTurns) {
            this.building = building;
            this.plan = plan;
            this.contentSeed = contentSeed;
            this.seed = seed;
            this.quarterTurns = quarterTurns;
            blocks = plan.blocks();
            int top = 0;
            for (Plan.Pos pos : blocks.keySet()) {
                columns.add(new Column(pos.x(), pos.z()));
                top = Math.max(top, pos.y());
            }
            height = top;
        }

        @Override
        public Set<Column> columns() {
            return columns;
        }

        @Override
        public int height() {
            return height;
        }

        String id() {
            return building.id();
        }

        long seed() {
            return seed;
        }

        int quarterTurns() {
            return quarterTurns;
        }

        String title() {
            return building.title();
        }

        Map<Plan.Pos, String> blocks() {
            return blocks;
        }

        @Override
        public void place(Area area, int x, int y, int z) {
            blocks.forEach((pos, block) -> area.set(x + pos.x(), y + pos.y(), z + pos.z(), block));
            furnish(area, x, y, z, true);
        }

        /** Füllt Kisten, beschriftet Schilder und stellt Figuren auf, sobald die Blöcke stehen. */
        void furnish(Area area, int x, int y, int z, boolean gifts) {
            Random content = new Random(contentSeed);
            for (int i = 0; gifts && i < plan.loot().size(); i++) {
                Plan.Pos pos = plan.loot().get(i);
                Gifts.fill(area, x + pos.x(), y + pos.y(), z + pos.z(), building.id(), i == 0, content);
            }
            plan.signs().forEach(sign ->
                area.write(x + sign.pos().x(), y + sign.pos().y(), z + sign.pos().z(), sign.lines()));
            plan.actors().forEach(actor -> building.figures().spawn(area, actor, x, y, z));
        }
    }
}
