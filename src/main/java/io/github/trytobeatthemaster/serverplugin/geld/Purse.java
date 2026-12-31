package io.github.trytobeatthemaster.serverplugin.geld;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.welten.Mode;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

/**
 * Geldbörse eines Spielers, der gerade da ist: bucht und sagt es ihm immer auf dieselbe Weise.
 * Andere Module nehmen diese Klasse, dann brauchen sie keine eigenen Meldungen. Nur im Haupt-Thread.
 */
public final class Purse {

    private static final long HINT_PAUSE_MILLIS = 20_000;

    private final Bank bank;
    private final Map<UUID, Long> lastHints = new HashMap<>();

    Purse(Bank bank) {
        this.bank = bank;
    }

    /** Konten ohne Rückmeldung an den Spieler, auch für Leute, die offline sind. */
    public Bank bank() {
        return bank;
    }

    /** In der Kreativwelt und im Kreativmodus wird nur ausprobiert: ansehen geht, buchen nicht. */
    public static boolean isResting(Player player) {
        return !SurvivalWorld.isSurvival(player);
    }

    /** Was jemand dann zu lesen bekommt. */
    static Component resting(Player player) {
        return Mode.of(player.getWorld()) == Mode.SURVIVAL
            ? info("Im Kreativmodus ruht dein Konto. Sobald du wieder normal spielst, geht es weiter.")
            : info("Taler gibt es nur in der Survival-Welt, hier ruht dein Konto. ").append(link("[Hingehen]", "/survival"));
    }

    public long balance(Player player) {
        return bank.balance(player.getUniqueId());
    }

    public long leftToday(Player player, Source source) {
        return bank.leftToday(player.getUniqueId(), source);
    }

    /** Erst bezahlen, dann die Ware geben. false: Es wurde nichts bezahlt, warum, weiß der Spieler dann schon. */
    public boolean pay(Player player, long price, String what) {
        if (isResting(player)) {
            player.sendMessage(resting(player));
            return false;
        }
        if (!bank.withdraw(player.getUniqueId(), price, what)) {
            tooLittle(player, price);
            return false;
        }
        if (price > 0) {
            show(player, -price);
            sound(player, Sound.BLOCK_CHAIN_PLACE, 1.4f);
        }
        return true;
    }

    /** Gibt höchstens so viel, wie die Quelle heute noch hergibt, und sagt, wie viel das war. Wer nur ausprobiert, bekommt nichts. */
    public long earn(Player player, Source source, long amount, String what) {
        if (isResting(player)) {
            return 0;
        }
        long paid = bank.earn(player.getUniqueId(), source, amount, what);
        if (paid > 0) {
            show(player, paid);
            sound(player, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.3f);
        } else if (amount > 0) {
            player.sendActionBar(Component.text(source.title() + ": Das Tageslimit ist erreicht, morgen gibt es wieder Taler.",
                NamedTextColor.GRAY));
        }
        return paid;
    }

    /** Für Pfand und Erstattungen, also Geld, das der Spieler vorher ausgegeben hat. */
    public void refund(Player player, long amount, String what) {
        bank.deposit(player.getUniqueId(), amount, what);
        if (amount > 0) {
            show(player, amount);
            sound(player, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.3f);
        }
    }

    /** name: wie der Empfänger gerade heißt. */
    boolean send(Player from, UUID to, String name, long amount) {
        if (isResting(from)) {
            from.sendMessage(resting(from));
            return false;
        }
        if (!bank.transfer(from.getUniqueId(), to, amount, "An " + name, "Von " + from.getName())) {
            tooLittle(from, amount);
            return false;
        }
        tell(from, name + " bekommt " + Taler.format(amount) + " von dir.");
        show(from, -amount);
        sound(from, Sound.BLOCK_CHAIN_PLACE, 1.4f);
        Player target = Bukkit.getPlayer(to);
        if (target != null) {
            tell(target, from.getName() + " schickt dir " + Taler.format(amount) + ".");
            show(target, amount);
            sound(target, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.3f);
        }
        return true;
    }

    private void tooLittle(Player player, long price) {
        String missing = "Dafür fehlen dir noch " + Taler.format(price - balance(player)) + ".";
        player.sendActionBar(Component.text(missing, NamedTextColor.YELLOW));
        sound(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f);
        long now = System.currentTimeMillis();
        if (now - lastHints.getOrDefault(player.getUniqueId(), 0L) > HINT_PAUSE_MILLIS) {
            lastHints.put(player.getUniqueId(), now);
            player.sendMessage(info(missing + " Taler bekommst du fürs Verkaufen, für Entdeckungen und jeden Tag zur Begrüßung. ")
                .append(link("[Verkaufen]", "/taler verkaufen")).append(Component.space()).append(link("[Konto]", "/taler")));
        }
    }

    void forget(Player player) {
        lastHints.remove(player.getUniqueId());
    }

    private void show(Player player, long amount) {
        player.sendActionBar(Component.text(Taler.signed(amount), amount > 0 ? NamedTextColor.GREEN : NamedTextColor.GOLD)
            .append(Component.text("   Stand: " + Taler.format(balance(player)), NamedTextColor.GRAY)));
    }

    private static void sound(Player player, Sound sound, float pitch) {
        player.playSound(player, sound, SoundCategory.PLAYERS, 0.5f, pitch);
    }

    static void tell(Player player, String text) {
        player.sendMessage(info(text));
    }

    static Component info(String text) {
        return Component.text("✪ ", NamedTextColor.GOLD).append(Component.text(text, NamedTextColor.WHITE));
    }

    static Component link(String text, String command) {
        return Component.text(text, NamedTextColor.GREEN, TextDecoration.BOLD).clickEvent(ClickEvent.runCommand(command));
    }
}
