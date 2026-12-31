package io.github.trytobeatthemaster.serverplugin.weihnachten;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import java.util.UUID;
import java.util.function.Function;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Donkey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Rabbit;
import org.bukkit.entity.Sheep;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;

/**
 * Stellt Weihnachtsmann, Wichtel und Tiere auf.
 *
 * @param skins liefert die Textur zu einem Weihnachtsskin, null wenn es sie nicht gibt
 */
record Figures(Function<String, ProfileProperty> skins) {

    void spawn(Area area, Plan.Actor actor, int x, int y, int z) {
        Location spot = new Location(area.world(), x + actor.pos().x() + 0.5, y + actor.pos().y(),
            z + actor.pos().z() + 0.5, actor.yaw(), 0);
        // Nach einem Absturz wird ein Bau noch einmal eingerichtet, dann können die Figuren schon da sein
        if (area.region() instanceof World world
            && !world.getNearbyEntities(spot, 0.5, 0.5, 0.5, Figures::isFigure).isEmpty()) {
            return;
        }
        switch (actor.figure()) {
            case SANTA -> person(area, spot, "weihnachtsmann", "Weihnachtsmann", "Ho ho ho!", Color.fromRGB(0xB3202A));
            case ELF -> person(area, spot, "wichtel", "Wichtel", "hat viel zu tun", Color.fromRGB(0x2E8B3A));
            case SHEEP -> animal(area, spot, Sheep.class);
            case COW -> animal(area, spot, Cow.class);
            case DONKEY -> animal(area, spot, Donkey.class);
            case RABBIT -> animal(area, spot, Rabbit.class);
        }
    }

    private static boolean isFigure(Entity entity) {
        return entity instanceof Mannequin || entity instanceof Mob mob && !mob.hasAI();
    }

    private void person(Area area, Location spot, String skin, String name, String description, Color color) {
        area.region().spawn(spot, Mannequin.class, person -> {
            person.setImmovable(true);
            person.setInvulnerable(true);
            person.setPersistent(true);
            person.customName(Component.text(name, NamedTextColor.GOLD));
            person.setDescription(Component.text(description, NamedTextColor.GRAY));
            ProfileProperty texture = skins.apply(skin);
            if (texture != null) {
                PlayerProfile profile = Bukkit.createProfile(UUID.randomUUID());
                profile.setProperty(texture);
                person.setProfile(ResolvableProfile.resolvableProfile(profile));
            } else {
                dress(person.getEquipment(), color);
            }
        });
    }

    private static void dress(EntityEquipment equipment, Color color) {
        equipment.setHelmet(leather(Material.LEATHER_HELMET, color));
        equipment.setChestplate(leather(Material.LEATHER_CHESTPLATE, color));
        equipment.setLeggings(leather(Material.LEATHER_LEGGINGS, color));
        equipment.setBoots(leather(Material.LEATHER_BOOTS, Color.fromRGB(0x2B2B2B)));
    }

    private static ItemStack leather(Material material, Color color) {
        ItemStack item = new ItemStack(material);
        item.editMeta(LeatherArmorMeta.class, meta -> meta.setColor(color));
        return item;
    }

    /** Tiere bleiben als Teil der Szene stehen. */
    private static <T extends Mob> void animal(Area area, Location spot, Class<T> type) {
        area.region().spawn(spot, type, animal -> {
            animal.setPersistent(true);
            animal.setAI(false);
        });
    }
}
