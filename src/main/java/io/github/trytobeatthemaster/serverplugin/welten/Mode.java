package io.github.trytobeatthemaster.serverplugin.welten;

import io.github.trytobeatthemaster.serverplugin.schneeball.SnapshotStore;
import org.bukkit.GameMode;
import org.bukkit.World;

/** Survival und Kreativ: eigene Welt, eigenes Inventar, eigener Spielmodus. */
public enum Mode {
    SURVIVAL("Survival", GameMode.SURVIVAL),
    KREATIV("Kreativ", GameMode.CREATIVE);

    static final String CREATIVE_WORLD = "kreativ";

    final String title;
    final GameMode gameMode;

    Mode(String title, GameMode gameMode) {
        this.title = title;
        this.gameMode = gameMode;
    }

    /** Nether und Ende gehören zu Survival. Die Spielwelt gehört zu keinem Modus, dort kommt null. */
    public static Mode of(World world) {
        return switch (world.getName()) {
            case CREATIVE_WORLD -> KREATIV;
            case SnapshotStore.GAME_WORLD -> null;
            default -> SURVIVAL;
        };
    }
}
