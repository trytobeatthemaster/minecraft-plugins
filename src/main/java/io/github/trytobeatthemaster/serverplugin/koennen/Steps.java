package io.github.trytobeatthemaster.serverplugin.koennen;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;

final class Steps extends Ability {
    Steps(SkillsModule module) {
        super(module, Talent.FUSS);
    }

    private final NamespacedKey key = new NamespacedKey(module.plugin, "leichter_fuss");

    @Override
    void second(Player player, Session session) {
        var feet = player.getLocation().getBlock();
        Material floor = player.getLocation().subtract(0, .1, 0).getBlock().getType();
        boolean path = floor == Material.DIRT_PATH || Tag.SNOW.isTagged(floor) || feet.getType() == Material.SNOW;
        var speed = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (!path || session.fighting() || player.getCombatTracker().isInCombat() || !player.isOnGround()) {
            clear(player);
        } else if (speed != null && speed.getModifier(key) == null) {
            speed.addTransientModifier(new AttributeModifier(key, .05, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void hurt(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player player) {
            clear(player);
        }
        if (event.getDamageSource().getCausingEntity() instanceof Player player) {
            clear(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void target(EntityTargetLivingEntityEvent event) {
        if (event.getEntity() instanceof Enemy && event.getTarget() instanceof Player player) {
            clear(player);
        }
    }

    @Override
    void clear(Player player) {
        var speed = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(key) != null) {
            speed.removeModifier(key);
        }
    }
}
