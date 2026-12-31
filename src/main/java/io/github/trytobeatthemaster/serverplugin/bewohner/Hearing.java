package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.auftrag.Assignment;
import io.github.trytobeatthemaster.serverplugin.auftrag.Rank;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.AttendAct;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Bubbles;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Layer;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Was Spieler zu Bewohnern sagen und umgekehrt. Sagt jemand einem Bewohner seine Worte vor, geht der Satz an den
 * {@link Prompter}, sonst antwortet er selbst.
 */
public final class Hearing implements Listener {

    /** Ein offenes Gesprächsfenster. Dort steht auch, was er in einem Auftrag sagt. */
    public interface Window {

        Window NONE = new Window() {
            @Override
            public boolean open(Resident resident, Player player) {
                return false;
            }

            @Override
            public void answer(Resident resident, Player player, String text) {
            }
        };

        boolean open(Resident resident, Player player);

        void answer(Resident resident, Player player, String text);
    }

    private static final int AUDIENCE = 16;
    private static final double EARSHOT = 5;
    private static final double TALK_REACH = 9;
    private static final int GAZE = 6;
    /** So lange bleibt er stehen, wenn er auf seine Worte wartet. */
    private static final int LISTEN_TICKS = 10 * 20;
    /** So lange hat ein Schritt des Auftrags Zeit, die Antwort zu geben, bevor er selbst etwas sagt. */
    private static final int OWN_AFTER = 30;
    private static final int REPLY_PAUSE = 5 * 20;
    /** Auch wer dauernd angesprochen wird, kommt irgendwann an. */
    private static final int LONGEST_PAUSE = 20 * 20;
    private static final int PAUSE_BREAK = 15 * 20;

    private final JavaPlugin plugin;
    private final Residents residents;
    private Prompter prompter = Prompter.NONE;
    private Window window = Window.NONE;
    private final Map<UUID, Integer> clicks = new HashMap<>();

    Hearing(JavaPlugin plugin, Residents residents) {
        this.plugin = plugin;
        this.residents = residents;
    }

    void setPrompter(Prompter prompter) {
        this.prompter = prompter;
    }

    public void setWindow(Window window) {
        this.window = window;
    }

    /** Möchte gerade nicht angesprochen werden. */
    public boolean resting(Player player) {
        return prompter.resting(player);
    }

    /** Was er außer seinem Alltag noch erzählen kann. */
    public List<String> knows(Resident resident, Player player) {
        return prompter.knows(player, resident.mind().key());
    }

    // ---------------------------------------------------------------- Zuhören

    /**
     * Einziger Weg für alles, was ein Spieler zu einem Bewohner sagt.
     *
     * @param text leer, wenn er ihn nur angesprochen hat
     * @param own  eigene Antwort, falls ihm niemand etwas vorsagt
     * @return true: Jemand sagt ihm vor, own läuft bei Bedarf später von selbst. false: jetzt selbst antworten
     */
    public boolean heard(Resident resident, Player player, String text, Runnable own) {
        if (!resident.alive() || resident.villager().isSleeping() || !counts(resident, player)) {
            return false;
        }
        ResidentPerformer performer = new ResidentPerformer(residents, resident);
        // Ein Auftrag geht weiter, egal wer ihm danach antwortet
        performer.addressed(player.getUniqueId());
        boolean waits = prompter.heard(player, performer, text, own);
        if (waits) {
            attend(resident, player, LISTEN_TICKS);
        }
        return waits;
    }

    /** Im Kreativmodus zählt es nur, wenn er dafür gerade eine Probe spielt. */
    private boolean counts(Resident resident, Player player) {
        Assignment order = resident.agenda.current();
        return residents.real().actor(player).isPresent()
            || order != null && order.probe() && residents.real().watches(player);
    }

    /** Im Auftrag oder mit vorgesagten Worten: Dann führt er kein Alltagsgespräch. */
    boolean engaged(Resident resident) {
        return resident.alive() && (resident.agenda.current() != null || prompter.plays(resident.mind().key()));
    }

    private boolean expected(Resident resident, Player player) {
        return prompter.expects(player, resident.mind().key());
    }

    /** Hört zu, bis jemand geantwortet hat. Wer im Auftrag ohnehin steht, macht einfach weiter. */
    private void attend(Resident resident, Player player, int ticks) {
        if (window.open(resident, player)) {
            return;
        }
        resident.partner = player;
        resident.partnerUntil = Bukkit.getCurrentTick() + ticks;
        if (resident.agenda.current() == null) {
            residents.take(resident, Priority.GESPRAECH, new AttendAct(resident.hand(), player, TALK_REACH,
                () -> Bukkit.getCurrentTick() < resident.partnerUntil), reason -> { });
        } else if (!resident.pausesForPartner && resident.body.moving() && Bukkit.getCurrentTick() >= resident.pauseAgainAt) {
            resident.pausesForPartner = true;
            resident.pauseAgainAt = Bukkit.getCurrentTick() + LONGEST_PAUSE;
        }
    }

    /** Für {@link Residents}: Unterbricht das Gespräch gerade seinen Auftrag. */
    boolean interrupts(Resident resident) {
        int now = Bukkit.getCurrentTick();
        if (resident.pausesForPartner && (now >= resident.partnerUntil || now >= resident.pauseAgainAt
            || !resident.partner.isValid() || resident.partner.getWorld() != resident.villager().getWorld())) {
            resident.pausesForPartner = false;
            resident.pauseAgainAt = now + PAUSE_BREAK;
        }
        return resident.pausesForPartner;
    }

