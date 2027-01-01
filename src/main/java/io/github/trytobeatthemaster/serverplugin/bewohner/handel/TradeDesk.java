package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import io.github.trytobeatthemaster.serverplugin.Items;
import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.Residents;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import io.github.trytobeatthemaster.serverplugin.geld.Purse;
import io.github.trytobeatthemaster.serverplugin.geld.Source;
import io.github.trytobeatthemaster.serverplugin.geld.Taler;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Schließt Geschäfte ab. Jeder Knopf wird hier neu nachgerechnet, dem Client wird nichts geglaubt. */
public final class TradeDesk implements Bargains {

    private final Residents residents;
    private final Purse purse;
    private final TradeBook book;
    private final VillageStock stock;

    public TradeDesk(Residents residents, Purse purse) {
        this.residents = residents;
        this.purse = purse;
        book = residents.trades();
        stock = new EstimatedStock(book, () -> residents.clock().day(), this::professions);
    }

    private List<String> professions(String village) {
        return residents.living().stream().filter(resident -> resident.village().id().equals(village))
            .map(resident -> resident.mind().adult() ? resident.mind().profession() : "none").toList();
    }

    // -------------------------------------------------------------- Angebot

    @Override
    public boolean trades(Resident who) {
        return who.mind().adult() && who.villager().isAdult();
    }

    private List<Offer> offers(Resident who, UUID player) {
        return selection(who, player, book.soft(player, who.mind().id(), today())).today();
    }

    private Offers selection(Resident who, UUID player, boolean word) {
        Mind mind = who.mind();
        return new Offers(mind.id(), who.villager().getProfession().getKey().getKey(), trades(who), mind.bonds().standing(player), word,
            mind.traits().get(Trait.GROSSZUEGIG), today(), book.fetched(player, mind.id(), today()),
            good -> Supply.of(stock.level(who.village().id(), good)));
    }

    /** Warum es gerade gar kein Geschäft gibt, sonst null. */
    private Answer refusal(Resident who, Player player) {
        UUID id = player.getUniqueId();
        if (residents.real().actor(player).isEmpty()) {
            return new Answer(Occasion.KREATIV);
        }
        if (!who.mind().bonds().standing(id).atLeast(Standing.MISSTRAUISCH)) {
            return new Answer(Occasion.VERFEINDET);
        }
        if (left(who, id) == 0) {
            return new Answer(Occasion.GENUG_HEUTE, null, soon());
        }
        return offers(who, id).isEmpty() ? new Answer(Occasion.NICHTS_DA) : null;
    }

    /** Wann der nächste Dorftag beginnt. "Morgen" klänge nach dem echten Tag. */
    private String soon() {
        int minutes = residents.clock().minutesLeft();
        return minutes == 1 ? "in etwa einer Minute" : "in etwa " + minutes + " Minuten";
    }

    private int left(Resident who, UUID player) {
        return book.left(player, who.village().id(), today());
    }

    private int today() {
        return residents.clock().day();
    }

    @Override
    public Answer opening(Resident who, Player player) {
        return Objects.requireNonNullElseGet(refusal(who, player), () -> new Answer(Occasion.ANGEBOT));
    }

    @Override
    public List<Bargain> open(Resident who, Player player) {
        if (refusal(who, player) != null) {
            return List.of();
        }
        UUID id = player.getUniqueId();
        return describe(player, offers(who, id), book.fetched(id, who.mind().id(), today()), false);
    }

    @Override
    public List<Bargain> display(Resident who, Player player) {
        UUID id = player.getUniqueId();
        if (residents.real().actor(player).isEmpty()) {
            return List.of();
        }
        Offers offers = selection(who, id, book.soft(id, who.mind().id(), today()));
        List<Bargain> display = new ArrayList<>(describe(player, offers.today(), offers.fetched(), left(who, id) == 0));
        for (Wares.Ware ware : offers.soldOut()) {
            Bargain.Icon icon = new Bargain.Icon(ware.item(), ware.amount(), Offer.Kind.KAUF, ware.item().equals(offers.fetched()));
            display.add(new Bargain("", ware.pack(), "", "Gesperrt: Vorrat aufgebraucht", false, ware.words(), icon));
        }
        return display;
    }

