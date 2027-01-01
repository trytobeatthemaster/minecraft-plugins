package io.github.trytobeatthemaster.serverplugin.koennen;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.meta.Damageable;

final class Repair extends Ability {
    Repair(SkillsModule module) {
        super(module, Talent.AMBOSS);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void prepare(PrepareAnvilEvent event) {
        var view = event.getView();
        var first = view.getTopInventory().getFirstItem();
        var result = event.getResult();
        if (view.getPlayer() instanceof Player player && active(player) && view.getRepairCost() > 1
            && first != null && result != null && first.getType() == result.getType()
            && first.getItemMeta() instanceof Damageable before && result.getItemMeta() instanceof Damageable after
            && after.getDamage() < before.getDamage()) {
            view.setRepairCost(view.getRepairCost() - 1);
        }
    }
}
