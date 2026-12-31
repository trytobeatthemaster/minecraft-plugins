package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.Items;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Spots;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Incident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import io.github.trytobeatthemaster.serverplugin.geld.Purse;
import io.github.trytobeatthemaster.serverplugin.geld.Source;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.memory.MemoryKey;
import org.bukkit.inventory.ItemStack;

/** Bitten im Spiel: ausdenken, zusagen, erledigen, belohnen. Die Grenzen stehen im {@link FavorBook}. */
final class FavorDesk {

    /** So viele Bitten stehen in einem Dorf höchstens zugleich offen */
    private static final int PER_VILLAGE = 4;
    private static final double NEIGHBORHOOD = 48;
    private static final double GOLEM_REACH = 32;
    private static final double WATCH_REACH = 24;
    private static final int WATCH_SECONDS = 60;
    private static final int DUSK = 12_500;
    private static final int DAWN = 23_000;
    /** Nicht jeder braucht jeden Tag etwas */
    private static final double NEEDY = 0.7;
    private static final int IDEA_SECONDS = 30;
    private static final double SEEK_REACH = 64;
    private static final double CHILD_REACH = 8;

    private final Kit kit;
    private final Company company;
    private final Purse purse;
    /** Kinder, die gerade für eine Bitte versteckt sind */
    private final Map<UUID, HideAct> hidden = new HashMap<>();
    private long lastTime;
    private int seconds;

    FavorDesk(Kit kit, Company company, Purse purse) {
        this.kit = kit;
        this.company = company;
        this.purse = purse;
        lastTime = kit.now();
    }

    private FavorBook book() {
        return kit.favors();
    }

    // ------------------------------------------------------------------ Reden

    /** Bitte dieses Bewohners, die der Spieler übernommen hat. */
    Optional<Favor> taken(Resident resident, Player player) {
        return book().from(resident.mind().id()).filter(favor -> player.getUniqueId().equals(favor.player));
    }

    /** Bitte, die noch niemand übernommen hat. */
    Optional<Favor> open(Resident resident) {
        return book().from(resident.mind().id()).filter(favor -> !favor.isAccepted());
    }

    /** "Kann ich helfen?" */
    String help(Resident resident, Player player) {
        Mind mind = resident.mind();
        UUID id = player.getUniqueId();
        Optional<Favor> taken = taken(resident, player);
        if (kit.actor(player).isEmpty()) {
            return kit.replies().plain("hilfe.kreativ", mind, id);
        }
        if (taken.isPresent()) {
            return taken.get().done ? payout(resident, player, taken.get())
                : kit.replies().favor("bitte.offen.", mind, id, taken.get());
        }
        if (!mind.bonds().standing(id).atLeast(Standing.FREMD)) {
            return kit.replies().plain("hilfe.kühl", mind, id);
        }
        if (book().acceptedBy(id).size() >= FavorBook.PER_PLAYER) {
            return kit.replies().plain("hilfe.voll", mind, id);
        }
        if (open(resident).isEmpty()) {
            if (book().rewarded(id, kit.now())) {
                return kit.replies().plain("hilfe.später", mind, id);
            }
            consider(resident);
        }
        return open(resident).map(favor -> kit.replies().favor("bitte.", mind, id, favor))
            .orElseGet(() -> kit.replies().plain("hilfe.nein", mind, id));
    }

    /** Überlegt sich etwas, wenn er heute bedürftig ist und das Dorf noch Platz für eine Bitte hat. */
    private void consider(Resident resident) {
        Mind mind = resident.mind();
        long now = kit.now();
        long same = book().all().stream().filter(favor -> !favor.isAccepted())
            .filter(favor -> kit.residents().of(favor.resident).filter(other -> other.village() == resident.village()).isPresent())
            .count();
        if (same < PER_VILLAGE && book().mayAsk(mind.id(), now) && Dice.roll(mind.id(), "bitte", kit.residents().clock().day()) < NEEDY) {
            FavorIdeas.invent(mind, scene(resident), now, kit.random()).ifPresent(favor -> {
                book().ask(favor, now);
                kit.residents().remember();
            });
        }
    }

