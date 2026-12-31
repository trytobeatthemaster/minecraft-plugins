package io.github.trytobeatthemaster.serverplugin;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.List;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class SurvivalWorldTest {

    private static final Player MINER = player("world", GameMode.SURVIVAL);
    private static final Player NETHER = player("world_nether", GameMode.ADVENTURE);

    @Test
    void netherAndEndBelongToSurvival() {
        assertTrue(SurvivalWorld.isSurvival(MINER));
        assertTrue(SurvivalWorld.isSurvival(NETHER));
        assertTrue(SurvivalWorld.isSurvival(player("world_the_end", GameMode.SURVIVAL)));
    }

    @Test
    void gameModeAloneIsNotEnough() {
        assertFalse(SurvivalWorld.isSurvival(player("kreativ", GameMode.SURVIVAL)));
        assertFalse(SurvivalWorld.isSurvival(player("winterrennen", GameMode.ADVENTURE)));
        assertFalse(SurvivalWorld.isSurvival(player("world", GameMode.CREATIVE)));
        assertFalse(SurvivalWorld.isSurvival(player("world", GameMode.SPECTATOR)));
    }

    @Test
    void openOnlyWhenEverybodyPlays() {
        assertFalse(SurvivalWorld.isOpen(List.of()));
        assertTrue(SurvivalWorld.isOpen(List.of(MINER, NETHER)));
        assertFalse(SurvivalWorld.isOpen(List.of(MINER, player("kreativ", GameMode.CREATIVE))));
    }

    private static Player player(String world, GameMode mode) {
        World place = fake(World.class, "getName", world);
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[] {Player.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "getWorld" -> place;
                case "getGameMode" -> mode;
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }

    private static <T> T fake(Class<T> type, String name, Object value) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            if (method.getName().equals(name)) {
                return value;
            }
            throw new UnsupportedOperationException(method.getName());
        }));
    }
}
