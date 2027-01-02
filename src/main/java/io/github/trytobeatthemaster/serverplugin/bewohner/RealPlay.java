package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Encounter;
import java.util.Collection;
import java.util.Optional;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** Prüft, ob jemand wirklich spielt, und stellt den Beleg dafür aus. */
public final class RealPlay {

    /** Weiter weg bekommt niemand mit, was geschieht */
    private static final double WITNESS = 64;

    private final Predicate<Player> playing;

    RealPlay(Predicate<Player> playing) {
        this.playing = playing;
    }

    /** Leer im Kreativmodus, als Zuschauer, in anderen Welten und in Minispielen. */
    public Optional<Actor> actor(Player player) {
        return SurvivalWorld.isRealPlay(player) && !playing.test(player)
            ? Optional.of(new Actor(player.getUniqueId(), player.getName())) : Optional.empty();
    }

    public boolean home(World world) {
        return SurvivalWorld.is(world);
    }

    /** Alle, die online sind, spielen wirklich. Sonst machen Aufträge Pause. */
    boolean open() {
        return SurvivalWorld.isOpen();
    }

    /** Irgendjemand spielt gerade wirklich, auch im Nether oder im Ende. Dann vergeht im Dorf Zeit. */
    public boolean anyone() {
        return Bukkit.getOnlinePlayers().stream().anyMatch(player -> SurvivalWorld.isSurvival(player) && !playing.test(player));
    }

    /** Könnte einem Bewohner zusehen. Auch im Kreativmodus, aber nicht als Zuschauer. */
    public boolean watches(Player player) {
        return home(player.getWorld()) && player.isValid() && player.getGameMode() != GameMode.SPECTATOR
            && !playing.test(player);
    }

    /** Hier sind Leute, aber keiner davon spielt wirklich. Dann gehört auch Lava oder ein gerufenes Monster zum Ausprobieren. */
    boolean onlyTrying(Location spot) {
        Collection<Player> near = spot.getWorld().getNearbyPlayers(spot, WITNESS);
        return !near.isEmpty() && near.stream().allMatch(player -> actor(player).isEmpty());
    }

    /**
     * Einordnung einer Tat dieses Spielers, player null für alles ohne Spieler.
     *
     * @param trying gehört sicher zum Ausprobieren
     */
    public Encounter encounter(Encounter.Cause cause, Player player, World world, Encounter.Target target,
                               Encounter.Claim claim, boolean trying) {
        Encounter.Mode mode = player == null ? null : switch (player.getGameMode()) {
            case SURVIVAL -> Encounter.Mode.UEBERLEBEN;
            case ADVENTURE -> Encounter.Mode.ABENTEUER;
            case CREATIVE -> Encounter.Mode.KREATIV;
            case SPECTATOR -> Encounter.Mode.ZUSCHAUER;
        };
        return new Encounter(cause, mode, home(world), player != null && playing.test(player), target, claim, trying);
    }
}
