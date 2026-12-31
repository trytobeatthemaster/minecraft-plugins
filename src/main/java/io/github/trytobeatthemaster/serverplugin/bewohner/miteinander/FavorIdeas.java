package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Memory;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;

/** Worum ein Bewohner bittet: aus Beruf, Bedürfnis und Erinnerung. Eine neue Ware ist ein Eintrag. */
final class FavorIdeas {

    /** @param label mit Menge, so wie er es sagt */
    record Ware(String item, int amount, String label) {
    }

    /** Jemand in der Nähe. */
    record Neighbor(UUID id, String name, boolean adult, double distance) {
    }

    /** Ein Ziel für einen gemeinsamen Weg, label mit Richtung: "zur Glocke". */
    record Goal(String label, Point place, double distance) {
    }

    /**
     * @param golemHurt ein Golem in der Nähe ist beschädigt
     * @param monsters  nachts kann etwas passieren, also nicht auf Friedlich
     */
    record Scene(List<Neighbor> neighbors, List<Goal> goals, boolean golemHurt, boolean monsters) {
    }

    private record Idea(double weight, Favor favor) {
    }

    private static final double WALK_MIN = 14;

    private static final Map<String, List<Ware>> WARES = Map.ofEntries(
        wares("farmer", ware("bone_meal", 8, "8 Knochenmehl"), ware("pumpkin", 3, "3 Kürbisse"), ware("bucket", 2, "2 Eimer")),
        wares("fisherman", ware("string", 6, "6 Fäden"), ware("stick", 16, "16 Stöcke"), ware("coal", 8, "8 Kohle")),
        wares("shepherd", ware("wheat", 12, "12 Weizen"), ware("blue_dye", 3, "3 blaue Farbstoffe"), ware("shears", 1, "eine Schere")),
        wares("fletcher", ware("feather", 8, "8 Federn"), ware("flint", 6, "6 Feuersteine"), ware("stick", 16, "16 Stöcke")),
        wares("librarian", ware("paper", 8, "8 Blatt Papier"), ware("ink_sac", 2, "2 Tintenbeutel"), ware("leather", 3, "3 Leder")),
        wares("cartographer", ware("paper", 8, "8 Blatt Papier"), ware("glass_pane", 6, "6 Glasscheiben"),
            ware("feather", 3, "3 Federn")),
        wares("cleric", ware("rotten_flesh", 12, "12 Stück verrottetes Fleisch"), ware("glass_bottle", 4, "4 Glasflaschen"),
            ware("redstone", 6, "6 Redstone")),
        wares("armorer", ware("coal", 8, "8 Kohle"), ware("iron_ingot", 3, "3 Eisenbarren"), ware("leather", 3, "3 Leder")),
        wares("weaponsmith", ware("coal", 8, "8 Kohle"), ware("iron_ingot", 3, "3 Eisenbarren"), ware("flint", 6, "6 Feuersteine")),
        wares("toolsmith", ware("coal", 8, "8 Kohle"), ware("iron_ingot", 3, "3 Eisenbarren"), ware("stick", 16, "16 Stöcke")),
        wares("butcher", ware("sweet_berries", 10, "10 Süßbeeren"), ware("coal", 8, "8 Kohle"), ware("carrot", 8, "8 Karotten")),
        wares("leatherworker", ware("leather", 4, "4 Leder"), ware("string", 6, "6 Fäden"), ware("bucket", 2, "2 Eimer")),
        wares("mason", ware("clay_ball", 10, "10 Tonklumpen"), ware("cobblestone", 16, "16 Bruchsteine"), ware("sand", 8, "8 Sand")));
    private static final List<Ware> ANYONE = List.of(ware("bread", 3, "3 Brote"), ware("oak_log", 8, "8 Eichenstämme"),
        ware("egg", 4, "4 Eier"), ware("coal", 6, "6 Kohle"));
    private static final List<Ware> CHILD = List.of(ware("cookie", 2, "2 Kekse"), ware("snowball", 8, "8 Schneebälle"),
        ware("stick", 2, "2 richtig gute Stöcke"));
    private static final List<Ware> PRETTY = List.of(ware("poppy", 3, "3 Mohnblumen"), ware("candle", 1, "eine Kerze"),
        ware("lantern", 1, "eine Laterne"), ware("spruce_sapling", 2, "2 kleine Tannen"));

    private FavorIdeas() {
    }

