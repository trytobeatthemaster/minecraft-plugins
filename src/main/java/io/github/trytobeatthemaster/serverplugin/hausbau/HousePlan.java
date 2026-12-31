package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Routes;
import io.github.trytobeatthemaster.serverplugin.hausbau.House.Step;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Auftrag für den Bautrupp: ein ganzes Haus oder nur ein Teil der Arbeiten daran. {@link #blockAt} kennt immer das
 * ganze Haus, deshalb räumt der Trupp nichts weg, was erst später oder schon früher gebaut wurde. Die Gewerke kommen
 * nacheinander: Rohbau, Dach, Ausbau, Einrichtung und zuletzt der Schmuck.
 */
final class HousePlan implements BuildPlan {

    private final House house;
    private final Site site;
    private final List<Part> parts = new ArrayList<>();
    private final List<Map.Entry<Pos, String>> floor = new ArrayList<>();
    private final Set<Pos> cleared;
    private final Routes routes;
    private final int count;

    /** cleared sind die Spalten mit y = 0, in denen der Trupp räumen und auffüllen darf. */
    HousePlan(House house, Collection<Step> steps, Set<Pos> cleared) {
        this.house = house;
        this.cleared = cleared;
        site = house.order().site();
        Map<String, List<Step>> byPart = new LinkedHashMap<>();
        for (Step step : steps) {
            if (step.pos().y() <= 0) {
                floor.add(Map.entry(step.pos(), step.block()));
            } else {
                byPart.computeIfAbsent(step.part() + ", " + trade(step.phase()).title, key -> new ArrayList<>()).add(step);
            }
        }
        byPart.forEach((title, own) -> {
            Part part = new Part(title, Math.clamp(own.size() / 80, 2, 6), trade(own.getFirst().phase()).ordinal());
            own.forEach(step -> part.blocks.put(step.pos(), step.block()));
            parts.add(part);
        });
        floor.sort(Comparator.comparingInt((Map.Entry<Pos, String> entry) -> entry.getKey().y())
            .thenComparingDouble(entry -> Math.hypot(entry.getKey().x(), entry.getKey().z())));
        count = steps.size();
        // Der Trupp kommt von der Straße
        Side street = site.street();
        Pos door = house.doors().getFirst();
        int x = door.x() + street.dx;
        int z = door.z() + street.dz;
        while (!isWalkable(x, z) && Math.abs(x) <= site.extent() && Math.abs(z) <= site.extent()) {
            x += street.dx;
            z += street.dz;
        }
        routes = new Routes(this::isWalkable, extent(), new Pos(x, 1, z));
    }

    /** Der Sockel über dem Boden gehört zum Rohbau, der Weihnachtsschmuck zum übrigen. */
    private static Phase trade(Phase phase) {
        return phase == Phase.FUNDAMENT ? Phase.ROHBAU : phase == Phase.WEIHNACHT ? Phase.SCHMUCK : phase;
    }

    private boolean isWalkable(int x, int z) {
        return isFree(blockAt(new Pos(x, 1, z))) && isFree(blockAt(new Pos(x, 2, z)));
    }

    private static boolean isFree(String block) {
        return block == null || Blocks.isPassable(block) && !Blocks.name(block).endsWith("_door");
    }

    /** Ein Block Rand, damit der Trupp auch bei vollem Grundstück um das Haus herumkommt. */
    @Override
    public int extent() {
        return site.extent() + 1;
    }

    @Override
    public List<Part> parts() {
        return parts;
    }

    @Override
    public List<Map.Entry<Pos, String>> floorOrder() {
        return floor;
    }

    @Override
    public Routes routes() {
        return routes;
    }

    @Override
    public String blockAt(Pos pos) {
        return house.blocks().get(pos);
    }

    @Override
    public boolean usesColumn(int x, int z) {
        return cleared.contains(new Pos(x, 0, z));
    }

    /** Ins Wasser kommen nur Pfähle. Laub und Seerosen darüber verschwinden trotzdem. */
    @Override
    public boolean fills(int x, int z) {
        return !site.water(x, z);
    }

    /** Höhe, auf die das Gelände gebracht wird: unter dem Haus bis zum Fußboden, sonst bleibt es, wie es ist. */
    @Override
    public int level(int x, int z) {
        return site.water(x, z) ? -1 : house.floorAt(x, z).orElse(site.height(x, z));
    }

    @Override
    public String activity(int turn, int done, int total) {
        return Phase.values()[turn].title + ", " + done + " von " + total + (total == 1 ? " Teil" : " Teilen") + " fertig";
    }

    @Override
    public int crew() {
        return Math.clamp(count / 110, 3, 12);
    }

    @Override
    public int duration() {
        return Math.clamp(count * 2, 300, 4800);
    }
}
