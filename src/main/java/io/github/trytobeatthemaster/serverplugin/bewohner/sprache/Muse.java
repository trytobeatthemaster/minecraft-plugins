package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.Residents;
import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.Words;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Bonds;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Memory;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Names;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Section;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import io.github.trytobeatthemaster.serverplugin.ki.AiTalks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Freie Antworten mit dem Sprachmodell: sammelt, was der Bewohner weiß und sieht, fragt und prüft. Aus einer Antwort entsteht
 * nie von selbst eine Wirkung. Nur im Haupt-Thread.
 */
public final class Muse implements Tongue {

    private static final int MOST_MEMORIES = 3;
    private static final int MOST_NEWS = 3;
    private static final double FAINTEST = 10;
    private static final double LACKING = 30;
    private static final double HURT = 0.6;

    private final Residents residents;
    private final AiTalks ai;
    private final OptOut optOut;
    private final Function<UUID, List<String>> aliases;
    private final String instructions = Prompt.instructions();
    /** Namen von Spielern, die nicht da sind. Der Server liest sie sonst jedes Mal von der Platte */
    private final Map<UUID, Optional<String>> absent = new HashMap<>();

    /** @param aliases wie ein Spieler sonst noch heißt, auch wenn er nicht da ist */
    public Muse(Residents residents, AiTalks ai, OptOut optOut, Function<UUID, List<String>> aliases) {
        this.residents = residents;
        this.ai = ai;
        this.optOut = optOut;
        this.aliases = aliases;
    }

    @Override
    public boolean answer(Resident who, Player player, Talk talk, Consumer<Said> then, Runnable book) {
        if (optOut.has(player) || !ai.ready(player.getUniqueId())) {
            return false;
        }
        Masks masks = masks(who.mind(), player);
        Prompt prompt = Prompt.of(moment(who, player, talk, masks), masks);
        String self = who.mind().name();
        return ai.ask(player.getUniqueId(), instructions, Prompt.SCHEMA, prompt.blocks(), json -> {
            ReplyRules.Verdict verdict = json == null ? null : ReplyRules.check(json, talk, self, masks);
            if (verdict != null && verdict.said() != null) {
                then.accept(verdict.said());
                return;
            }
            if (verdict != null) {
                ai.refused(verdict.fault().title());
            }
            book.run();
        });
    }

    // ------------------------------------------------------------------- Namen

    /** Alle Spieler, die hier jemand kennt oder die gerade da sind, und alle Bewohner, die ein Spieler benannt hat. */
    public Masks masks(Mind self, Player visitor) {
        Masks masks = new Masks();
        masks.visitor(visitor.getUniqueId(), visitor.getName());
        for (Player player : Bukkit.getOnlinePlayers()) {
            player(masks, player.getUniqueId(), player.getName());
        }
        if (self != null && !Names.ours(self.name())) {
            masks.self(self.id(), self.name());
        }
        for (Resident resident : residents.living()) {
            Mind mind = resident.mind();
            mind.bonds().all().entrySet().stream().filter(entry -> entry.getValue().player()).map(Map.Entry::getKey)
                .filter(id -> masks.slot(id) == null).forEach(id -> absent(id).ifPresent(name -> player(masks, id, name)));
            if (!Names.ours(mind.name())) {
                masks.neighbour(mind.id(), mind.name());
            }
        }
        return masks;
    }

    private void player(Masks masks, UUID id, String name) {
        masks.player(id, name);
        aliases.apply(id).forEach(alias -> masks.alsoKnownAs(id, alias));
    }

    private Optional<String> absent(UUID player) {
        return absent.computeIfAbsent(player, id -> Optional.ofNullable(residents.nameOf(id)));
    }

    // -------------------------------------------------------------------- Lage

    private Moment moment(Resident who, Player player, Talk talk, Masks masks) {
        Mind mind = who.mind();
        UUID visitor = player.getUniqueId();
        long now = residents.clock().time();
        Need worst = mind.needs().worst();
        String mood = mind.mood(now).title() + (mind.needs().get(worst) < LACKING ? ", spürt " + worst.lack() : "");
        List<String> memories = recall(mind, now, MOST_MEMORIES, masks, memory -> visitor.equals(memory.who()));
        List<String> news = recall(mind, now, MOST_NEWS, masks, memory -> memory.isNews(now) && !visitor.equals(memory.who()));
        return new Moment(mind.title(), mind.traits().describe(), mind.quirk(), mood, place(who.villager().getWorld(), mind),
            mind.bonds().standing(visitor), visible(player), memories, news, residents.hearing().knows(who, player),
            talk.about() == null ? "" : opinion(mind, talk.about()), talk);
    }

    private List<String> recall(Mind mind, long now, int most, Masks masks, Predicate<Memory> filter) {
        return mind.memories().all().stream().filter(memory -> memory.strength(now) >= FAINTEST && filter.test(memory))
            .sorted(Comparator.comparingDouble((Memory memory) -> memory.strength(now)).reversed())
            .flatMap(memory -> Words.fact(memory, id -> name(id, masks)).map(fact -> Words.when(memory, now) + ": " + fact).stream())
            .limit(most).toList();
    }

    private String name(UUID id, Masks masks) {
        return masks.slot(id) != null ? masks.slot(id) : residents.nameOf(id);
    }

    private String place(World world, Mind mind) {
        String weather = Stream.of("schnee", "regen", "gewitter").filter(residents.surroundings(mind)::contains).findFirst().orElse("");
        return Section.at((int) world.getTime()).title() + switch (weather) {
            case "schnee" -> ", es schneit";
            case "regen" -> ", es regnet";
            case "gewitter" -> ", es gewittert";
            default -> ", es ist klar";
        };
    }

    /** Nur, was jeder sehen könnte. Umbenannte Sachen heißen hier wie immer. */
    private static List<String> visible(Player player) {
        List<String> seen = new ArrayList<>();
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!held.isEmpty()) {
            seen.add("hält " + held.getType().getKey().getKey());
        }
        for (ItemStack armor : player.getInventory().getArmorContents()) {
            if (armor != null && !armor.isEmpty()) {
                seen.add("trägt Rüstung");
                break;
            }
        }
        if (player.getHealth() < HURT * player.getAttribute(Attribute.MAX_HEALTH).getValue()) {
            seen.add("ist verletzt");
        }
        return seen;
    }

    private String opinion(Mind mind, UUID other) {
        Bonds bonds = mind.bonds();
        double value = bonds.value(other);
        String view = bonds.family(other) ? "gehört zur Familie" : value >= Standing.BEKANNT.from() ? "magst du" : value < Standing.FREMD.from() / 2.0
            ? "magst du nicht besonders" : "kennst du vom Sehen";
        return residents.nameOf(other) + ", " + view;
    }
}
