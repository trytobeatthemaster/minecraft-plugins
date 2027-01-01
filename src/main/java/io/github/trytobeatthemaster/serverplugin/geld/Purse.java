package io.github.trytobeatthemaster.serverplugin.geld;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.welten.Mode;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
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
    private static final long SHOW_MILLIS = 3_000;
    static final Component CLOSED = info("Die Bank hat gerade geschlossen, dein Geld ist sicher. Sag bitte einem Admin Bescheid.");

    private final Bank bank;
    private final BooleanSupplier closed;
    private final Map<UUID, Long> lastHints = new HashMap<>();
    private final Map<UUID, Long> lastShown = new HashMap<>();

    /** closed: Die Konten sind nicht lesbar, dann wird nichts gebucht. */
    Purse(Bank bank, BooleanSupplier closed) {
        this.bank = bank;
        this.closed = closed;
    }

    /** Konten ohne Rückmeldung an den Spieler, auch für Leute, die offline sind. */
    public Bank bank() {
        return bank;
    }

    /** Es gibt gerade keine Konten. Dann nichts verkaufen, annehmen oder auszahlen. */
    public boolean isClosed() {
        return closed.getAsBoolean();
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

    /** Warum gerade nichts gebucht werden kann, sonst null. */
    Component refusal(Player player) {
        return isClosed() ? CLOSED : isResting(player) ? resting(player) : null;
    }

    public long balance(Player player) {
        return bank.balance(player.getUniqueId());
    }

    public long leftToday(Player player, Source source) {
        return isClosed() ? 0 : bank.leftToday(player.getUniqueId(), source);
    }

    /** Vor einer Nachfrage oder einem Textfeld aufrufen. false: Es geht nicht, warum, weiß der Spieler dann schon. */
    boolean canPay(Player player, long price) {
        Component refusal = refusal(player);
        if (refusal != null) {
            player.sendMessage(refusal);
        } else if (balance(player) < price) {
            tooLittle(player, price);
        } else {
            return true;
        }
        return false;
    }

    /** Erst bezahlen, dann die Ware geben. false: Es wurde nichts bezahlt, warum, weiß der Spieler dann schon. */
    public boolean pay(Player player, long price, String what) {
        if (!canPay(player, price) || !bank.withdraw(player.getUniqueId(), price, what)) {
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
        if (refusal(player) != null) {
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

    /** Einsatz bei einem Glücksspiel. false: Es wurde nichts bezahlt, warum, weiß der Spieler dann schon. Den Gewinn zeigt das Spiel selbst. */
    public boolean stake(Player player, long amount, String game) {
        return canPay(player, amount) && bank.play(player.getUniqueId(), -amount, game);
    }

    /** Gewinn oder zurückgenommener Einsatz, auch für Leute, die inzwischen offline sind. Nur für Geld, das über {@link #stake} kam. */
    public void payOut(UUID id, long amount, String game) {
        bank.play(id, amount, game);
    }

    /** name: wie der Empfänger gerade heißt. */
    boolean send(Player from, UUID to, String name, long amount) {
        if (!canPay(from, amount)
            || !bank.transfer(from.getUniqueId(), to, amount, "An " + name, "Von " + from.getName())) {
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
        bar(player, Component.text(missing(player, price), NamedTextColor.YELLOW));
        sound(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f);
        explainEarning(player, price);
    }

    private String missing(Player player, long price) {
        return "Dafür fehlen dir noch " + Taler.format(price - balance(player)) + ".";
    }

    /** Sagt jemandem, dem Geld für etwas fehlt, wie er daran kommt. Nicht öfter als alle 20 Sekunden. */
    public void explainEarning(Player player, long price) {
        long now = System.currentTimeMillis();
        if (now - lastHints.getOrDefault(player.getUniqueId(), 0L) > HINT_PAUSE_MILLIS) {
            lastHints.put(player.getUniqueId(), now);
            player.sendMessage(info(missing(player, price) + " Taler bekommst du fürs Verkaufen, für Entdeckungen und jeden Tag zur Begrüßung. ")
                .append(link("[Verkaufen]", "/taler verkaufen")).append(Component.space()).append(link("[Konto]", "/taler")));
        }
    }

    void forget(Player player) {
        lastHints.remove(player.getUniqueId());
        lastShown.remove(player.getUniqueId());
    }

    private void show(Player player, long amount) {
        bar(player, Component.text(Taler.signed(amount), amount > 0 ? NamedTextColor.GREEN : NamedTextColor.GOLD)
            .append(Component.text("   Stand: " + Taler.format(balance(player)), NamedTextColor.GRAY)));
    }

    private void bar(Player player, Component text) {
        lastShown.put(player.getUniqueId(), System.currentTimeMillis());
        player.sendActionBar(text);
    }

    /** Steht gerade eine Buchung in der Aktionsleiste? Dann nicht überschreiben. */
    public boolean isShowing(Player player) {
        return System.currentTimeMillis() - lastShown.getOrDefault(player.getUniqueId(), 0L) < SHOW_MILLIS;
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
