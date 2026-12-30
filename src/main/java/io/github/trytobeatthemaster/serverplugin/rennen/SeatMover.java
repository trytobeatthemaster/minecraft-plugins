package io.github.trytobeatthemaster.serverplugin.rennen;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

/**
 * Bewegt den Sitz eines Schlittens samt Fahrer.
 * Entity.teleport schickt dem mitfahrenden Spieler jedes Mal seine Position und Blickrichtung, die Kamera
 * würde also in jedem Tick zurückgerissen. Für weiches Fahren wird die Position deshalb direkt gesetzt,
 * was die Bukkit-Schnittstelle nicht anbietet. Klappt das nach einem Versionswechsel nicht mehr,
 * bleibt Teleportieren als Ersatz: ruckelig, aber spielbar.
 */
final class SeatMover {

    private final MethodHandle getHandle;
    private final MethodHandle setPos;

    SeatMover(Entity sample) throws ReflectiveOperationException {
        Class<?> minecraftEntity = Class.forName("net.minecraft.world.entity.Entity");
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        getHandle = lookup.unreflect(sample.getClass().getMethod("getHandle"))
            .asType(MethodType.methodType(Object.class, Entity.class));
        setPos = lookup.findVirtual(minecraftEntity, "setPos",
                MethodType.methodType(void.class, double.class, double.class, double.class))
            .asType(MethodType.methodType(void.class, Object.class, double.class, double.class, double.class));
    }

    void move(Entity seat, Location to) {
        try {
            Object handle = (Object) getHandle.invokeExact(seat);
            setPos.invokeExact(handle, to.getX(), to.getY(), to.getZ());
        } catch (Throwable e) {
            throw new IllegalStateException("Schlitten lässt sich nicht bewegen", e);
        }
        seat.setRotation(to.getYaw(), to.getPitch());
    }
}
