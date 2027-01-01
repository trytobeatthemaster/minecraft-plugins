package io.github.trytobeatthemaster.serverplugin.rauchen;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import java.util.Arrays;
import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Zigarette und Schachtel als Gegenstände. Grundlage ist der Prüfungsschlüssel: Mit ihm lässt sich nichts bauen,
 * verbrennen oder verkaufen, und Tresore nehmen ihn mit eigenen Daten nicht an. Ohne Paket gelten die Vanilla-Modelle.
 */
public final class Cigarettes {

    static final int DRAWS = 6;
    static final int PER_PACK = 8;
    private static final Material BASE = Material.TRIAL_KEY;
    private static final Key LOOK = Key.key("minecraft:end_rod");
    private static final Key PACK_LOOK = Key.key("minecraft:red_shulker_box");
    private static final float DRAW_SECONDS = 1.6f;

    private final NamespacedKey drawsKey;
    private final NamespacedKey litKey;
    private final NamespacedKey packKey;
    private final NamespacedKey rollRecipe;
    private final NamespacedKey packRecipe;

    Cigarettes(Plugin plugin) {
        drawsKey = new NamespacedKey(plugin, "zigarette");
        litKey = new NamespacedKey(plugin, "zigarette_brennt");
        packKey = new NamespacedKey(plugin, "zigarettenschachtel");
        rollRecipe = new NamespacedKey(plugin, "zigarette");
        packRecipe = new NamespacedKey(plugin, "zigarettenschachtel");
    }

    // ------------------------------------------------------------ Gegenstände

    /** Volle Schachtel, auch für Händler und Automaten. */
    public ItemStack pack() {
        return pack(PER_PACK);
    }

    ItemStack pack(int left) {
        ItemStack pack = item("Schachtel Zigaretten", NamedTextColor.RED, PACK_LOOK, "Noch " + left + " Stück",
            "Rechtsklick nimmt eine heraus", "Rauchen gefährdet die Regeneration");
        pack.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        pack.editPersistentDataContainer(data -> data.set(packKey, PersistentDataType.INTEGER, left));
        return pack;
    }

    public ItemStack cigarette() {
        return cigarette(DRAWS, false);
    }

    ItemStack cigarette(int draws, boolean lit) {
        ItemStack cigarette = item(lit ? "Brennende Zigarette" : draws < DRAWS ? "Angerauchte Zigarette" : "Zigarette",
            NamedTextColor.WHITE, LOOK, draws == 1 ? "Noch ein Zug" : "Noch " + draws + " Züge",
            lit ? "Rechtsklick halten zum Ziehen" : "Rechtsklick zum Anzünden",
            lit ? "Schleichen macht Rauchringe" : "Feuer: Feuerzeug, Fackel, Lagerfeuer oder ein Raucher");
        cigarette.editPersistentDataContainer(data -> {
            data.set(drawsKey, PersistentDataType.INTEGER, draws);
            if (lit) {
                data.set(litKey, PersistentDataType.BOOLEAN, true);
            }
        });
        if (lit) {
            cigarette.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
            cigarette.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            // Wie beim Bockshorn geht die Hand zum Mund, das sehen auch die anderen
            cigarette.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable().consumeSeconds(DRAW_SECONDS)
                .animation(ItemUseAnimation.TOOT_HORN).hasConsumeParticles(false)
                .sound(Key.key("minecraft:intentionally_empty")).build());
        }
        return cigarette;
    }

    private static ItemStack item(String name, NamedTextColor color, Key look, String... lore) {
        ItemStack item = ItemStack.of(BASE);
        item.setData(DataComponentTypes.ITEM_NAME, Component.text(name, color));
        item.setData(DataComponentTypes.ITEM_MODEL, look);
        List<Component> lines = Arrays.stream(lore).<Component>map(line ->
            Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)).toList();
        item.setData(DataComponentTypes.LORE, ItemLore.lore(lines));
        return item;
    }

    /** Züge, die noch drin sind, 0 wenn es keine Zigarette ist. */
    int draws(ItemStack item) {
        return item == null || item.isEmpty() ? 0
            : item.getPersistentDataContainer().getOrDefault(drawsKey, PersistentDataType.INTEGER, 0);
    }

    boolean lit(ItemStack item) {
        return item != null && !item.isEmpty() && item.getPersistentDataContainer().has(litKey);
    }

    /** Zigaretten in der Schachtel, 0 wenn es keine Schachtel ist. */
    int packed(ItemStack item) {
        return item == null || item.isEmpty() ? 0
            : item.getPersistentDataContainer().getOrDefault(packKey, PersistentDataType.INTEGER, 0);
    }

    // ---------------------------------------------------------------- Rezepte

    /** Einzeln gedreht aus Papier und Laub, als Schachtel mit Wolle für die Filter günstiger. */
    void addRecipes() {
        ShapelessRecipe roll = new ShapelessRecipe(rollRecipe, cigarette());
        roll.addIngredient(Material.PAPER).addIngredient(Material.LEAF_LITTER);
        ShapedRecipe pack = new ShapedRecipe(packRecipe, pack());
        pack.shape("PPP", "LLL", "PWP");
        pack.setIngredient('P', Material.PAPER);
        pack.setIngredient('L', Material.LEAF_LITTER);
        pack.setIngredient('W', new RecipeChoice.MaterialChoice(Tag.WOOL));
        removeRecipes();
        Bukkit.addRecipe(roll);
        Bukkit.addRecipe(pack, true);
        Bukkit.getOnlinePlayers().forEach(this::discover);
    }

    void removeRecipes() {
        // Beim Ändern von Rezepten liest Paper die Fortschritte aller Spieler neu ein und verwirft, was noch nicht gespeichert ist
        Bukkit.savePlayers();
        Bukkit.removeRecipe(rollRecipe);
        Bukkit.removeRecipe(packRecipe, true);
    }

    void discover(Player player) {
        player.discoverRecipes(List.of(rollRecipe, packRecipe));
    }
}
