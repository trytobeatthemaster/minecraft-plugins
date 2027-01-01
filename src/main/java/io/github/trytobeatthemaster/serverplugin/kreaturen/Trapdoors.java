package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.entity.Mob;

/**
 * Die Wegsuche von Minecraft hält auch aufgeklappte Falltüren für begehbar. An Häusern hängen sie als Schmuck, und wer hindurch will,
 * läuft ewig dagegen. Mit einem Aufschlag geht die Suche außen herum. Bukkit bietet das nicht an. Klappt es nach einem
 * Versionswechsel nicht mehr, laufen die Figuren wie zuvor.
 */
final class Trapdoors {

    /** Einen so langen Umweg in Blöcken ist jede Falltür wert */
    private static final float DETOUR = 16;

    private final Logger logger;
    private MethodHandle handle;
    private MethodHandle malus;
    private boolean broken;

    Trapdoors(Logger logger) {
        this.logger = logger;
    }

    /** Gilt, bis die Figur entladen wird. */
    void avoid(Mob mob) {
        if (broken) {
            return;
        }
        try {
            if (malus == null) {
                find();
            }
            Object inner = (Object) handle.invokeExact(mob);
            malus.invokeExact(inner, DETOUR);
        } catch (Throwable e) {
            broken = true;
            logger.log(Level.WARNING, "Figuren können Falltüren nicht ausweichen", e);
        }
    }

    private void find() throws ReflectiveOperationException {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        Class<?> type = Class.forName("net.minecraft.world.level.pathfinder.PathType");
        Class<?> craft = Class.forName("org.bukkit.craftbukkit.entity.CraftMob");
        handle = lookup.unreflect(craft.getMethod("getHandle")).asType(MethodType.methodType(Object.class, Mob.class));
        MethodHandle set = lookup.findVirtual(Class.forName("net.minecraft.world.entity.Mob"), "setPathfindingMalus",
            MethodType.methodType(void.class, type, float.class));
        malus = MethodHandles.insertArguments(set, 1, type.getField("TRAPDOOR").get(null))
            .asType(MethodType.methodType(void.class, Object.class, float.class));
    }
}