    static List<Ware> all() {
        List<Ware> all = new ArrayList<>(ANYONE);
        all.addAll(CHILD);
        all.addAll(PRETTY);
        WARES.values().forEach(all::addAll);
        return all;
    }

    /** Was er immer brauchen kann. */
    static List<Ware> wanted(Mind mind) {
        return !mind.adult() ? CHILD : WARES.getOrDefault(mind.profession(), ANYONE);
    }

    private static Ware ware(String item, int amount, String label) {
        return new Ware(item, amount, label);
    }

    private static Map.Entry<String, List<Ware>> wares(String profession, Ware... wares) {
        return Map.entry(profession, List.of(wares));
    }

    /** Leer, wenn ihm gerade nichts fehlt. */
    static Optional<Favor> invent(Mind mind, Scene scene, long now, RandomGenerator random) {
        List<Idea> ideas = new ArrayList<>();
        ideas.add(goods(Favor.Kind.WARE, 3, mind, wanted(mind), random));
        if (mind.favourite() != null && mind.adult()) {
            ideas.add(goods(Favor.Kind.SCHOENES, 1, mind, PRETTY, random));
        }
        if (mind.adult()) {
            pick(scene.neighbors().stream().filter(Neighbor::adult).toList(), random).ifPresent(other ->
                ideas.add(with(Favor.Kind.BOTSCHAFT, 2, mind, other)));
            pick(scene.neighbors().stream().filter(other -> !other.adult()).toList(), random).ifPresent(child ->
                ideas.add(with(Favor.Kind.KIND, mind.bonds().family(child.id()) ? 3 : 1, mind, child)));
            quarrel(mind, scene, now).ifPresent(other -> ideas.add(with(Favor.Kind.FRIEDEN, 5, mind, other)));
            pick(scene.goals().stream().filter(goal -> goal.distance() >= WALK_MIN).toList(), random).ifPresent(goal ->
                ideas.add(walk(mind, goal)));
            if (scene.golemHurt()) {
                ideas.add(new Idea(5, new Favor(Favor.Kind.GOLEM, mind.id(), mind.name())));
            }
            if (scene.monsters()) {
                double fear = mind.needs().lack(Need.SICHERHEIT) * 6 + Math.max(0, -mind.traits().get(Trait.MUTIG)) * 0.5;
                ideas.add(new Idea(fear, new Favor(Favor.Kind.WACHE, mind.id(), mind.name())));
            }
        }
        double roll = random.nextDouble() * ideas.stream().mapToDouble(Idea::weight).sum();
        for (Idea idea : ideas) {
            roll -= idea.weight();
            if (roll < 0) {
                return Optional.of(idea.favor());
            }
        }
        return Optional.empty();
    }

    private static Idea goods(Favor.Kind kind, double weight, Mind mind, List<Ware> wares, RandomGenerator random) {
        Ware ware = wares.get(random.nextInt(wares.size()));
        Favor favor = new Favor(kind, mind.id(), mind.name());
        favor.item = ware.item();
        favor.amount = ware.amount();
        favor.label = ware.label();
        return new Idea(weight, favor);
    }

    private static Idea with(Favor.Kind kind, double weight, Mind mind, Neighbor other) {
        Favor favor = new Favor(kind, mind.id(), mind.name());
        favor.other = other.id();
        favor.otherName = other.name();
        return new Idea(weight, favor);
    }

    private static Idea walk(Mind mind, Goal goal) {
        Favor favor = new Favor(Favor.Kind.BEGLEITEN, mind.id(), mind.name());
        favor.label = goal.label();
        favor.goal = goal.place();
        return new Idea(1.5, favor);
    }

    /** Mit wem er sich gestritten hat und noch nicht wieder gut ist. */
    private static Optional<Neighbor> quarrel(Mind mind, Scene scene, long now) {
        return scene.neighbors().stream().filter(other -> mind.bonds().value(other.id()) < 0
            && mind.bonds().standing(other.id()) != Standing.VERFEINDET
            && mind.memories().strongest(now, memory -> memory.topic() == Topic.STREIT && memory.hearsay() == 0
                && involves(memory, other.id())).isPresent()).findFirst();
    }

    private static boolean involves(Memory memory, UUID who) {
        return who.equals(memory.who()) || who.equals(memory.whom());
    }

    private static <T> Optional<T> pick(List<T> choices, RandomGenerator random) {
        return choices.isEmpty() ? Optional.empty() : Optional.of(choices.get(random.nextInt(choices.size())));
    }
}
