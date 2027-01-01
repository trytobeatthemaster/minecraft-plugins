package io.github.trytobeatthemaster.serverplugin.koennen;

import io.github.trytobeatthemaster.serverplugin.wald.WaldModule;
import net.kyori.adventure.text.Component;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

final class Saplings extends Ability {
    Saplings(SkillsModule module) {
        super(module, Talent.SETZLING);
    }

    @Override
    void second(Player player, Session session) {
        var bag = player.getInventory();
        if (!player.isSneaking() || !Tag.SAPLINGS.isTagged(bag.getItemInMainHand().getType())
            && !Tag.SAPLINGS.isTagged(bag.getItemInOffHand().getType())) {
            return;
        }
        Block target = player.getTargetBlockExact(6);
        if (target != null && Tag.SAPLINGS.isTagged(target.getType())) {
            String text = WaldModule.outlook(target);
            if (text != null) {
                player.sendActionBar(Component.text(text));
            }
        }
    }
}
