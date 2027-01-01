package io.github.trytobeatthemaster.serverplugin.siedlung.lager;

import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Good;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.bukkit.Material;

/** Woraus eine Last besteht, wenn Spieler sie bringen, und was es dafür gibt. */
public enum Load {
    HOLZ(Good.HOLZ, 8, "Stämme", Material.SPRUCE_LOG, logs()),
    STEIN(Good.STEIN, 16, "Steine", Material.COBBLESTONE, EnumSet.of(Material.COBBLESTONE, Material.STONE, Material.COBBLED_DEEPSLATE,
        Material.DEEPSLATE, Material.ANDESITE, Material.DIORITE, Material.GRANITE, Material.TUFF)),
    WOLLE(Good.WOLLE, 8, "Wolle", Material.WHITE_WOOL, ending("_WOOL")),
    METALL(Good.METALL, 4, "Eisenbarren", Material.IRON_INGOT, EnumSet.of(Material.IRON_INGOT));

    /** So viele Lasten je Spieler und Dorftag, gebracht und getragen zusammen */
    public static final int PER_DAY = 6;
    /** Taler je Last */
    public static final int REWARD = 4;

    private final Good good;
    private final int items;
    private final String title;
    private final Material icon;
    private final Set<Material> materials;

    Load(Good good, int items, String title, Material icon, Set<Material> materials) {
        this.good = good;
        this.items = items;
        this.title = title;
        this.icon = icon;
        this.materials = Collections.unmodifiableSet(materials);
    }

    private static Set<Material> logs() {
        return ending("_LOG");
    }

    private static Set<Material> ending(String end) {
        Set<Material> found = EnumSet.noneOf(Material.class);
        Stream.of(Material.values()).filter(material -> material.name().endsWith(end) && !material.name().startsWith("LEGACY_"))
            .forEach(found::add);
        return found;
    }

    public static Optional<Load> of(Good good) {
        return Stream.of(values()).filter(load -> load.good == good).findFirst();
    }

    public Good good() {
        return good;
    }

    /** So viele Gegenstände sind eine Last. */
    public int items() {
        return items;
    }

    /** "8 Stämme". */
    public String text() {
        return items + " " + title;
    }

    public Material icon() {
        return icon;
    }

    public Set<Material> materials() {
        return materials;
    }
}
