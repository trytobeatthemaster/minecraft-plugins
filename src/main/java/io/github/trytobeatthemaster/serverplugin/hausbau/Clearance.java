package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Routes;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Zum Zurücknehmen: nichts bauen, nur diese Spalten (y = 0) sind betroffen. */
record Clearance(int extent, Set<Pos> used) implements BuildPlan {

    @Override
    public List<Part> parts() {
        return List.of();
    }

    @Override
    public List<Map.Entry<Pos, String>> floorOrder() {
        return List.of();
    }

    @Override
    public Routes routes() {
        throw new UnsupportedOperationException("Zum Zurücknehmen kommt kein Bautrupp");
    }

    @Override
    public String blockAt(Pos pos) {
        return null;
    }

    @Override
    public boolean usesColumn(int x, int z) {
        return used.contains(new Pos(x, 0, z));
    }
}
