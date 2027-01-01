package io.github.trytobeatthemaster.serverplugin.pokern;

import org.bukkit.Material;

/** Worum es an einem Abend geht. Nur zum Ansehen, niemand kann etwas davon bekommen. */
enum Stake {
    KEKSE(Material.COOKIE, "Kekse", "Keks", "Kekse", true),
    KOHLE(Material.COAL, "Kohle", "Stück Kohle", "Stück Kohle", true),
    KNOEPFE(Material.BIRCH_BUTTON, "Knöpfe", "Knopf", "Knöpfe", false);

    private final Material item;
    private final String title;
    private final String one;
    private final String many;
    private final boolean flat;

    Stake(Material item, String title, String one, String many, boolean flat) {
        this.item = item;
        this.title = title;
        this.one = one;
        this.many = many;
        this.flat = flat;
    }

    Material item() {
        return item;
    }

    /** Ein Bild, das man hinlegen muss, sonst stünde es hochkant. */
    boolean flat() {
        return flat;
    }

    String title() {
        return title;
    }

    String count(int amount) {
        return amount + " " + (amount == 1 ? one : many);
    }
}
