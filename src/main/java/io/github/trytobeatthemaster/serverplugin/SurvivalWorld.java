package io.github.trytobeatthemaster.serverplugin;

import io.github.trytobeatthemaster.serverplugin.welten.Maps;
import io.github.trytobeatthemaster.serverplugin.welten.Mode;
import java.util.Collection;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Trennt echtes Spiel vom Ausprobieren. Geschichte, Dorfleben, Belohnungen und Ruf fragen alle hier nach.
 * Welche Welt wozu gehört, legt {@link Mode} fest.
 */
public final class SurvivalWorld {

    private SurvivalWorld() {
    }

    /** Die alte Hauptwelt oder die Insel. Nie die erste Welt des Servers dafür nehmen. */
    public static World world() {
        return Maps.survival();
    }

    /** Die Survival-Welt. Nur hier stehen Geschichte, Bewohner und Ereignisse. */
    public static boolean is(World world) {
        return world.equals(world());
    }

    /** Spielt wirklich, und zwar in der Hauptwelt. Für alles, was an einem Ort der Geschichte passiert. */
    public static boolean isRealPlay(Player player) {
        return isSurvival(player) && is(player.getWorld());
    }

    /** Spielt wirklich, auch in Nether und Ende, aber nie in der Kreativ- oder der Spielwelt. */
    public static boolean isSurvival(Player player) {
        return Mode.of(player.getWorld()) == Mode.SURVIVAL
            && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE);
    }

    /** Alle, die online sind, spielen wirklich. Nur dann beginnt etwas Neues, sonst macht die Welt Pause. */
    public static boolean isOpen() {
        return isOpen(Bukkit.getOnlinePlayers());
    }

    static boolean isOpen(Collection<? extends Player> online) {
        return !online.isEmpty() && online.stream().allMatch(SurvivalWorld::isSurvival);
    }
}
