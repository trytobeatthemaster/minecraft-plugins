package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Show;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;

/** Spielt ein {@link Show} ab: Gegenstand, Haltung, Klang und Partikel. */
final class Performance {

    private static final int SOUND_TICKS = 50;
    private static final int PARTICLE_TICKS = 8;
    private static final float VOLUME = 0.35f;

    private final Stagehand hand;
    private final Show show;
    private final Material prop;
    private final Material then;
    /** Wo Partikel erscheinen, null vor seinem Gesicht */
    private Location at;
    private final Sound sound;
    private final Particle particle;
    private int nextSound;
    private int nextParticle;

    Performance(Stagehand hand, Show show) {
        this.hand = hand;
        this.show = show;
        prop = material(show.prop());
        then = show.then() == null ? prop : material(show.then());
        sound = show.sound() == null ? null : Registry.SOUNDS.get(NamespacedKey.minecraft(show.sound()));
        particle = show.particle() == null ? null : Registry.PARTICLE_TYPE.get(NamespacedKey.minecraft(show.particle()));
    }

    private static Material material(String name) {
        return name == null ? null : Material.matchMaterial(name);
    }

    Performance at(Location at) {
        this.at = at;
        return this;
    }

    Material prop() {
        return prop;
    }

    /** Auf dem Weg: Was er mitbringt, sieht man schon. */
    void carry() {
        if (show.carried()) {
            hand.hold(prop);
        }
    }

    /** Einmal kräftig, zum Beispiel am Ende. */
    void burst() {
        if (particle != null) {
            hand.particles(particle, 6, at);
        }
    }

    void tick() {
        tick(false);
    }

    /** @param late zweite Hälfte */
    void tick(boolean late) {
        hand.hold(late ? then : prop);
        if (show.pose() != null) {
            hand.pose(show.pose());
        }
        int now = Bukkit.getCurrentTick();
        if (sound != null && now >= nextSound) {
            nextSound = now + SOUND_TICKS + now % 17;
            hand.sound(sound, VOLUME, 0.9f + now % 5 * 0.05f);
        }
        if (particle != null && now >= nextParticle) {
            nextParticle = now + PARTICLE_TICKS;
            hand.particles(particle, 3, at);
        }
    }
}
