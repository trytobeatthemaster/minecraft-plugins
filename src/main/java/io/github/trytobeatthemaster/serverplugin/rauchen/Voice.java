package io.github.trytobeatthemaster.serverplugin.rauchen;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Lässt Figuren reden: Sprechblase und Stimme zusammen. In einer Gegend redet immer nur eine. */
public interface Voice {

    /** false, wenn niemand nah genug ist oder in der Nähe gerade jemand spricht. Dann bleibt es still. */
    boolean say(LivingEntity speaker, Saying saying);

    /** Husten für alle, die es nicht schon mit der Stimme hören. */
    void cough(LivingEntity speaker);

    /** Bricht ab, was diese Figur gerade sagt. */
    void hush(LivingEntity speaker);

    /** Dieser Spieler hat das Ressourcenpaket mit den Stimmen geladen oder nicht mehr. */
    void pack(Player player, boolean loaded);
}