    private List<Offer> available(Resident who, Player player) {
        UUID id = player.getUniqueId();
        if (residents.real().actor(player).isEmpty() || left(who, id) == 0 || purse.isClosed()) {
            return List.of();
        }
        return selection(who, id, book.soft(id, who.mind().id(), today())).requests();
    }

    @Override
    public List<Bargain> requests(Resident who, Player player) {
        return describe(player, available(who, player), null, false);
    }

    @Override
    public Optional<Answer> fetch(Resident who, Player player, String id) {
        for (Offer offer : available(who, player)) {
            if (offer.id().equals(id) && book.fetch(residents.real().actor(player).orElseThrow(), who.mind().id(), offer.ware(), today())) {
                residents.remember();
                return Optional.of(new Answer(Occasion.BESORGT, offer.ware().pack()));
            }
        }
        return Optional.empty();
    }

    private List<Bargain> describe(Player player, List<Offer> offers, String fetched, boolean finished) {
        long balance = purse.balance(player);
        long earnable = purse.leftToday(player, Source.SALES);
        return offers.stream().map(offer -> {
            Hold hold = new Hold(player);
            int has = offer.raw() == null ? 0 : hold.count(offer.raw());
            String need = offer.raw() == null ? "Preis: " + Taler.format(offer.price())
                : "Dabei: " + has + " von " + offer.rawAmount() + ". " + offer.raw().kinds();
            String reason = finished ? "Tagesgrenze für dieses Dorf" : purse.isClosed() ? "Bank geschlossen"
                : offer.kind() == Offer.Kind.ABGABE && earnable < offer.price() ? "Tagesgrenze fürs Verkaufen"
                : offer.raw() == null && balance < offer.price() ? "Es fehlen " + Taler.format(offer.price() - balance)
                : has < offer.rawAmount() ? "Es fehlen " + (offer.rawAmount() - has) + " " + offer.raw().label()
                : null;
            if (reason == null && offer.ware() != null) {
                if (offer.raw() != null) {
                    hold.take(offer.raw(), offer.rawAmount());
                }
                if (!hold.put(goods(offer.ware()))) {
                    reason = "Inventar voll";
                }
            }
            boolean special = offer.ware() != null && offer.ware().item().equals(fetched);
            return new Bargain(offer.id(), offer.label(), offer.line(), reason == null ? need : "Gesperrt: " + reason + ". " + need,
                reason == null, offer.words(), offer.icon(special));
        }).toList();
    }

    @Override
    public String stock(Resident who) {
        return Wares.RAW.stream().map(raw -> raw.good().title() + " "
            + Supply.of(stock.level(who.village().id(), raw.good())).word()).collect(Collectors.joining(", "));
    }

    @Override
    public String note(Resident who, Player player) {
        int left = left(who, player.getUniqueId());
        return "Du hast " + Taler.format(purse.balance(player)) + ". " + (left == 0 ? "In diesem Dorf geht es " + soon() + " weiter."
            : "Heute in diesem Dorf noch " + (left == 1 ? "ein Geschäft." : left + " Geschäfte."));
    }

    // ------------------------------------------------------------- Abschluss

    private Optional<Offer> find(Resident who, Player player, String id) {
        return offers(who, player.getUniqueId()).stream().filter(offer -> offer.id().equals(id)).findFirst();
    }

    @Override
    public Answer gone(Resident who, Player player, String id) {
        Answer refusal = refusal(who, player);
        if (refusal != null) {
            return refusal;
        }
        return find(who, player, id).isPresent() ? null : new Answer(offers(who, player.getUniqueId()).stream()
            .anyMatch(offer -> id.startsWith(offer.thing() + ".")) ? Occasion.NEUER_PREIS : Occasion.WEG);
    }

    @Override
    public Answer close(Resident who, Player player, String id) {
        Answer gone = gone(who, player, id);
        if (gone != null) {
            return gone;
        }
        if (purse.isClosed()) {
            return new Answer(Occasion.BANK_ZU);
        }
        Offer offer = find(who, player, id).orElseThrow();
        Actor actor = residents.real().actor(player).orElseThrow();
        Answer answer = switch (offer.kind()) {
            case KAUF -> buy(who, player, offer);
            case ABGABE -> give(who, player, offer);
            case TAUSCH -> swap(player, offer);
        };
        if (answer.occasion().deal()) {
            book(who, actor, offer);
            // Das Konto ist nach einer Sekunde auf der Platte, das Inventar sonst erst Minuten später
            player.saveData();
            who.villager().getWorld().playSound(who.villager().getLocation(), Sound.ENTITY_VILLAGER_YES, 0.7f, 1);
        }
        return answer;
    }