    private FavorIdeas.Scene scene(Resident resident) {
        Villager villager = resident.villager();
        Location here = villager.getLocation();
        List<FavorIdeas.Neighbor> neighbors = new ArrayList<>();
        for (Resident other : kit.residents().living()) {
            double distance = other.villager().getLocation().distance(here);
            if (other != resident && other.village() == resident.village() && distance <= NEIGHBORHOOD && !spoken(other)) {
                neighbors.add(new FavorIdeas.Neighbor(other.mind().id(), other.mind().name(), other.mind().adult(), distance));
            }
        }
        List<FavorIdeas.Goal> goals = new ArrayList<>();
        Location bell = villager.getMemory(MemoryKey.MEETING_POINT);
        if (bell != null && bell.getWorld() == here.getWorld()) {
            goals.add(new FavorIdeas.Goal("zur Glocke", Spots.point(bell), bell.distance(here)));
        }
        Point favourite = resident.mind().favourite();
        if (favourite != null) {
            goals.add(new FavorIdeas.Goal("zu meinem Lieblingsplatz", favourite, resident.location(favourite).distance(here)));
        }
        // Einmal reparieren hilft nur einem, deshalb fragt auch nur einer
        boolean golem = !hurt(here).isEmpty() && book().all().stream().noneMatch(favor -> favor.kind == Favor.Kind.GOLEM);
        return new FavorIdeas.Scene(neighbors, goals, golem, here.getWorld().getDifficulty() != Difficulty.PEACEFUL);
    }

    /** Kommt schon in einer anderen Bitte vor. */
    private boolean spoken(Resident other) {
        return book().all().stream().anyMatch(favor -> other.mind().id().equals(favor.other));
    }

    private static List<IronGolem> hurt(Location here) {
        return here.getWorld().getNearbyEntitiesByType(IronGolem.class, here, GOLEM_REACH).stream()
            .filter(golem -> golem.getHealth() < golem.getAttribute(Attribute.MAX_HEALTH).getValue()).toList();
    }

    String accept(Resident resident, Player player) {
        Mind mind = resident.mind();
        UUID id = player.getUniqueId();
        Favor favor = open(resident).orElse(null);
        Actor actor = kit.actor(player).orElse(null);
        if (actor == null) {
            return kit.replies().plain("hilfe.kreativ", mind, id);
        }
        if (favor == null || !mind.bonds().standing(id).atLeast(Standing.FREMD)) {
            return kit.replies().plain("hilfe.nein", mind, id);
        }
        if (!book().accept(favor, actor, kit.now())) {
            return kit.replies().plain("hilfe.voll", mind, id);
        }
        kit.residents().remember();
        player.sendMessage(info("Zugesagt: " + favor.summary()).append(Component.space()).append(FavorCommand.link("[Bitten]", "/bitten")));
        return kit.replies().plain("bitte.ja", mind, id);
    }

    String giveBack(Resident resident, Player player) {
        return kit.actor(player).isPresent() && cancel(resident.mind().id(), player.getUniqueId())
            ? kit.replies().plain("bitte.zurueck", resident.mind(), player.getUniqueId())
            : kit.replies().plain("ratlos", resident.mind(), player.getUniqueId());
    }

    /** Auch von weitem. false, wenn es da nichts zurückzugeben gibt. */
    boolean cancel(UUID resident, UUID player) {
        Optional<Favor> favor = book().from(resident);
        if (!book().giveBack(resident, player, kit.now())) {
            return false;
        }
        favor.ifPresent(this::release);
        kit.residents().remember();
        return true;
    }

    /** Lässt alle los, die deswegen unterwegs sind. */
    private void release(Favor favor) {
        if (favor.kind == Favor.Kind.BEGLEITEN) {
            kit.residents().of(favor.resident).ifPresent(company::stop);
        } else if (favor.kind == Favor.Kind.KIND) {
            kit.residents().of(favor.other).ifPresent(child -> {
                company.stop(child);
                HideAct act = hidden.remove(favor.other);
                if (act != null) {
                    kit.residents().dismiss(child, act, Reason.CANCELLED);
                }
            });
        }
    }

    // -------------------------------------------------------------- Erledigen

    /** Hat der Spieler alles dabei? Nur gewöhnliche Gegenstände zählen, nichts mit Namen oder Verzauberung. */
    boolean carries(Player player, Favor favor) {
        Material material = favor.kind.goods() ? Material.matchMaterial(favor.item) : null;
        return material != null && player.getInventory().containsAtLeast(new ItemStack(material), favor.amount);
    }

    /** Übergibt die gewünschte Ware. */
    String hand(Resident resident, Player player) {
        Favor favor = taken(resident, player).orElse(null);
        if (favor == null || favor.done || kit.actor(player).isEmpty() || !carries(player, favor)) {
            return help(resident, player);
        }
        player.getInventory().removeItem(new ItemStack(Material.matchMaterial(favor.item), favor.amount));
        return payout(resident, player, favor);
    }

    /** Was dieser Spieler hier ausrichten soll. */
    Optional<Favor> message(Resident receiver, Player player) {
        return book().acceptedBy(player.getUniqueId()).stream().filter(favor -> !favor.done && receiver.mind().id().equals(favor.other)
            && (favor.kind == Favor.Kind.BOTSCHAFT || favor.kind == Favor.Kind.FRIEDEN)).findFirst();
    }

