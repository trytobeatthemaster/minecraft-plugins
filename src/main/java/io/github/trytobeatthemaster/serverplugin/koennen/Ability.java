package io.github.trytobeatthemaster.serverplugin.koennen;

import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

abstract class Ability implements Listener {
    final SkillsModule module;
    final Talent talent;

    Ability(SkillsModule module, Talent talent) {
        this.module = module;
        this.talent = talent;
    }

    boolean active(Player player) {
        Session session = module.playing(player);
        return session != null && session.progress.learned.contains(talent);
    }

    void second(Player player, Session session) { }

    void clear(Player player) { }
}
