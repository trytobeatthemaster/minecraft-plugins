package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.Hearing;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Bargain;
import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Bargains;
import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Wares;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Spots;
import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.TalkWindow.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Intent;
import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Said;
import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Talk;
import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Tongue;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.BondReason;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deed;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Incident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Layer;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.persistence.PersistentDataType;

/**
 * Gespräch mit einem Bewohner: schleichen und rechtsklicken. Der normale Rechtsklick bleibt bei Händlern immer der Handel,
 * wer nichts verkauft, redet auch dann. Alles, was vom Client kommt, wird hier noch einmal geprüft.
 */
final class TalkDesk implements Listener, Hearing.Window {

    static final String PERMISSION = "bewohner.reden";
    /** So viele Geschäfte kennt das Sprachmodell */
    private static final int MOST_BARGAINS = 6;
    private static final int CLICK_PAUSE = 4;
    private static final double CHAT_BOND = 1;
    private static final double FITTING = 2;
    /** So oft steht da, wie man redet. Wer es einmal getan hat, weiß es */
    private static final int HINTS = 5;
    private static final int HINT_PAUSE = 30 * 20;
    private static final int WAVE_TICKS = 40 * 20;

    /** deed: was er tat, als er angesprochen wurde */
    private record Session(Resident resident, TalkAct act, Deed deed, int day, TalkWindow window, TradeMenu menu) {
    }

    /** Hat jemandem gewinkt und wartet bis dahin darauf, angesprochen zu werden */
    private record Wave(Resident resident, long until) {
    }

    private final Kit kit;
    private final FavorDesk favors;
    private final Company company;
    private final Bargains bargains;
    private final boolean asks;
    private final Tongue tongue;
    private final History history = new History();
    private final NamespacedKey hintKey;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, Long> clicks = new HashMap<>();
    private final Map<UUID, Long> hintAt = new HashMap<>();
    private final Map<UUID, Wave> waves = new HashMap<>();
    /** Wer an welchem Dorftag schon mit wem geplaudert hat */
    private final Map<UUID, Map<UUID, Integer>> chatted = new HashMap<>();

    /** @param asks Bitten sind eingeschaltet */
    TalkDesk(Kit kit, FavorDesk favors, Company company, Bargains bargains, Tongue tongue, boolean asks) {
        this.kit = kit;
        this.favors = favors;
        this.company = company;
        this.bargains = bargains;
        this.asks = asks;
        this.tongue = tongue;
        hintKey = new NamespacedKey(kit.plugin(), "reden_gelernt");
    }

    // -------------------------------------------------------------- Ansprechen

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onAddress(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        if (!(event.getRightClicked() instanceof Villager villager) || !player.hasPermission(PERMISSION)
            || !kit.residents().real().watches(player) || meant(player.getInventory().getItemInMainHand().getType())
            || meant(player.getInventory().getItemInOffHand().getType())) {
            return;
        }
        if (!player.isSneaking() && trades(villager)) {
            remind(player, villager);
            return;
        }
        kit.residents().of(villager).filter(Resident::alive).ifPresent(resident -> {
            if (trades(villager)) {
                player.getPersistentDataContainer().set(hintKey, PersistentDataType.INTEGER, HINTS);
            }
            // Sonst öffnet auch Schleichen und Rechtsklick den Handel
            event.setCancelled(true);
            if (event.getHand() == EquipmentSlot.HAND && !tooFast(player)) {
                open(player, resident);
            }
        });
    }

    static boolean trades(Villager villager) {
        return villager.isAdult() && villager.getRecipeCount() > 0;
    }

    // ---------------------------------------------------------------- Hinweis

    /** Er hat eine Bitte und winkt. Wie man ihn anspricht, steht dann immer da. */
    void waved(Player player, Resident resident) {
        waves.put(player.getUniqueId(), new Wave(resident, Kit.tick() + WAVE_TICKS));
        tellHow(player, resident);
    }

    /** Der Spieler sieht ihn an oder wird gegrüßt. Nur die ersten Male. */
    void hint(Player player, Resident resident) {
        int seen = player.getPersistentDataContainer().getOrDefault(hintKey, PersistentDataType.INTEGER, 0);
        if (seen < HINTS && Kit.tick() >= hintAt.getOrDefault(player.getUniqueId(), 0L) && player.hasPermission(PERMISSION)
            && !talking(player)) {
            hintAt.put(player.getUniqueId(), Kit.tick() + HINT_PAUSE);
            player.getPersistentDataContainer().set(hintKey, PersistentDataType.INTEGER, seen + 1);
            tellHow(player, resident);
        }
    }

