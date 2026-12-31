package io.github.trytobeatthemaster.serverplugin.hausbau;

/** Stellen draußen am Haus, an denen nachts Monster entstehen könnten. */
final class Spots {

    private Spots() {
    }

    /** Eine volle Fläche über dem Boden mit zwei Blöcken Luft darüber und ohne jedes Licht. */
    static boolean isDark(Grid grid, Light light, Site site, int x, int y, int z) {
        String block = grid.get(x, y, z);
        return y > site.walkway(x, z) + 1 && Blocks.isFlatOnTop(block) && !Blocks.name(block).endsWith("_leaves") && y + 2 <= Grid.TOP
            && grid.isFree(x, y + 1, z) && grid.isFree(x, y + 2, z) && light.at(x, y + 1, z) == 0;
    }
}