    String deliver(Resident receiver, Player player) {
        Favor favor = message(receiver, player).orElse(null);
        if (favor == null || kit.actor(player).isEmpty()) {
            return kit.replies().plain("ratlos", receiver.mind(), player.getUniqueId());
        }
        boolean peace = favor.kind == Favor.Kind.FRIEDEN;
        if (peace) {
            kit.residents().of(favor.resident).ifPresent(other -> kit.residents().chronicle().reconciled(receiver.mind(), other.mind()));
        }
        done(favor, player);
        return kit.words().say(peace ? "frieden" : "botschaft", receiver.mind()).to(player.getUniqueId())
            .fill("wer", favor.residentName).answer();
    }

    /** Geht gemeinsam los, wenn die Bitte ein Weg ist. */
    String setOut(Resident resident, Player player) {
        Mind mind = resident.mind();
        Favor favor = taken(resident, player).filter(found -> found.kind == Favor.Kind.BEGLEITEN && !found.done).orElse(null);
        if (favor == null || kit.actor(player).isEmpty()) {
            return help(resident, player);
        }
        if (resident.villager().getWorld().getTime() >= Company.BEDTIME) {
            return kit.replies().plain("begleiten.spät", mind, player.getUniqueId());
        }
        boolean off = company.guide(resident, player, resident.location(favor.goal), () -> {
            kit.loud(resident, "begleiten.ziel", player);
            arrive(resident, player.getUniqueId(), favor);
        });
        return kit.replies().plain(off ? "begleiten.los" : "beschäftigt", mind, player.getUniqueId());
    }

    private void arrive(Resident resident, UUID player, Favor favor) {
        Player guest = kit.playing(player);
        if (guest != null && !favor.done && book().all().contains(favor)) {
            done(favor, guest);
        }
    }

    private void done(Favor favor, Player player) {
        favor.done = true;
        kit.residents().remember();
        player.sendActionBar(Component.text("Erledigt! " + favor.residentName + " möchte sich bedanken.", NamedTextColor.GREEN));
    }

    /**
     * Dank und Lohn, je Bitte genau einmal. Erst wird die Bitte gestrichen, dann gegeben.
     *
     * @return was er dazu sagt
     */
    String payout(Resident resident, Player player, Favor favor) {
        Mind mind = resident.mind();
        Actor actor = kit.actor(player).orElse(null);
        if (actor == null) {
            return kit.replies().plain("hilfe.kreativ", mind, player.getUniqueId());
        }
        boolean paid = book().finish(favor, actor, kit.now());
        kit.residents().remember();
        kit.residents().chronicle().witnessed(Incident.by(actor, Topic.BITTE_ERFUELLT, mind.id()),
            Spots.point(resident.villager().getLocation()), mind, List.of());
        if (paid) {
            Gifts.reward(mind, favor.kind.big(), kit.random()).forEach(item -> Items.give(player, item));
            purse.earn(player, Source.FAVORS, favor.kind.taler(), "Gefallen für " + mind.name());
        }
        // Ware und Lohn sollen denselben Stand haben wie die gestrichene Bitte
        player.saveData();
        resident.hand().sound(Sound.ENTITY_VILLAGER_CELEBRATE, 0.6f, 1.1f);
        resident.hand().particles(Particle.HEART, 4);
        return paid ? kit.replies().favor("bitte.dank.", mind, player.getUniqueId(), favor)
            : kit.replies().plain("bitte.lohnstill", mind, player.getUniqueId());
    }

    /** Der Spieler hat einen Golem repariert. */
    void golemHealed(Player player, IronGolem golem) {
        book().acceptedBy(player.getUniqueId()).stream().filter(favor -> favor.kind == Favor.Kind.GOLEM && !favor.done)
            .filter(favor -> kit.residents().of(favor.resident).filter(Resident::alive).filter(resident ->
                resident.villager().getWorld() == golem.getWorld()
                    && resident.villager().getLocation().distance(golem.getLocation()) <= NEIGHBORHOOD).isPresent())
            .findFirst().ifPresent(favor -> done(favor, player));
    }

    // ------------------------------------------------------------------- Takt

    /** Jede Sekunde. */
    void tick() {
        long now = kit.now();
        book().hold(now - lastTime, id -> kit.playing(id) != null);
        lastTime = now;
        for (Favor broken : book().expire(now)) {
            disappoint(broken);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (kit.actor(player).isPresent()) {
                book().acceptedBy(player.getUniqueId()).stream().filter(favor -> !favor.done).forEach(favor -> pursue(favor, player));
            }
        }
        if (++seconds % IDEA_SECONDS == 0) {
            List<Resident> close = kit.residents().near().stream().filter(resident -> resident.alive() && !resident.villager().isSleeping())
                .toList();
            if (!close.isEmpty()) {
                consider(close.get(kit.random().nextInt(close.size())));
            }
        }
    }