    private void addressed(Resident resident, Player player, String text) {
        int before = resident.spokeAt;
        Runnable own = () -> answer(resident, player, text, before);
        if (!heard(resident, player, text, own)) {
            Bukkit.getScheduler().runTaskLater(plugin, own, OWN_AFTER);
        }
    }

    private void answer(Resident resident, Player player, String text, int before) {
        // Oft gehört ohnehin ein Satz zum Auftrag, dann bleibt der eigene weg
        if (!resident.alive() || resident.villager().isSleeping() || resident.spokeAt != before || !player.isValid()
            || Bukkit.getCurrentTick() < resident.replyAt) {
            return;
        }
        resident.replyAt = Bukkit.getCurrentTick() + REPLY_PAUSE;
        residents.voice().reply(resident.mind(), player.getUniqueId(), text, resident.agenda.current() != null)
            .ifPresent(line -> speak(resident, line, player, Rank.EVERYDAY));
    }

    // ----------------------------------------------------------------- Reden

    /**
     * Lässt ihn etwas sagen und den Angesprochenen dabei ansehen.
     *
     * @param listener null: für alle in der Nähe
     * @return false, wenn es niemand hören kann
     */
    boolean speak(Resident resident, String text, Player listener, Rank rank) {
        Assignment order = resident.agenda.current();
        return speak(resident, text, listener, rank, order != null && order.probe());
    }

    /** @param probe nur zum Ausprobieren. Das soll jeder sehen, der danebensteht */
    boolean speak(Resident resident, String text, Player listener, Rank rank, boolean probe) {
        Villager villager = resident.villager();
        Collection<Player> audience = listener != null ? List.of(listener)
            : villager.getWorld().getNearbyPlayers(villager.getLocation(), AUDIENCE, residents.real()::watches);
        if (audience.isEmpty()) {
            return false;
        }
        Layer layer = switch (rank) {
            case EVERYDAY -> Layer.EVERYDAY;
            case EVENT -> Layer.EVENT;
            case URGENT -> Layer.STORY;
        };
        resident.hand().bubbles().speak(villager, layer, resident.mind().name() + (probe ? " (Probe)" : ""), text, audience);
        resident.hand().sound(Sound.ENTITY_VILLAGER_AMBIENT, 0.4f, villager.isAdult() ? 1 : 1.5f);
        resident.spokeAt = Bukkit.getCurrentTick();
        audience.stream().filter(player -> window.open(resident, player)).forEach(player -> window.answer(resident, player, (probe ? "(Probe) " : "") + text));
        if (listener != null || resident.pausesForPartner) {
            attend(resident, listener == null ? resident.partner : listener, Bubbles.readingTicks(text));
        }
        return true;
    }

    // -------------------------------------------------------------- Ereignisse

    /** Vor dem Alltagsgespräch, damit ein Klick nie zwei Dinge auslöst. */
    @EventHandler(ignoreCancelled = true)
    public void onAddress(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        Resident resident = residents.of(event.getRightClicked()).filter(Resident::alive).orElse(null);
        if (resident == null || resident.villager().isSleeping() || !engaged(resident) && !expected(resident, player)) {
            return;
        }
        boolean trade = !player.isSneaking() && resident.villager().getRecipeCount() > 0;
        if (!trade) {
            // Sonst öffnet auch Schleichen und Rechtsklick den Handel
            event.setCancelled(true);
        }
        int now = Bukkit.getCurrentTick();
        if (event.getHand() != EquipmentSlot.HAND || Integer.valueOf(now).equals(clicks.put(player.getUniqueId(), now))) {
            return;
        }
        if (!trade) {
            addressed(resident, player, "");
        } else if (counts(resident, player)) {
            // Wer handelt, hat ihn auch angesprochen. Sonst ginge ein Auftrag bei Händlern erst mit Schleichen weiter
            ResidentPerformer performer = new ResidentPerformer(residents, resident);
            performer.addressed(player.getUniqueId());
            if (expected(resident, player)) {
                prompter.heard(player, performer, "", () -> { });
            }
        }
    }

    /** Der Chat bleibt, wie er ist. Gemeint ist, wer im Auftrag und nah ist und angesehen oder beim Namen genannt wird. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        String text = PlainTextComponentSerializer.plainText().serialize(event.message());
        // Der Chat läuft in einem eigenen Thread
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!text.startsWith("@") && player.isValid()) {
                meant(player, text).ifPresent(resident -> addressed(resident, player, text));
            }
        });
    }

    private Optional<Resident> meant(Player player, String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return residents.living().stream()
            .filter(resident -> resident.villager().getWorld() == player.getWorld() && engaged(resident)
                && resident.villager().getLocation().distance(player.getLocation()) <= EARSHOT)
            .filter(resident -> prompter.plays(resident.mind().key())
                || lower.contains(resident.mind().name().toLowerCase(Locale.ROOT))
                || resident.villager().equals(player.getTargetEntity(GAZE)))
            .min(Comparator.comparingDouble(resident -> resident.villager().getLocation().distance(player.getLocation())));
    }
}
