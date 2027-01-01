package io.github.trytobeatthemaster.serverplugin.rauchen;

import io.github.trytobeatthemaster.serverplugin.kreaturen.Bubbles;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Layer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Wer das Paket nicht hat, hört statt der Stimme das übliche Brummen der Dorfbewohner oder ein Husten. */
final class VillagerVoice implements Voice {

    private static final int RANGE = 16;
    /** So weit sieht man Sprechblasen */
    private static final int BUBBLE_RANGE = 12;

    private record Speech(UUID speaker, Location spot, Saying saying, int until) {
    }

    private final Bubbles bubbles;
    private final List<Speech> speeches = new ArrayList<>();
    private final Set<UUID> packs = new HashSet<>();

    VillagerVoice(Bubbles bubbles) {
        this.bubbles = bubbles;
    }

    @Override
    public boolean say(LivingEntity speaker, Saying saying) {
        int now = Bukkit.getCurrentTick();
        Location spot = speaker.getLocation();
        if (spot.getNearbyPlayers(BUBBLE_RANGE).isEmpty()) {
            return false;
        }
        speeches.removeIf(speech -> now >= speech.until);
        // Doppelte Reichweite, sonst hörte jemand in der Mitte zwei auf einmal
        if (speeches.stream().anyMatch(speech -> speech.spot.getWorld() == spot.getWorld()
            && speech.spot.distanceSquared(spot) < 4 * RANGE * RANGE)) {
            return false;
        }
        speeches.add(new Speech(speaker.getUniqueId(), spot, saying, now + saying.ticks()));
        // Hat ihn ein Spieler benannt, steht der Name dabei
        Component name = speaker.customName();
        bubbles.announce(speaker, Layer.EVERYDAY,
            name == null ? null : PlainTextComponentSerializer.plainText().serialize(name), saying.text(), saying.ticks());
        for (Player player : near(spot)) {
            if (packs.contains(player.getUniqueId())) {
                player.playSound(speaker, saying.sound(), SoundCategory.VOICE, 1, 1);
            }
        }
        // Beginnt er mit Husten, kommt das gleich aus cough
        if (!saying.coughs() || saying.speech().cough().from() > 0) {
            substitute(speaker, Sound.ENTITY_VILLAGER_AMBIENT);
        }
        return true;
    }

    @Override
    public void cough(LivingEntity speaker) {
        substitute(speaker, Sound.ENTITY_PANDA_PRE_SNEEZE);
    }

    private void substitute(LivingEntity speaker, Sound sound) {
        float pitch = ThreadLocalRandom.current().nextFloat(0.85f, 1.05f);
        for (Player player : near(speaker.getLocation())) {
            if (!packs.contains(player.getUniqueId())) {
                player.playSound(speaker, sound, SoundCategory.VOICE, 0.7f, pitch);
            }
        }
    }

    @Override
    public void hush(LivingEntity speaker) {
        for (Speech speech : List.copyOf(speeches)) {
            if (speech.speaker.equals(speaker.getUniqueId())) {
                speeches.remove(speech);
                near(speech.spot).stream().filter(player -> packs.contains(player.getUniqueId()))
                    .forEach(player -> player.stopSound(speech.saying.sound(), SoundCategory.VOICE));
            }
        }
    }

    @Override
    public void pack(Player player, boolean loaded) {
        if (loaded) {
            packs.add(player.getUniqueId());
        } else {
            packs.remove(player.getUniqueId());
        }
    }

    private static Collection<Player> near(Location spot) {
        return spot.getWorld().getNearbyPlayers(spot, RANGE);
    }
}