    private void disappoint(Favor favor) {
        release(favor);
        kit.residents().remember();
        Player player = kit.playing(favor.player);
        Resident resident = kit.residents().of(favor.resident).orElse(null);
        if (player != null && resident != null && possible(favor, resident)) {
            kit.residents().chronicle().witnessed(Incident.by(kit.actor(player).orElseThrow(), Topic.VERSPRECHEN_GEBROCHEN,
                resident.mind().id()), Spots.point(resident.villager().getLocation()), resident.mind(), List.of());
            player.sendMessage(info(favor.residentName + " hat vergeblich auf dich gewartet. Eine Entschuldigung hilft bestimmt."));
        }
    }

    /** Ob es überhaupt zu schaffen war. Dafür, dass jemand verschwindet, kann der Spieler nichts. */
    private boolean possible(Favor favor, Resident resident) {
        return (favor.other == null || kit.residents().of(favor.other).filter(Resident::alive).isPresent())
            && (favor.kind != Favor.Kind.GOLEM || !hurt(resident.villager().getLocation()).isEmpty());
    }

    private void pursue(Favor favor, Player player) {
        if (favor.kind == Favor.Kind.WACHE) {
            long time = player.getWorld().getTime();
            Resident resident = kit.residents().of(favor.resident).orElse(null);
            if (time >= DUSK && time < DAWN && resident != null && Kit.distance(resident, player) <= WATCH_REACH
                && ++favor.progress >= WATCH_SECONDS) {
                done(favor, player);
            }
        } else if (favor.kind == Favor.Kind.KIND) {
            Resident child = kit.residents().of(favor.other).filter(Resident::alive).orElse(null);
            Resident parent = kit.residents().of(favor.resident).filter(Resident::alive).orElse(null);
            if (child != null && parent != null && player.getWorld().getTime() < Company.BEDTIME) {
                seek(favor, player, child, parent);
            }
        }
    }

    private void seek(Favor favor, Player player, Resident child, Resident parent) {
        UUID id = child.mind().id();
        if (favor.progress > 0) {
            if (company.guest(child).isEmpty() && Kit.distance(child, player) <= CHILD_REACH) {
                bring(favor, player, child, parent);
            }
        } else if (!hidden.containsKey(id) && Kit.distance(child, player) <= SEEK_REACH && !child.held()) {
            HideAct act = new HideAct(kit, child, player.getUniqueId(), parent.villager().getLocation());
            // Vorher eintragen, damit das Ende sicher danach kommt
            hidden.put(id, act);
            if (!kit.residents().take(child, Priority.BEGLEITUNG, act, reason -> {
                hidden.remove(id, act);
                if (reason == null && book().all().contains(favor)) {
                    favor.progress = 1;
                    kit.residents().remember();
                    kit.loud(child, "kind.gefunden", player);
                }
            })) {
                hidden.remove(id, act);
            }
        }
    }

    private void bring(Favor favor, Player player, Resident child, Resident parent) {
        if (company.bring(child, player, () -> parent.villager().getLocation(), () -> arrive(parent, player.getUniqueId(), favor))) {
            kit.murmur(child, "kind.heim", player);
        }
    }

    // --------------------------------------------------------------- Auskunft

    /** Sonst darf man seine Zusagen nur ansehen. */
    boolean plays(Player player) {
        return kit.actor(player).isPresent();
    }

    List<Favor> of(Player player) {
        return book().acceptedBy(player.getUniqueId());
    }

    /** Bewohner mit einer erledigten Bitte dieses Spielers. */
    Set<UUID> grateful(Player player) {
        Set<UUID> grateful = new HashSet<>();
        of(player).stream().filter(Favor::isDone).forEach(favor -> grateful.add(favor.resident));
        return grateful;
    }

    Location where(Favor favor) {
        return kit.residents().of(favor.done || favor.other == null || favor.kind == Favor.Kind.KIND ? favor.resident : favor.other)
            .map(resident -> resident.villager().getLocation()).orElse(null);
    }

    double daysLeft(Favor favor) {
        return Math.max(0, favor.until - kit.now()) / (double) VillageClock.DAY;
    }

    /** Mit eigenem Zeichen, die Schneeflocke gehört Wichtigerem. */
    static Component info(String text) {
        return Component.text("✉ ", NamedTextColor.YELLOW).append(Component.text(text, NamedTextColor.WHITE));
    }
}