    private void tellHow(Player player, Resident resident) {
        if (player.hasPermission(PERMISSION)) {
            player.sendActionBar(Component.text((trades(resident.villager()) ? "Schleichen und Rechtsklick" : "Rechtsklick") + ": mit "
                + resident.mind().name() + " reden", NamedTextColor.YELLOW));
        }
    }

    /** Er wollte etwas sagen, und der Spieler ist im Handel gelandet. */
    private void remind(Player player, Villager villager) {
        Wave wave = waves.get(player.getUniqueId());
        if (wave != null && Kit.tick() < wave.until() && wave.resident().alive() && wave.resident().villager().equals(villager)) {
            tellHow(player, wave.resident());
        }
    }

    /** Hinter dem Handelsfenster übersieht man die Zeile leicht. */
    @EventHandler
    public void onTraded(InventoryCloseEvent event) {
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session != null && session.menu().owns(event.getInventory()) && event.getPlayer() instanceof Player player) {
            leave(player, false);
        }
        if (event.getInventory() instanceof MerchantInventory trade && trade.getMerchant() instanceof Villager villager
            && event.getPlayer() instanceof Player player) {
            remind(player, villager);
        }
    }

    // ------------------------------------------------------------ Gespräch

    /** Damit will man etwas mit dem Villager machen und nicht reden. */
    private static boolean meant(Material material) {
        return material == Material.LEAD || material == Material.NAME_TAG || material.name().endsWith("_SPAWN_EGG");
    }

    private boolean tooFast(Player player) {
        long now = Kit.tick();
        if (now - clicks.getOrDefault(player.getUniqueId(), -100L) < CLICK_PAUSE) {
            return true;
        }
        clicks.put(player.getUniqueId(), now);
        return false;
    }

    private void open(Player player, Resident resident) {
        if (!begin(player, resident)) {
            return;
        }
        kit.residents().hearing().heard(resident, player, "", () -> { });
        kit.replies().spoke(player.getUniqueId(), "gruss");
        waves.remove(player.getUniqueId());
        Mind mind = resident.mind();
        UUID id = player.getUniqueId();
        Optional<Favor> done = favors.taken(resident, player).filter(Favor::isDone);
        if (done.isPresent() && kit.actor(player).isPresent()) {
            show(player, resident, favors.payout(resident, player, done.get()), false);
            return;
        }
        String cold = kit.words().say("abweisend", mind).to(id).text().orElse(null);
        String hello = cold != null ? cold : kit.replies().greeting(mind, id);
        kit.actor(player).ifPresent(actor -> kit.residents().chronicle().greeted(mind, actor));
        show(player, resident, hello, false);
    }

    /** Lässt ihn stehen bleiben. false, wenn er gerade nicht reden kann, dann sagt er selbst, warum. */
    private boolean begin(Player player, Resident resident) {
        Session before = sessions.get(player.getUniqueId());
        if (before != null && before.resident() == resident && present(player, resident) && !before.menu().open()) {
            before.act().with(player);
            return true;
        }
        leave(player, true);
        Villager villager = resident.villager();
        if (villager.isSleeping()) {
            only(player, resident, "schlaf");
            return false;
        }
        if (villager.isTrading()) {
            only(player, resident, "kundschaft");
            return false;
        }
        Session other = sessions.values().stream().filter(session -> session.resident() == resident).findFirst().orElse(null);
        TalkAct act = other != null ? other.act() : new TalkAct(resident);
        Deed deed = other != null ? other.deed() : resident.deed();
        act.with(player);
        if (other == null && !kit.residents().take(resident, Priority.GESPRAECH, act, reason -> ended(act))) {
            only(player, resident, "beschäftigt");
            return false;
        }
        sessions.put(player.getUniqueId(), new Session(resident, act, deed, kit.residents().clock().day(),
            new TalkWindow(), new TradeMenu(kit, bargains, this, resident)));
        return true;
    }

    private void only(Player player, Resident resident, String topic) {
        kit.words().say(topic, resident.mind()).to(player.getUniqueId()).bubble().ifPresent(text -> resident.hand().bubbles()
            .speak(resident.villager(), Layer.EVERYDAY, resident.mind().name(), text, List.of(player)));
    }

    /** Das Gespräch endet, weil alle weg sind oder etwas Wichtigeres kam. */
    private void ended(TalkAct act) {
        for (Map.Entry<UUID, Session> entry : List.copyOf(sessions.entrySet())) {
            if (entry.getValue().act() == act) {
                Player player = Bukkit.getPlayer(entry.getKey());
                if (player != null) {
                    leave(player, true);
                } else {
                    sessions.remove(entry.getKey());
                }
            }
        }
    }

    void leave(Player player, boolean close) {
        Session session = sessions.remove(player.getUniqueId());
        if (session != null) {
            session.act().leave(player);
            if (session.menu().open()) {
                session.menu().close(player, close);
            } else if (close) {
                player.closeDialog();
            }
            if (session.act().empty()) {
                kit.residents().dismiss(session.resident(), session.act(), Reason.REPLACED);
            }
        }
    }

    boolean present(Player player, Resident resident) {
        Session session = sessions.get(player.getUniqueId());
        return session != null && session.resident() == resident && session.day() == kit.residents().clock().day()
            && resident.alive() && !resident.villager().isDead()
            && kit.residents().of(resident.mind().id()).orElse(null) == resident && resident.act() == session.act()
            && session.act().includes(player) && player.hasPermission(PERMISSION) && !player.isDead()
            && kit.residents().real().watches(player) && Kit.distance(resident, player) <= TalkAct.REACH
            && !resident.villager().isSleeping() && !resident.villager().isTrading();
    }

    /** Solange jemand die Kiste anschaut, muss er nichts sagen. */
    void tick() {
        history.advance(kit.residents().clock().day());
        for (var entry : List.copyOf(sessions.entrySet())) {
            Session session = entry.getValue();
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) {
                continue;
            }
            if (session.day() != kit.residents().clock().day() || session.menu().open() && !session.menu().valid(player)) {
                leave(player, true);
            } else if (session.menu().open()) {
                session.act().with(player);
            }
        }
    }

    boolean talking(Player player) {
        return sessions.containsKey(player.getUniqueId());
    }

    @Override
    public boolean open(Resident resident, Player player) {
        Session session = sessions.get(player.getUniqueId());
        return session != null && session.resident() == resident && !session.menu().open();
    }

    @Override
    public void answer(Resident resident, Player player, String text) {
        note(player, text);
        display(player, resident, choices(player, resident, false, kit.actor(player).isPresent()), null, false);
    }

    // ------------------------------------------------------------------ Fenster

    /** @param offer er hat gerade seine Bitte erzählt */
    private void show(Player player, Resident resident, String answer, boolean offer) {
        say(player, resident, answer, choices(player, resident, offer, kit.actor(player).isPresent()));
    }

    private void say(Player player, Resident resident, String answer, List<Choice> choices) {
        note(player, answer);
        display(player, resident, choices, null, false);
        overheard(player, resident, answer);
    }

    private void note(Player player, String answer) {
        Session session = sessions.get(player.getUniqueId());
        dialogue(player).said(answer);
        session.act().ponder(false);
    }

    void heard(Player player, String text) {
        dialogue(player).heard(text);
    }

    private Dialogue dialogue(Player player) {
        UUID id = player.getUniqueId();
        return history.get(id, sessions.get(id).resident().mind().id(), kit.residents().clock().day());
    }

    private void display(Player player, Resident resident, List<Choice> choices, String waiting, boolean more) {
        String note = favors.taken(resident, player).filter(favor -> asks).map(favor -> "Zugesagt: " + favor.summary()).orElse(null);
        sessions.get(player.getUniqueId()).window().show(player, resident.mind(), kit, dialogue(player), choices, note, waiting, more);
    }

    /** Wer daneben steht, hört die Antwort auch. */
    private static void overheard(Player player, Resident resident, String answer) {
        List<Player> others = resident.villager().getWorld().getNearbyPlayers(resident.villager().getLocation(), Kit.EARSHOT).stream()
            .filter(other -> other != player).toList();
        resident.hand().bubbles().speak(resident.villager(), Layer.EVERYDAY, resident.mind().name(), Replies.bubble(answer), others);
    }

    private List<Choice> choices(Player player, Resident resident, boolean offer, boolean real) {
        List<Choice> choices = new ArrayList<>();
        UUID id = player.getUniqueId();
        Mind mind = resident.mind();
        Optional<Favor> taken = asks ? favors.taken(resident, player) : Optional.empty();
        if (real && asks) {
            if (offer && favors.open(resident).isPresent()) {
                choices.add(new Choice("ja", "Mache ich", NamedTextColor.GREEN));
                choices.add(new Choice("nein", "Lieber nicht", NamedTextColor.WHITE));
            }
            taken.filter(favor -> !favor.done).ifPresent(favor -> {
                if (favors.carries(player, favor)) {
                    choices.add(new Choice("geben", "Hier, " + favor.label, NamedTextColor.GREEN));
                } else if (favor.kind == Favor.Kind.BEGLEITEN) {
                    choices.add(new Choice("los", "Gehen wir los", NamedTextColor.GREEN));
                }
                choices.add(new Choice("zurueck", "Ich schaffe es doch nicht", NamedTextColor.YELLOW));
            });
            favors.message(resident, player).ifPresent(favor ->
                choices.add(new Choice("botschaft", "Etwas von " + favor.residentName + " ausrichten", NamedTextColor.GREEN)));
        }
        if (sore(mind, id)) {
            choices.add(new Choice("sorry", "Es tut mir leid", NamedTextColor.GREEN));
        }
        if (real && bargains.trades(resident)) {
            choices.add(new Choice("handeln", "Handeln", NamedTextColor.GOLD));
        }
        if (asks && !offer && taken.isEmpty()) {
            choices.add(new Choice("hilfe", "Kann ich dir helfen?", NamedTextColor.WHITE));
        }
        if (company.guest(resident).filter(id::equals).isPresent()) {
            choices.add(new Choice("bleib", "Du kannst wieder heimgehen", NamedTextColor.WHITE));
        } else if (real && mind.bonds().standing(id).atLeast(Standing.BEFREUNDET)) {
            choices.add(new Choice("mit", "Kommst du mit?", NamedTextColor.WHITE));
        }
        if (real && Gifts.plain(player.getInventory().getItemInMainHand()) && !today(mind, id, Topic.GESCHENK)) {
            choices.add(new Choice("schenken", "Verschenken, was ich halte", NamedTextColor.AQUA));
        }
        return choices;
    }

    /** Es gibt etwas zu verzeihen. */
    private boolean sore(Mind mind, UUID player) {
        return mind.memories().all().stream().anyMatch(memory -> memory.topic().reason() == BondReason.SCHADEN
            && player.equals(memory.who()) && memory.hearsay() == 0 && memory.note().isEmpty());
    }

    // ----------------------------------------------------------------- Antwort

    @EventHandler
    public void onAnswer(PlayerCustomClickEvent event) {
        DialogResponseView view = event.getDialogResponseView();
        if (!TalkWindow.matches(event.getIdentifier()) || view == null
            || !(event.getCommonConnection() instanceof PlayerGameConnection connection)) {
            return;
        }
        Player player = connection.getPlayer();
        Session session = sessions.get(player.getUniqueId());
        if (session == null || session.menu().open()) {
            return;
        }
        Resident resident = session.resident();
        if (!present(player, resident)) {
            leave(player, true);
            return;
        }
        Choice choice = session.window().clicked(view, resident.mind());
        if (choice == null || tooFast(player)) {
            return;
        }
        session.act().with(player);
        String what = choice.id();
        if (what.equals("plaudern") || what.equals("vorne")) {
            display(player, resident, null, null, what.equals("plaudern"));
            return;
        }
        String typed = view.getText(TalkWindow.TEXT);
        if (typed != null && typed.length() > TalkWindow.MAX_TEXT) {
            return;
        }
        String asked = what.equals("sagen") ? typed : choice.label();
        if (asked != null && !asked.isBlank()) {
            heard(player, asked);
        }
        if (what.equals("ende")) {
            leave(player, true);
            only(player, resident, "abschied");
            return;
        }
        if (asked != null && !asked.isBlank()) {
            kit.replies().spoke(player.getUniqueId(), what);
        }
        if (what.startsWith(TalkWindow.BARGAIN)) {
            trade(player, resident, bargains.close(resident, player, what.substring(TalkWindow.BARGAIN.length())));
            return;
        }
        boolean question = what.equals("sagen") || TalkWindow.QUESTIONS.contains(choice);
        Runnable own = () -> answer(player, resident, what, asked);
        if (question && asked != null && !asked.isBlank()) {
            Dialogue dialogue = dialogue(player);
            int turn = dialogue.ponder();
            if (kit.residents().hearing().heard(resident, player, asked, () -> {
                if (waits(player, session, dialogue, turn)) {
                    own.run();
                }
            })) {
                display(player, resident, List.of(), "…", false);
                return;
            }
        }
        own.run();
    }

    void answer(Player player, Resident resident, String what, String typed) {
        Mind mind = resident.mind();
        UUID id = player.getUniqueId();
        Replies replies = kit.replies();
        switch (what) {
            case "befinden" -> freely(player, resident, typed, true, null, () -> chat(player, resident, replies.wellbeing(mind, id)));
            case "neues" -> freely(player, resident, typed, true, null, () -> chat(player, resident, replies.news(mind, id)));
            case "tun" -> chat(player, resident, doing(player, resident));
            case "witz" -> chat(player, resident, replies.plain("witz", mind, id));
            case "sagen" -> said(player, resident, typed == null ? "" : typed);
            case "sorry" -> show(player, resident, sorry(player, mind), false);
            case "schenken" -> show(player, resident, gift(player, resident), false);
            case "handeln" -> trade(player, resident, bargains.opening(resident, player));
            case "feilschen" -> trade(player, resident, bargains.haggle(resident, player));
            case "umgesehen" -> show(player, resident, replies.plain("handel.ende", mind, id), false);
            // Zum Geschäft hat er schon etwas gesagt
            case "gehandelt" -> display(player, resident, choices(player, resident, false, kit.actor(player).isPresent()), null, false);
            case "mit" -> follow(player, resident);
            case "bleib" -> {
                company.guest(resident).filter(id::equals).ifPresent(guest -> company.stop(resident));
                show(player, resident, replies.plain("begleiten.hier", mind, id), false);
            }
            default -> {
                if (asks) {
                    favor(player, resident, what);
                }
            }
        }
    }

    // ----------------------------------------------------------------- Handel

    void trade(Player player, Resident resident, Bargains.Answer answer) {
        if (answer.occasion().deal()) {
            traded(player, resident);
        }
        String text = kit.words().say(answer.occasion().topic(), resident.mind()).to(player.getUniqueId()).fill("ware", answer.ware())
            .fill("wann", answer.when()).answer();
        if (kit.actor(player).isEmpty() || !bargains.trades(resident)) {
            show(player, resident, text, false);
            return;
        }
        note(player, text);
        Session session = sessions.get(player.getUniqueId());
        session.window().hide();
        session.menu().show(player, text, answer.occasion());
        overheard(player, resident, text);
    }

    private static Choice choice(Bargain bargain) {
        return new Choice(TalkWindow.BARGAIN + bargain.id(), bargain.label(), bargain.ready() ? NamedTextColor.GREEN : NamedTextColor.GRAY,
            bargain.label() + "\n" + bargain.hint());
    }

    /** Hier oder am Handelsfenster von Minecraft. Er merkt es sich einmal am Tag. */
    void traded(Player player, Resident resident) {
        kit.replies().spoke(player.getUniqueId(), "handel");
        kit.actor(player).filter(actor -> !today(resident.mind(), actor.id(), Topic.HANDEL))
            .ifPresent(actor -> remember(resident, actor, Topic.HANDEL));
    }

    private String doing(Player player, Resident resident) {
        UUID id = player.getUniqueId();
        return company.guest(resident).isPresent() ? kit.replies().plain("tun.begleiten", resident.mind(), id)
            : kit.replies().doing(resident.mind(), id, sessions.get(id).deed());
    }

    private void favor(Player player, Resident resident, String what) {
        switch (what) {
            case "hilfe" -> help(player, resident);
            case "ja" -> {
                String answer = favors.accept(resident, player);
                show(player, resident, answer, false);
            }
            case "nein" -> show(player, resident, kit.replies().plain("bitte.nein", resident.mind(), player.getUniqueId()), false);
            case "zurueck" -> show(player, resident, favors.giveBack(resident, player), false);
            case "geben" -> show(player, resident, favors.hand(resident, player), false);
            case "botschaft" -> show(player, resident, favors.deliver(resident, player), false);
            case "los" -> depart(player, resident, () -> favors.setOut(resident, player));
            default -> { }
        }
    }

    private void help(Player player, Resident resident) {
        String answer = favors.help(resident, player);
        show(player, resident, answer, favors.open(resident).isPresent() && kit.actor(player).isPresent()
            && resident.mind().bonds().standing(player.getUniqueId()).atLeast(Standing.FREMD));
    }

    /** Ein Plausch bringt am Tag einmal ein bisschen Freundschaft. */
    private void chat(Player player, Resident resident, String answer) {
        befriend(player, resident.mind());
        show(player, resident, answer, false);
    }

    private void befriend(Player player, Mind mind) {
        int today = kit.residents().clock().day();
        kit.actor(player).ifPresent(actor -> {
            Integer before = chatted.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>()).put(mind.id(), today);
            if (before == null || before != today) {
                kit.residents().chronicle().bond(mind, actor, CHAT_BOND, BondReason.ALLTAG);
                mind.needs().add(Need.GESELLSCHAFT, 10);
            }
        });
    }

    private void follow(Player player, Resident resident) {
        Mind mind = resident.mind();
        UUID id = player.getUniqueId();
        Replies replies = kit.replies();
        if (kit.actor(player).isEmpty() || !mind.bonds().standing(id).atLeast(Standing.BEFREUNDET)) {
            show(player, resident, replies.plain("begleiten.nein", mind, id), false);
        } else if (resident.villager().getWorld().getTime() >= Company.BEDTIME) {
            show(player, resident, replies.plain("begleiten.spät", mind, id), false);
        } else {
            depart(player, resident, () -> replies.plain(company.follow(resident, player) ? "begleiten.ja" : "beschäftigt", mind, id));
        }
    }

    /** Das Fenster geht zu, und er geht los. Erst muss das Gespräch enden, sonst hat es Vorrang vor dem Weg. */
    private void depart(Player player, Resident resident, Supplier<String> off) {
        Session session = sessions.get(player.getUniqueId());
        kit.residents().dismiss(resident, session.act(), Reason.REPLACED);
        kit.loud(resident, off.get());
    }

    private String sorry(Player player, Mind mind) {
        UUID id = player.getUniqueId();
        Actor actor = kit.actor(player).orElse(null);
        return kit.replies().plain(actor != null && kit.residents().chronicle().apologized(mind, actor)
            ? "entschuldigung.ja" : "entschuldigung.wofür", mind, id);
    }

    private String gift(Player player, Resident resident) {
        Mind mind = resident.mind();
        UUID id = player.getUniqueId();
        Actor actor = kit.actor(player).orElse(null);
        ItemStack item = player.getInventory().getItemInMainHand();
        if (actor == null) {
            return kit.replies().plain("hilfe.kreativ", mind, id);
        }
        if (!Gifts.plain(item)) {
            return kit.replies().plain("geschenk.nein", mind, id);
        }
        if (today(mind, id, Topic.GESCHENK)) {
            return kit.replies().plain("geschenk.schon", mind, id);
        }
        boolean fits = Gifts.fits(mind, item.getType());
        player.getInventory().setItemInMainHand(item.getAmount() > 1 ? item.asQuantity(item.getAmount() - 1) : null);
        remember(resident, actor, Topic.GESCHENK);
        if (fits) {
            kit.residents().chronicle().bond(mind, actor, FITTING, BondReason.ALLTAG);
        }
        player.saveData();
        resident.hand().hold(item.getType());
        return kit.replies().plain(fits ? "geschenk.passend" : "geschenk", mind, id);
    }

    void remember(Resident resident, Actor actor, Topic topic) {
        kit.residents().chronicle().witnessed(Incident.by(actor, topic, resident.mind().id()),
            Spots.point(resident.villager().getLocation()), resident.mind(), List.of());
    }

    /** Hat er das heute schon mit diesem Spieler erlebt. */
    boolean today(Mind mind, UUID player, Topic topic) {
        int day = kit.residents().clock().day();
        return mind.memories().all().stream().anyMatch(memory -> memory.topic() == topic && memory.hearsay() == 0
            && player.equals(memory.who()) && memory.time() / VillageClock.DAY == day);
    }

    // ------------------------------------------------------------ Frei getippt

    private void said(Player player, Resident resident, String text) {
        Mind mind = resident.mind();
        Resident meant = kit.residents().living().stream().filter(other -> other != resident && Understanding.mentions(text, other.mind().name()))
            .findFirst().orElse(null);
        Understanding.Intent intent = Understanding.of(text, Wares.words());
        Runnable book = () -> byBook(player, resident, text, meant, intent);
        // Wege und alles mit Folgen kennen nur die Regeln
        boolean rules = switch (intent) {
            case ABSCHIED -> true;
            case ENTSCHULDIGUNG -> sore(mind, player.getUniqueId());
            case MITKOMMEN -> mind.bonds().standing(player.getUniqueId()).atLeast(Standing.BEFREUNDET);
            case WEG -> meant != null;
            default -> text.isBlank();
        };
        if (rules || kit.actor(player).isEmpty()) {
            book.run();
        } else {
            freely(player, resident, text, intent != Understanding.Intent.BELEIDIGUNG, meant, book);
        }
    }

    /**
     * Er antwortet mit eigenen Worten. Kann oder darf er das nicht, antwortet das Buch.
     *
     * @param friendly zählt als Plausch
     * @param meant    von wem die Rede ist, sonst null
     */
    private void freely(Player player, Resident resident, String question, boolean friendly, Resident meant, Runnable book) {
        Session session = sessions.get(player.getUniqueId());
        Dialogue dialogue = dialogue(player);
        int turn = dialogue.ponder();
        if (kit.actor(player).isEmpty() || !tongue.answer(resident, player, talk(player, session, question, meant), said -> {
            if (!waits(player, session, dialogue, turn) || kit.actor(player).isEmpty()) {
                return;
            }
            if (said.intent() == Intent.BESORGEN && bargains.fetch(resident, player, said.bargain().id()).isEmpty()) {
                book.run();
            } else {
                spoken(player, resident, said, friendly, book);
            }
        }, () -> {
            if (waits(player, session, dialogue, turn) && kit.actor(player).isPresent()) {
                book.run();
            }
        })) {
            book.run();
            return;
        }
        session.act().ponder(true);
        display(player, resident, List.of(), resident.mind().name() + " überlegt …", false);
        overheard(player, resident, "…");
    }

    /** Steht noch da und will die Antwort auf genau diese Frage hören. */
    private boolean waits(Player player, Session session, Dialogue dialogue, int turn) {
        return sessions.get(player.getUniqueId()) == session && !session.menu().open() && present(player, session.resident())
            && dialogue(player) == dialogue && dialogue.isOn(turn);
    }

    private Talk talk(Player player, Session session, String question, Resident meant) {
        Resident resident = session.resident();
        List<Bargain> open = bargains.open(resident, player).stream().limit(MOST_BARGAINS).toList();
        List<String> buttons = choices(player, resident, false, true).stream().map(Choice::id).toList();
        Set<Intent> allowed = EnumSet.of(Intent.REDEN, Intent.ABSCHIED);
        if (buttons.contains("hilfe")) {
            allowed.add(Intent.BITTE);
        }
        if (buttons.contains("mit")) {
            allowed.add(Intent.MITKOMMEN);
        }
        if (!open.isEmpty()) {
            allowed.add(Intent.HANDELN);
            if (bargains.canYield(resident, player)) {
                allowed.add(Intent.NACHGEBEN);
            }
        }
        List<Bargain> requests = bargains.requests(resident, player);
        if (!requests.isEmpty()) {
            allowed.add(Intent.BESORGEN);
        }
        String doing = company.guest(resident).isPresent() ? "ist mit jemandem unterwegs" : session.deed() == null ? null : session.deed().title();
        return new Talk(question, dialogue(player).before(), doing, meant == null ? null : meant.mind().id(), allowed, open,
            open.isEmpty() ? closed(player, resident) : "", bargains.stock(resident), requests);
    }

    /** Warum es gerade nichts zu handeln gibt. Sonst müsste sich das Sprachmodell einen Grund ausdenken. */
    private String closed(Player player, Resident resident) {
        Bargains.Answer opening = bargains.opening(resident, player);
        return !bargains.trades(resident) ? "Kinder handeln nicht" : switch (opening.occasion()) {
            case GENUG_HEUTE -> "der Besucher hat in diesem Dorf erst einmal genug gehandelt, " + opening.when() + " wieder";
            case VERFEINDET -> "ihr habt Streit, erst müsste sich der Besucher entschuldigen";
            case NICHTS_DA -> "gerade ist nichts übrig, und es fehlt auch nichts";
            default -> "";
        };
    }

    /** Auch nach einem Plausch kann sich der Freundschaftspreis geändert haben. */
    private void spoken(Player player, Resident resident, Said said, boolean friendly, Runnable book) {
        if (friendly) {
            befriend(player, resident.mind());
        }
        if (said.bargain() != null && bargains.gone(resident, player, said.bargain().id()) != null
            || said.intent() == Intent.NACHGEBEN && !bargains.canYield(resident, player)) {
            book.run();
            return;
        }
        List<Bargain> offered = said.bargain() == null ? List.of() : List.of(said.bargain());
        if (said.intent() == Intent.NACHGEBEN) {
            Set<String> before = bargains.open(resident, player).stream().map(Bargain::id).collect(Collectors.toSet());
            bargains.haggle(resident, player);
            // Nur, was jetzt günstiger ist. Alles andere steht hinter "Handeln"
            offered = bargains.open(resident, player).stream().filter(bargain -> !before.contains(bargain.id())).toList();
        }
        List<Choice> choices = choices(player, resident, false, true);
        String first = switch (said.intent()) {
            case BITTE -> "hilfe";
            case MITKOMMEN -> "mit";
            case HANDELN, NACHGEBEN, BESORGEN -> "handeln";
            case REDEN, ABSCHIED -> null;
        };
        choices.stream().filter(choice -> choice.id().equals(first)).findFirst().ifPresent(choice -> {
            choices.remove(choice);
            choices.addFirst(new Choice(choice.id(), choice.label(), NamedTextColor.GREEN));
        });
        if (!offered.isEmpty()) {
            choices.removeIf(choice -> choice.id().equals("handeln"));
            choices.addFirst(new Choice("handeln", "Alle Waren ansehen", NamedTextColor.GOLD));
            choices.addAll(0, offered.stream().map(TalkDesk::choice).toList());
        }
        say(player, resident, said.text(), choices);
    }

    private void byBook(Player player, Resident resident, String text, Resident meant, Understanding.Intent intent) {
        Mind mind = resident.mind();
        UUID id = player.getUniqueId();
        Replies replies = kit.replies();
        if (meant != null && intent != Understanding.Intent.ENTSCHULDIGUNG) {
            chat(player, resident, intent == Understanding.Intent.WEG ? kit.words().say("weg", mind).fill("wen", meant.mind().id())
                .fill("ort", direction(resident, meant)).answer() : replies.opinion(mind, meant.mind().id()));
            return;
        }
        switch (intent) {
            case ENTSCHULDIGUNG -> show(player, resident, sorry(player, mind), false);
            case MITKOMMEN -> follow(player, resident);
            case TUN -> chat(player, resident, doing(player, resident));
            case HILFE -> {
                if (asks) {
                    help(player, resident);
                } else {
                    show(player, resident, replies.answer(mind, id, intent), false);
                }
            }
            case FEILSCHEN, HANDELN, HUNGER -> {
                if (!bargains.trades(resident)) {
                    show(player, resident, replies.answer(mind, id, intent), false);
                } else if (intent == Understanding.Intent.FEILSCHEN) {
                    trade(player, resident, bargains.haggle(resident, player));
                } else if (intent == Understanding.Intent.HANDELN) {
                    trade(player, resident, offer(player, resident, text));
                } else if (offers(player, resident, List.of(Wares.FOOD))) {
                    trade(player, resident, bargains.opening(resident, player));
                } else {
                    chat(player, resident, replies.answer(mind, id, intent));
                }
            }
            case DANK, WEG, GRUSS, BELEIDIGUNG, NECKEN, SCHENKEN -> show(player, resident, replies.answer(mind, id, intent), false);
            case ABSCHIED -> {
                leave(player, false);
                player.closeDialog();
                only(player, resident, "abschied");
            }
            default -> chat(player, resident, replies.answer(mind, id, intent));
        }
    }

    /** Fragt jemand nach etwas Bestimmtem, das er nicht hat, sagt er das dazu. */
    private Bargains.Answer offer(Player player, Resident resident, String text) {
        Bargains.Answer opening = bargains.opening(resident, player);
        List<String> wanted = Wares.mentioned(text);
        if (wanted.isEmpty() || offers(player, resident, wanted)) {
            return opening;
        }
        for (Bargain extra : bargains.requests(resident, player)) {
            if (!Collections.disjoint(wanted, extra.words())) {
                return bargains.fetch(resident, player, extra.id()).orElse(opening);
            }
        }
        return opening.occasion() == Bargains.Occasion.ANGEBOT ? new Bargains.Answer(Bargains.Occasion.NICHT_HIER) : opening;
    }

    private boolean offers(Player player, Resident resident, List<String> words) {
        return bargains.open(resident, player).stream().anyMatch(bargain -> !Collections.disjoint(bargain.words(), words));
    }

    private static String direction(Resident from, Resident to) {
        Location here = from.villager().getLocation();
        Location there = to.villager().getLocation();
        return Compass.describe(there.getX() - here.getX(), there.getZ() - here.getZ());
    }

    // -------------------------------------------------------------------- Ende

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        leave(event.getPlayer(), true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        leave(event.getEntity(), true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        leave(event.getPlayer(), false);
        List.of(clicks, hintAt, waves).forEach(map -> map.remove(event.getPlayer().getUniqueId()));
        history.forget(event.getPlayer().getUniqueId());
        kit.replies().forget(event.getPlayer().getUniqueId());
    }

    /** Schließt alle Fenster, zum Abschalten. */
    void close() {
        for (UUID id : List.copyOf(sessions.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                leave(player, true);
            }
        }
        sessions.clear();
        history.clear();
    }
}
