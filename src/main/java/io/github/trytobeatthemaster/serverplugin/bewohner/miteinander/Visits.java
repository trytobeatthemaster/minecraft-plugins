package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.Items;
import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Spots;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.BondReason;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Gathering;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Section;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;

/** Bewohner, die von sich aus auf Spieler zugehen, und Spieler, die sich zu einer Runde stellen. Alles mit viel Ruhe. */
final class Visits {

    /** So lange lassen alle einen Spieler danach in Frieden */
    private static final int PAUSE = 60 * 20;
    /** Ein Gruß oder ein Ausweichen ist noch kein Besuch */
    private static final int SHORT_PAUSE = 25 * 20;
    private static final int AVOID_PAUSE = 45 * 20;
    /** Fremden ruft höchstens so oft jemand etwas zu, sonst hört man vor lauter Grüßen die Gespräche nicht */
    private static final int STRANGER_PAUSE = 60 * 20;
    private static final int DANGER = 16;
    /** So lange nach dem letzten Block gilt jemand noch als beschäftigt */
    private static final int BUILD_PAUSE = 20 * 20;
    private static final double WEAK = 0.4;
    /** So lange ohne Eingabe, dann ist niemand mehr am Rechner */
    private static final int AWAY_SECONDS = 120;
    private static final int LOOK_TICKS = 45;
    private static final double JOIN_REACH = 5;
    private static final int JOIN_SECONDS = 8;
    private static final Set<String> JOINABLE = Set.of("singen", "abendwache", "schippen", "mittagsrunde", "klatschrunde");
    private static final double JOIN_BOND = 2;

    private final Kit kit;
    private final TalkDesk talks;
    private final FavorDesk favors;
    private final boolean asks;
    private final Map<UUID, Long> quietUntil = new HashMap<>();
    private final Map<UUID, Long> avoidAt = new HashMap<>();
    private final Map<UUID, Long> builtAt = new HashMap<>();
    /** Wer im Kreativmodus schon gegrüßt wurde, das merkt sich niemand dauerhaft */
    private final Map<UUID, Set<UUID>> waved = new HashMap<>();
    private final Map<UUID, Integer> pranked = new HashMap<>();
    /** Wer wem an welchem Dorftag schon wegen seiner Bitte gewinkt hat */
    private final Map<UUID, Map<UUID, Integer>> asked = new HashMap<>();
    private final Map<UUID, Integer> joining = new HashMap<>();
    private final Map<UUID, Integer> joined = new HashMap<>();

    Visits(Kit kit, TalkDesk talks, FavorDesk favors, boolean asks) {
        this.kit = kit;
        this.talks = talks;
        this.favors = favors;
        this.asks = asks;
    }

