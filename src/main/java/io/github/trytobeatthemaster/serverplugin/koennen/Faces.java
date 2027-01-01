package io.github.trytobeatthemaster.serverplugin.koennen;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;

final class Faces extends Ability {
    Faces(SkillsModule module) {
        super(module, Talent.AUGE);
    }

    @Override
    void second(Player player, Session session) {
        var residents = module.village.residents();
        if (residents != null && player.getTargetEntity(10) instanceof Villager villager) {
            residents.of(villager).filter(Resident::alive).ifPresent(resident -> {
                var deed = resident.deed();
                Component task = deed != null ? Component.text(deed.title())
                    : Component.translatable(villager.getProfession().translationKey());
                player.sendActionBar(Component.text(resident.mind().name() + "  ").append(task));
            });
        }
    }
}
