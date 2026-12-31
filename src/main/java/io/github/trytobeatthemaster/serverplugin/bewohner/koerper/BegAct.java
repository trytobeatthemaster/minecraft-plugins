package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/** Große Augen vor jemandem mit Keks. Nimmt nichts, das Schenken gehört zum Gespräch. */
final class BegAct implements Body.Act {

    private static final int HOP_TICKS = 34;

    private final Resident child;
    private final Choice choice;
    private final Scene scene;
    private final Stagehand hand;
    private final Player player;
    private int since = -1;
    private int hopAt;

    BegAct(Resident child, Choice choice, Scene scene) {
        this.child = child;
        this.choice = choice;
        this.scene = scene;
        hand = child.hand();
        player = Sights.cookie(child).orElse(null);
    }

    @Override
    public Body.Status tick() {
        if (player == null || !player.isValid() || player.getWorld() != child.villager().getWorld()) {
            return Body.Status.failed(Reason.TARGET_GONE);
        }
        int now = Bukkit.getCurrentTick();
        if (!Sights.holdsCookie(player) || since >= 0 && now - since >= choice.deed().ticks()) {
            child.villager().shakeHead();
            return Body.Status.DONE;
        }
        hand.lookAt(player);
        Body.Status way = hand.approach(player.getLocation(), 2.5, 0.65);
        if (way != null) {
            return way.finished() ? Body.Status.DONE : way;
        }
        if (since < 0) {
            since = now;
            hand.sound(Sound.ENTITY_VILLAGER_AMBIENT, 0.5f, 1.6f);
            scene.voice().line(child.mind(), choice.deed()).ifPresent(line -> hand.say(child.mind().name(), line));
        }
        if (now >= hopAt) {
            hopAt = now + HOP_TICKS;
            hand.hop();
        }
        return Body.Status.RUNNING;
    }
}