    /** Jede Sekunde. */
    void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (kit.residents().real().watches(player)) {
                join(player);
                visit(player);
            } else {
                joining.remove(player.getUniqueId());
            }
        }
    }

    void forget(Player player) {
        UUID id = player.getUniqueId();
        List.of(quietUntil, builtAt, waved, joining, asked).forEach(map -> map.remove(id));
    }

    // ----------------------------------------------------------------- Besuch

    private void visit(Player player) {
        UUID id = player.getUniqueId();
        boolean resting = Kit.tick() < quietUntil.getOrDefault(id, 0L);
        Set<UUID> grateful = asks ? favors.grateful(player) : Set.of();
        if (talks.talking(player) || resting && grateful.isEmpty()
            || Section.at((int) player.getWorld().getTime()) == Section.NACHT) {
            return;
        }
        List<Resident> around = kit.residents().near().stream().filter(resident -> free(resident) && Kit.distance(resident, player) <= Approach.WAVE)
            .sorted(Comparator.comparingDouble(resident -> Kit.distance(resident, player))).toList();
        if (around.isEmpty() || occupied(player)) {
            return;
        }
        for (Resident resident : around) {
            Mind mind = resident.mind();
            if (resting && !grateful.contains(mind.id()) || !resident.villager().hasLineOfSight(player)) {
                continue;
            }
            Approach.Move move = Approach.choose(mind, id, scene(player, resident, grateful), kit.now(), kit.residents().clock().day(),
                kit.random());
            if (move != Approach.Move.NICHTS && begin(move, player, resident)) {
                quietUntil.put(id, Kit.tick() + switch (move) {
                    case GRUSS -> mind.bonds().standing(id).atLeast(Standing.BEKANNT) ? SHORT_PAUSE : STRANGER_PAUSE;
                    case AUSWEICHEN -> SHORT_PAUSE;
                    default -> PAUSE;
                });
                return;
            }
        }
    }

    private static boolean free(Resident resident) {
        return resident.alive() && !resident.held() && !resident.villager().isSleeping()
            && resident.priority().compareTo(Priority.ALLTAG) >= 0;
    }

    private Approach.Scene scene(Player player, Resident resident, Set<UUID> grateful) {
        UUID id = player.getUniqueId();
        Mind mind = resident.mind();
        boolean real = kit.actor(player).isPresent();
        boolean greeted = real ? mind.metToday(id) : waved.getOrDefault(id, Set.of()).contains(mind.id());
        boolean busy = !resident.hand().bubbles().audience(resident.villager()).contains(player);
        int day = kit.residents().clock().day();
        return new Approach.Scene(Kit.distance(resident, player), real, busy && !grateful.contains(mind.id()), greeted,
            grateful.contains(mind.id()), asks && asked(player, resident) != day && favors.open(resident).isPresent(), true, pranked.getOrDefault(id, -1) != day);
    }

    private int asked(Player player, Resident resident) {
        return asked.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(resident.mind().id(), -1);
    }

    /** Hat gerade einen Block gesetzt oder abgebaut. */
    void building(Player player) {
        builtAt.put(player.getUniqueId(), Kit.tick());
    }

    /** Kämpft, baut, handelt, schläft, ist weg, schwer verletzt, hat ein Fenster offen oder mit /ruhe um Ruhe gebeten. */
    private boolean occupied(Player player) {
        InventoryType open = player.getOpenInventory().getType();
        long built = builtAt.getOrDefault(player.getUniqueId(), -(long) BUILD_PAUSE);
        return open != InventoryType.CRAFTING && open != InventoryType.CREATIVE || player.isSleeping() || player.isGliding()
            || player.isDead()
            || kit.residents().hearing().resting(player) || player.getIdleDuration().toSeconds() >= AWAY_SECONDS || Kit.tick() - built < BUILD_PAUSE
            || player.getHealth() < WEAK * player.getAttribute(Attribute.MAX_HEALTH).getValue()
            || player.getNoDamageTicks() > player.getMaximumNoDamageTicks() / 2
            || player.getWorld().getNearbyEntitiesByType(Monster.class, player.getLocation(), DANGER).stream()
                .anyMatch(monster -> player.equals(monster.getTarget()));
    }

    private boolean begin(Approach.Move move, Player player, Resident resident) {
        return switch (move) {
            case LOHN -> approach(resident, player, true, Material.COOKIE, () -> thank(resident, player));
            case GRUSS -> approach(resident, player, false, null, () -> greet(resident, player));
            case KLEINIGKEIT -> approach(resident, player, true, Material.COOKIE, () -> present(resident, player));
            case BITTE -> approach(resident, player, false, null, () -> {
                asked.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>()).put(resident.mind().id(), kit.residents().clock().day());
                kit.loud(resident, "bitte.winken", player);
                talks.waved(player, resident);
            });
            case AUSWEICHEN -> avoid(resident, player);
            case STREICH -> prank(resident, player);
            case NICHTS -> false;
        };
    }

    private boolean approach(Resident resident, Player player, boolean walks, Material prop, Runnable there) {
        return kit.residents().take(resident, Priority.GESPRAECH,
            new ApproachAct(resident, player, walks, Stagehand.STROLL, prop, LOOK_TICKS, there), reason -> { });
    }

    private void greet(Resident resident, Player player) {
        UUID id = player.getUniqueId();
        // Erst reden, dann merken: Danach wäre auch ein Neuer schon bekannt
        kit.loud(resident, "ruf", player);
        talks.hint(player, resident);
        Optional<Actor> actor = kit.actor(player);
        actor.ifPresentOrElse(real -> kit.residents().chronicle().greeted(resident.mind(), real),
            () -> waved.computeIfAbsent(id, key -> new HashSet<>()).add(resident.mind().id()));
    }

    private void thank(Resident resident, Player player) {
        favors.taken(resident, player).filter(Favor::isDone).filter(favor -> kit.actor(player).isPresent())
            .ifPresent(favor -> kit.loud(resident, favors.payout(resident, player, favor)));
    }

    private void present(Resident resident, Player player) {
        Mind mind = resident.mind();
        UUID id = player.getUniqueId();
        Actor actor = kit.actor(player).orElse(null);
        if (actor == null || !kit.favors().present(actor, kit.now())) {
            return;
        }
        boolean keepsake = mind.bonds().standing(id) == Standing.ENG_BEFREUNDET && !mind.bonds().hasKeepsake(id);
        String text = kit.replies().plain(keepsake ? "andenken" : "schenkt", mind, id);
        kit.residents().chronicle().greeted(mind, actor);
        kit.residents().chronicle().presented(mind, actor, keepsake);
        kit.residents().remember();
        ItemStack item = keepsake ? Gifts.keepsake(mind, player.getName()) : Gifts.trifle(kit.random());
        Items.give(player, item);
        player.saveData();
        kit.loud(resident, text);
        resident.hand().particles(Particle.HEART, 3);
        resident.hand().sound(Sound.ENTITY_VILLAGER_YES, 0.5f, 1.1f);
    }

    private boolean avoid(Resident resident, Player player) {
        UUID id = resident.mind().id();
        if (Kit.tick() < avoidAt.getOrDefault(id, 0L) || !kit.residents().take(resident, Priority.GESPRAECH,
            new AvoidAct(resident, player, Stagehand.HURRY), reason -> { })) {
            return false;
        }
        avoidAt.put(id, Kit.tick() + AVOID_PAUSE);
        kit.loud(resident, "abweisend", player);
        return true;
    }

    private boolean prank(Resident resident, Player player) {
        boolean ball = kit.random().nextBoolean() && resident.villager().getWorld().hasStorm();
        boolean begun = ball ? approach(resident, player, false, Material.SNOWBALL, () -> {
            kit.residents().lob(resident, player.getEyeLocation());
            kit.loud(resident, "streich.ball", player);
        }) : kit.residents().take(resident, Priority.GESPRAECH, new PrankAct(kit, resident, player), reason -> { });
        if (begun) {
            pranked.put(player.getUniqueId(), kit.residents().clock().day());
        }
        return begun;
    }

    // --------------------------------------------------------------- Mitmachen

    /** Wer sich zu einer Runde stellt und kurz bleibt, gehört dazu. Einmal am Tag. */
    private void join(Player player) {
        UUID id = player.getUniqueId();
        int day = kit.residents().clock().day();
        Actor actor = kit.actor(player).orElse(null);
        Gathering round = actor == null || joined.getOrDefault(id, -1) == day ? null : round(player);
        if (round == null) {
            joining.remove(id);
            return;
        }
        if (joining.merge(id, 1, Integer::sum) < JOIN_SECONDS) {
            return;
        }
        joining.remove(id);
        joined.put(id, day);
        List<Resident> members = round.members().stream().map(member -> kit.residents().of(member)).flatMap(Optional::stream)
            .filter(Resident::alive).toList();
        for (Resident member : members) {
            talks.remember(member, actor, Topic.GESPRAECH);
            kit.residents().chronicle().bond(member.mind(), actor, JOIN_BOND, BondReason.ALLTAG);
        }
        if (!members.isEmpty()) {
            kit.loud(members.getFirst(), "mitmachen", player);
        }
    }

    private Gathering round(Player player) {
        return kit.residents().near().stream().filter(resident -> resident.alive() && Kit.distance(resident, player) <= JOIN_REACH)
            .map(Resident::village).distinct().flatMap(village -> village.gatherings().stream())
            .filter(gathering -> JOINABLE.contains(gathering.deed().id()) && gathering.phase() == Gathering.Phase.TUN
                && gathering.place().distance(Spots.point(player.getLocation())) <= JOIN_REACH + 2)
            .findFirst().orElse(null);
    }
}
