package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.Sign;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;

/** Die Försterstelle als Bauwerk: ein Schild mit der Aufschrift Förster an einem Baumstamm, gern mit einer Kiste daneben. */
final class Camp {

    private static final List<BlockFace> FACES = List.of(BlockFace.SOUTH, BlockFace.EAST, BlockFace.NORTH, BlockFace.WEST);
    /** Umkreis des Schilds, in dem die Kiste stehen darf. */
    private static final int CHEST_REACH = 3;

    private Camp() {
    }

    static boolean isTitle(Component line) {
        String text = PlainTextComponentSerializer.plainText().serialize(line).strip().toLowerCase(Locale.ROOT);
        return text.equals("förster") || text.equals("foerster") || text.equals("försterin") || text.equals("foersterin");
    }

    /** Zeilen unter der Überschrift, sie erklären die Regel. */
    static List<Component> rule() {
        return List.of(Component.text("Pflanzt nach,", NamedTextColor.DARK_GREEN), Component.text("nur nicht neben", NamedTextColor.DARK_GREEN),
            Component.text("Bau und Fackel.", NamedTextColor.DARK_GREEN));
    }

    /** Hängt oder steht das Schild an einem Baumstamm? */
    static boolean isAtLog(Block sign) {
        BlockFace side = sign.getBlockData() instanceof WallSign wall ? wall.getFacing().getOppositeFace() : BlockFace.DOWN;
        return Tag.LOGS.isTagged(sign.getRelative(side).getType());
    }

    static boolean isIntact(Block block) {
        return block.getState(false) instanceof Sign sign && isAtLog(block)
            && (isTitle(sign.getSide(Side.FRONT).line(0)) || isTitle(sign.getSide(Side.BACK).line(0)));
    }

    static Chest chest(Block sign) {
        for (int x = -CHEST_REACH; x <= CHEST_REACH; x++) {
            for (int z = -CHEST_REACH; z <= CHEST_REACH; z++) {
                for (int y = -2; y <= 1; y++) {
                    Block block = sign.getRelative(x, y, z);
                    if (block.getType() == Material.CHEST && block.getState(false) instanceof Chest chest) {
                        return chest;
                    }
                }
            }
        }
        return null;
    }

    /**
     * Stellt Stamm, Schild und Kiste auf den nächsten freien Waldboden. Ersetzt nur Luft, Pflanzen und Schnee.
     *
     * @return das Schild, null wenn im Umkreis nichts passt oder nichts geladen ist
     */
    static Block build(World world, int nearX, int nearZ, int reach, Wood wood) {
        for (int ring = 0; ring <= reach; ring++) {
            for (int x = -ring; x <= ring; x++) {
                for (int z = -ring; z <= ring; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) == ring) {
                        Block sign = build(world, nearX + x, nearZ + z, wood);
                        if (sign != null) {
                            return sign;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static Block build(World world, int x, int z, Wood wood) {
        Integer y = free(world, x, z);
        if (y == null) {
            return null;
        }
        for (BlockFace front : FACES) {
            BlockFace side = FACES.get((FACES.indexOf(front) + 1) % 4);
            if (y.equals(free(world, x + front.getModX(), z + front.getModZ())) && y.equals(free(world, x + side.getModX(), z + side.getModZ()))) {
                Planting.set(world, x, y, z, Planting.data(wood.log()));
                Planting.set(world, x + side.getModX(), y, z + side.getModZ(),
                    Planting.data("chest[facing=" + front.name().toLowerCase(Locale.ROOT) + "]"));
                Pos at = new Pos(x + front.getModX(), y, z + front.getModZ());
                Planting.set(world, at.x(), y, at.z(),
                    Planting.data(sign(wood) + "[facing=" + front.name().toLowerCase(Locale.ROOT) + "]"));
                Block block = world.getBlockAt(at.x(), y, at.z());
                write((Sign) block.getState(false));
                return block;
            }
        }
        return null;
    }

    private static String sign(Wood wood) {
        return wood.log().replace("_log", "_wall_sign");
    }

    private static void write(Sign sign) {
        SignSide front = sign.getSide(Side.FRONT);
        front.line(0, Component.text("Förster", NamedTextColor.DARK_GREEN));
        List<Component> rule = rule();
        for (int i = 0; i < rule.size(); i++) {
            front.line(i + 1, rule.get(i));
        }
        sign.setWaxed(true);
        sign.update(true, false);
    }

    /** Höhe über Waldboden, wenn hier Platz ist. */
    private static Integer free(World world, int x, int z) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) {
            return null;
        }
        int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1;
        while (y > world.getMinHeight() && Surroundings.isSoft(world, x, y - 1, z)) {
            y--;
        }
        return ForestFloor.isSoil(world.getType(x, y - 1, z)) && Surroundings.isSoft(world, x, y, z) && Surroundings.isSoft(world, x, y + 1, z)
            ? y : null;
    }
}