    private Answer buy(Resident who, Player player, Offer offer) {
        Hold hold = new Hold(player);
        if (!hold.put(goods(offer.ware()))) {
            return new Answer(Occasion.INVENTAR_VOLL);
        }
        long balance = purse.balance(player);
        if (balance < offer.price()) {
            return new Answer(Occasion.ZU_ARM, Taler.format(offer.price() - balance));
        }
        if (!purse.pay(player, offer.price(), offer.ware().pack() + " von " + who.mind().name())) {
            return new Answer(Occasion.BANK_ZU);
        }
        hold.apply(player);
        return new Answer(Occasion.GEKAUFT, offer.ware().pack());
    }

    private Answer give(Resident who, Player player, Offer offer) {
        Hold hold = new Hold(player);
        int has = hold.count(offer.raw());
        if (has < offer.rawAmount()) {
            return missing(offer, has);
        }
        // Sonst gäbe er etwas her und bekäme dafür nicht alles
        if (purse.leftToday(player, Source.SALES) < offer.price()) {
            return new Answer(Occasion.TAGESGRENZE);
        }
        hold.take(offer.raw(), offer.rawAmount());
        hold.apply(player);
        // Erst ist die Ware auf der Platte weg, dann kommt das Geld. Umgekehrt wäre nach einem Absturz beides da
        player.saveData();
        purse.earn(player, Source.SALES, offer.price(), offer.rawPack() + " an " + who.mind().name());
        return new Answer(Occasion.ABGEGEBEN, offer.rawPack());
    }

    private static Answer swap(Player player, Offer offer) {
        Hold hold = new Hold(player);
        int has = hold.count(offer.raw());
        if (has < offer.rawAmount()) {
            return missing(offer, has);
        }
        hold.take(offer.raw(), offer.rawAmount());
        if (!hold.put(goods(offer.ware()))) {
            return new Answer(Occasion.INVENTAR_VOLL);
        }
        hold.apply(player);
        return new Answer(Occasion.GETAUSCHT, offer.ware().pack());
    }

    private static Answer missing(Offer offer, int has) {
        return new Answer(Occasion.ZU_WENIG, offer.rawAmount() - has + " " + offer.raw().label());
    }

    private void book(Resident who, Actor actor, Offer offer) {
        String village = who.village().id();
        if (offer.ware() != null && offer.ware().from() != null) {
            stock.move(village, offer.ware().from(), -1);
        }
        if (offer.raw() != null) {
            stock.move(village, offer.raw().good(), Wares.Raw.LOADS * offer.packs());
        }
        book.dealt(actor, village, today());
        residents.remember();
    }

    private static ItemStack goods(Wares.Ware ware) {
        ItemStack item = new ItemStack(Material.matchMaterial(ware.item()), ware.amount());
        item.lore(List.of(Component.text("Aus dem Dorf", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        return Items.bought(item);
    }

    // --------------------------------------------------------------- Feilschen

    @Override
    public boolean mayHaggle(Resident who, Player player) {
        UUID id = player.getUniqueId();
        return !purse.isClosed() && refusal(who, player) == null && !book.asked(id, who.mind().id(), today())
            && !selection(who, id, false).today().equals(selection(who, id, true).today());
    }

    @Override
    public boolean canYield(Resident who, Player player) {
        return mayHaggle(who, player) && softens(who, player);
    }

    private boolean softens(Resident who, Player player) {
        Mind mind = who.mind();
        UUID id = player.getUniqueId();
        return Haggling.softens(mind.id(), mind.traits().get(Trait.GROSSZUEGIG), id, mind.bonds().standing(id), today());
    }

    @Override
    public Answer haggle(Resident who, Player player) {
        if (!mayHaggle(who, player)) {
            Answer opening = opening(who, player);
            return opening.occasion() == Occasion.ANGEBOT ? new Answer(Occasion.BLEIBT_HART) : opening;
        }
        boolean softens = softens(who, player);
        book.ask(residents.real().actor(player).orElseThrow(), who.mind().id(), softens, today());
        residents.remember();
        return new Answer(softens ? Occasion.GIBT_NACH : Occasion.BLEIBT_HART);
    }
}
