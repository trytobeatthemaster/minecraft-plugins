package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.Hearing;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Spots;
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
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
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
    private static final String WHO = "wer";
    private static final String WHAT = "tat";
    private static final String TEXT = "text";
    /** Knöpfe, hinter denen nur eine Frage steckt */
    private static final Map<String, String> QUESTIONS = Map.of("befinden", "Wie geht es dir?", "neues", "Was gibt es Neues?",
        "tun", "Was machst du gerade?", "witz", "Erzähl einen Witz");
    private static final int MAX_TEXT = 120;
    private static final int CLICK_PAUSE = 4;
    private static final double CHAT_BOND = 1;
    private static final double FITTING = 2;
    /** So oft steht da, wie man redet. Wer es einmal getan hat, weiß es */
    private static final int HINTS = 5;
    private static final int HINT_PAUSE = 30 * 20;
    private static final int WAVE_TICKS = 40 * 20;

    /** Eine Schaltfläche. id steht im Dialog, auch vor einem Neuladen gezeigte bleiben so gültig. */
    private record Choice(String id, String label, NamedTextColor color) {
    }

    private static final Choice SAY = new Choice("sagen", "Sagen", NamedTextColor.YELLOW);

    /** deed: was er tat, als er angesprochen wurde */
    private record Session(Resident resident, TalkAct act, Deed deed) {
    }

    /** Hat jemandem gewinkt und wartet bis dahin darauf, angesprochen zu werden */
    private record Wave(Resident resident, long until) {
    }

    private final Kit kit;
    private final FavorDesk favors;
    private final Company company;
    private final boolean asks;
    private final Key key;
    private final NamespacedKey hintKey;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, Long> clicks = new HashMap<>();
    private final Map<UUID, Long> hintAt = new HashMap<>();
    private final Map<UUID, Wave> waves = new HashMap<>();
    /** Wer an welchem Dorftag schon mit wem geplaudert hat */
    private final Map<UUID, Map<UUID, Integer>> chatted = new HashMap<>();

    /** @param asks Bitten sind eingeschaltet */
    TalkDesk(Kit kit, FavorDesk favors, Company company, boolean asks) {
        this.kit = kit;
        this.favors = favors;
        this.company = company;
        this.asks = asks;
        key = Key.key("serverplugin", "gespraech");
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

    private static boolean trades(Villager villager) {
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
        if (before != null && before.resident() == resident && before.act().includes(player)) {
            before.act().with(player);
            return true;
        }
        leave(player, false);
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
        sessions.put(player.getUniqueId(), new Session(resident, act, deed));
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
                sessions.remove(entry.getKey());
                Player player = Bukkit.getPlayer(entry.getKey());
                if (player != null) {
                    player.closeDialog();
                }
            }
        }
    }

    /** Beendet das Gespräch dieses Spielers. close: auch das Fenster */
    private void leave(Player player, boolean close) {
        Session session = sessions.remove(player.getUniqueId());
        if (session != null) {
            session.act().leave(player);
            if (close) {
                player.closeDialog();
            }
        }
    }

    boolean talking(Player player) {
        return sessions.containsKey(player.getUniqueId());
    }

    @Override
    public boolean open(Resident resident, Player player) {
        Session session = sessions.get(player.getUniqueId());
        return session != null && session.resident() == resident;
    }

    @Override
    public void answer(Resident resident, Player player, String text) {
        show(player, resident, text, choices(player, resident, false, kit.actor(player).isPresent()));
    }

    // ------------------------------------------------------------------ Fenster

    /** @param offer er hat gerade seine Bitte erzählt */
    private void show(Player player, Resident resident, String answer, boolean offer) {
        show(player, resident, answer, choices(player, resident, offer, kit.actor(player).isPresent()));
        overheard(player, resident, answer);
    }

    private void show(Player player, Resident resident, String answer, List<Choice> choices) {
        Mind mind = resident.mind();
        boolean real = kit.actor(player).isPresent();
        List<DialogBody> body = new ArrayList<>(List.of(DialogBody.plainMessage(Component.text(answer), 300)));
        if (!real) {
            body.add(DialogBody.plainMessage(Component.text(mind.name() + " merkt sich davon nichts, das zählt nur im normalen Spiel.",
                NamedTextColor.GRAY), 300));
        }
        favors.taken(resident, player).filter(favor -> asks).ifPresent(favor ->
            body.add(DialogBody.plainMessage(Component.text("Zugesagt: " + favor.summary(), NamedTextColor.GRAY), 300)));
        List<ActionButton> buttons = choices.stream().map(choice -> button(choice, mind)).toList();
        Component title = Component.text(mind.title(), NamedTextColor.GOLD);
        player.showDialog(Dialog.create(factory -> factory.empty().base(DialogBase.builder(title).pause(false)
            .afterAction(DialogBase.DialogAfterAction.NONE).body(body)
            .inputs(List.of(DialogInput.text(TEXT, Component.text("Etwas anderes sagen")).maxLength(MAX_TEXT).width(300).build())).build())
            .type(DialogType.multiAction(buttons, button(new Choice("ende", "Tschüss", NamedTextColor.WHITE), mind), 2))));
    }

    /** Wer daneben steht, hört die Antwort auch. */
    private static void overheard(Player player, Resident resident, String answer) {
        List<Player> others = resident.villager().getWorld().getNearbyPlayers(resident.villager().getLocation(), Kit.EARSHOT).stream()
            .filter(other -> other != player).toList();
        resident.hand().bubbles().speak(resident.villager(), Layer.EVERYDAY, resident.mind().name(), Replies.bubble(answer), others);
    }

    private ActionButton button(Choice choice, Mind mind) {
        return ActionButton.builder(Component.text(choice.label(), choice.color())).width(150)
            .action(DialogAction.customClick(key, BinaryTagHolder.binaryTagHolder(
                "{" + WHO + ":\"" + mind.id() + "\"," + WHAT + ":\"" + choice.id() + "\"}"))).build();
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
        choices.add(new Choice("befinden", "Wie geht es dir?", NamedTextColor.WHITE));
        choices.add(new Choice("neues", "Was gibt es Neues?", NamedTextColor.WHITE));
        choices.add(new Choice("tun", "Was machst du gerade?", NamedTextColor.WHITE));
        if (asks && !offer && taken.isEmpty()) {
            choices.add(new Choice("hilfe", "Kann ich dir helfen?", NamedTextColor.WHITE));
        }
        choices.add(new Choice("witz", "Erzähl einen Witz", NamedTextColor.WHITE));
        if (company.guest(resident).filter(id::equals).isPresent()) {
            choices.add(new Choice("bleib", "Du kannst wieder heimgehen", NamedTextColor.WHITE));
        } else if (real && mind.bonds().standing(id).atLeast(Standing.BEFREUNDET)) {
            choices.add(new Choice("mit", "Kommst du mit?", NamedTextColor.WHITE));
        }
        if (real && Gifts.plain(player.getInventory().getItemInMainHand()) && !today(mind, id, Topic.GESCHENK)) {
            choices.add(new Choice("schenken", "Verschenken, was ich halte", NamedTextColor.AQUA));
        }
        choices.add(SAY);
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
        if (!event.getIdentifier().equals(key) || view == null
            || !(event.getCommonConnection() instanceof PlayerGameConnection connection)) {
            return;
        }
        Player player = connection.getPlayer();
        Resident resident = find(view.getText(WHO));
        String what = view.getText(WHAT);
        if (what == null || tooFast(player)) {
            return;
        }
        if (what.equals("ende")) {
            boolean talked = talking(player);
            leave(player, false);
            player.closeDialog();
            if (talked && resident != null) {
                only(player, resident, "abschied");
            }
            return;
        }
        if (resident == null || !player.hasPermission(PERMISSION) || player.isDead() || !kit.residents().real().watches(player)
            || Kit.distance(resident, player) > TalkAct.REACH || !begin(player, resident)) {
            leave(player, false);
            player.closeDialog();
            return;
        }
        String typed = view.getText(TEXT);
        String asked = what.equals("sagen") ? typed : QUESTIONS.get(what);
        Runnable own = () -> answer(player, resident, what, typed);
        if (asked != null && !asked.isBlank() && kit.residents().hearing().heard(resident, player, asked, () -> {
            if (open(resident, player)) {
                own.run();
            }
        })) {
            show(player, resident, "…", List.of(SAY));
        } else {
            own.run();
        }
    }

    private Resident find(String id) {
        try {
            return id == null ? null : kit.residents().of(UUID.fromString(id)).filter(Resident::alive).orElse(null);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void answer(Player player, Resident resident, String what, String typed) {
        Mind mind = resident.mind();
        UUID id = player.getUniqueId();
        Replies replies = kit.replies();
        switch (what) {
            case "befinden" -> chat(player, resident, replies.wellbeing(mind, id));
            case "neues" -> chat(player, resident, replies.news(mind, id));
            case "tun" -> chat(player, resident, doing(player, resident));
            case "witz" -> chat(player, resident, replies.plain("witz", mind, id));
            case "sagen" -> said(player, resident, typed == null ? "" : typed);
            case "sorry" -> show(player, resident, sorry(player, mind), false);
            case "schenken" -> show(player, resident, gift(player, resident), false);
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
        Mind mind = resident.mind();
        int today = kit.residents().clock().day();
        kit.actor(player).ifPresent(actor -> {
            Integer before = chatted.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>()).put(mind.id(), today);
            if (before == null || before != today) {
                kit.residents().chronicle().bond(mind, actor, CHAT_BOND, BondReason.ALLTAG);
                mind.needs().add(Need.GESELLSCHAFT, 10);
            }
        });
        show(player, resident, answer, false);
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
        UUID id = player.getUniqueId();
        Replies replies = kit.replies();
        Resident meant = kit.residents().living().stream().filter(other -> other != resident && Understanding.mentions(text, other.mind().name()))
            .findFirst().orElse(null);
        Understanding.Intent intent = Understanding.of(text);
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
                    show(player, resident, replies.answer(mind, id, text), false);
                }
            }
            case DANK, WEG, GRUSS, BELEIDIGUNG -> show(player, resident, replies.answer(mind, id, text), false);
            case ABSCHIED -> {
                leave(player, false);
                player.closeDialog();
                only(player, resident, "abschied");
            }
            default -> chat(player, resident, replies.answer(mind, id, text));
        }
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
    }
}
