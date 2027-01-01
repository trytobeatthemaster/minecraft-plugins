package io.github.trytobeatthemaster.serverplugin.koennen;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

final class North extends Ability {
    North(SkillsModule module) {
        super(module, Talent.NORDEN);
    }

    private static final String[] DIRECTIONS = {"Süden", "Südwesten", "Westen", "Nordwesten", "Norden", "Nordosten", "Osten", "Südosten"};

    @Override
    void second(Player player, Session session) {
        long time = player.getWorld().getTime();
        if (time >= 13000 && time <= 23000 && player.isSneaking() && session.still && player.isOnGround()
            && player.getPitch() < -60) {
            player.sendActionBar(Component.text(DIRECTIONS[Math.floorMod(Math.round(player.getYaw() / 45), 8)]));
        }
    }
}
