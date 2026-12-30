package io.github.trytobeatthemaster.serverplugin.schneeball;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

/** Waffen, die mehrere Schneebälle auf einmal abfeuern und danach abkühlen müssen. */
enum Weapon {
    BOGEN("Schneebogen", "Voll spannen: 3 schnelle Bälle auf einmal", Material.BOW, 3, 0.035, 2.8, 40),
    FLINTE("Schneeflinte", "Rechtsklick: 7 Bälle auf einmal, stark aus der Nähe", Material.BREEZE_ROD, 7, 0.11, 1.7, 80);

    final Material material;
    final int balls;
    final double spread;
    final double speed;
    final int cooldownTicks;
    private final String title;
    private final String description;

    Weapon(String title, String description, Material material, int balls, double spread, double speed, int cooldownTicks) {
        this.title = title;
        this.description = description;
        this.material = material;
        this.balls = balls;
        this.spread = spread;
        this.speed = speed;
        this.cooldownTicks = cooldownTicks;
    }

    ItemStack item() {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.displayName(Component.text(title, NamedTextColor.AQUA, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Component.text(description, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
            meta.setUnbreakable(true);
            if (this == BOGEN) {
                meta.addEnchant(Enchantment.INFINITY, 1, true); // ein Pfeil reicht für die ganze Runde
            }
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_UNBREAKABLE);
        });
        return item;
    }
}
