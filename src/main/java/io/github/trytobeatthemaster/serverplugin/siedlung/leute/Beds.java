package io.github.trytobeatthemaster.serverplugin.siedlung.leute;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.Residents;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.Works;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Building;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Citizen;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.Villager;
import org.bukkit.entity.memory.MemoryKey;

/**
 * Gibt jedem Bürger ein Bett, zuerst im eigenen Haus. Vanilla sucht sich eins auf gut Glück, und wer keins findet, ist irgendwann zu
 * müde zum Arbeiten.
 */
final class Beds {

    /** In so weit entfernten Häusern schläft nur, wer dort wohnt */
    private static final double GUEST = 64;

    private final Residents residents;
    private final Works works;
    private int turn;

    Beds(Residents residents, Works works) {
        this.residents = residents;
        this.works = works;
    }

    /** Jede Sekunde ein Bürger je Ort. */
    void tick(Township town) {
        List<Citizen> citizens = List.copyOf(town.settlement().citizens());
        if (citizens.isEmpty()) {
            return;
        }
        Citizen citizen = citizens.get(Math.floorMod(turn++, citizens.size()));
        Villager villager = villager(citizen);
        if (villager == null || villager.isSleeping()) {
            return;
        }
        List<Location> others = citizens.stream().filter(other -> other != citizen).map(this::villager).filter(Objects::nonNull)
            .map(other -> other.getMemory(MemoryKey.HOME)).filter(Objects::nonNull).toList();
        Predicate<Location> free = bed -> others.stream().noneMatch(bed::equals);
        Location now = villager.getMemory(MemoryKey.HOME);
        List<Location> own = beds(town, citizen.home()).toList();
        if (now != null && own.contains(now) && free.test(now)) {
            return;
        }
        own.stream().filter(free).findFirst().or(() -> now != null && free.test(now) ? Optional.empty()
            : town.settlement().buildings().stream().map(Building::number).flatMap(building -> beds(town, building))
                .filter(bed -> town.inhabits(bed, GUEST)).filter(free).findFirst())
            .ifPresent(bed -> villager.setMemory(MemoryKey.HOME, bed));
    }

    private Villager villager(Citizen citizen) {
        return residents.of(citizen.id()).filter(Resident::alive).map(Resident::villager).orElse(null);
    }

    /** Kopfenden der Betten, in denen gerade niemand liegt. Nur dort merkt sich ein Villager sein Zuhause. */
    private Stream<Location> beds(Township town, int building) {
        return works.rooms(town.town(), building).stream().flatMap(rooms -> rooms.beds().stream()).filter(Location::isChunkLoaded)
            .map(Location::getBlock).filter(block -> block.getBlockData() instanceof Bed bed && !bed.isOccupied())
            .map(Beds::head).map(Block::getLocation);
    }

    private static Block head(Block block) {
        Bed bed = (Bed) block.getBlockData();
        return bed.getPart() == Bed.Part.HEAD ? block : block.getRelative(bed.getFacing());
    }
}
