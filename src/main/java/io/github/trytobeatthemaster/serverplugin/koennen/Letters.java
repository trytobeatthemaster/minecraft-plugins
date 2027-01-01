package io.github.trytobeatthemaster.serverplugin.koennen;

import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerFishEvent;

final class Letters extends Ability {
    Letters(SkillsModule module) {
        super(module, Talent.POST);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void catchFish(PlayerFishEvent event) {
        Player player = event.getPlayer();
        var random = ThreadLocalRandom.current();
        if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH && active(player) && random.nextInt(50) == 0) {
            Progress progress = module.playing(player).progress;
            if (progress.letter(Instant.now())) {
                module.save(player.getUniqueId(), progress);
                String line = Texts.LETTERS.get(random.nextInt(Texts.LETTERS.size()));
                player.sendMessage(Component.text(Texts.get("post") + "  ", NamedTextColor.AQUA)
                    .append(Component.text(line, NamedTextColor.WHITE)));
            }
        }
    }
}
