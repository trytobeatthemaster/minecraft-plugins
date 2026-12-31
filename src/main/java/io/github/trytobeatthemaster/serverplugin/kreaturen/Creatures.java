package io.github.trytobeatthemaster.serverplugin.kreaturen;

import com.destroystokyo.paper.entity.ai.Goal;
import com.destroystokyo.paper.entity.ai.GoalKey;
import com.destroystokyo.paper.entity.ai.GoalType;
import com.destroystokyo.paper.entity.ai.MobGoals;
import com.destroystokyo.paper.entity.ai.VanillaGoal;
import io.github.trytobeatthemaster.serverplugin.welten.Mode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fox;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Raider;
import org.bukkit.entity.Slime;
import org.bukkit.entity.Stray;
import org.bukkit.entity.Vindicator;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Erzeugt die eigenen Mobs und hält sie im Blick. Keiner wird mit der Welt gespeichert. Nach einem Neuladen des Plugins
 * werden freie Mobs an ihrer Markierung wiedererkannt, solche aus Ereignissen entfernt.
 */
final class Creatures {

    /** Ohne Spieler in diesem Umkreis verschwinden freie Mobs nach einer Weile. */
    private static final int LONELY_RADIUS = 64;
    private static final int LONELY_SECONDS = 60;

    /** Ein lebender eigener Mob. gift, thief und spacing gibt es nur bei manchen. */
    static final class Creature {
        final Kind kind;
        final Mob mob;
        final boolean event;
        BitingGiftGoal gift;
        CookieThiefGoal thief;
        /** Abstand beim Kämpfen, nur bei Frostling und Saisonkraft */
        Spacing spacing;
        int lonely;

        Creature(Kind kind, Mob mob, boolean event) {
            this.kind = kind;
            this.mob = mob;
            this.event = event;
        }
    }

    private final Stage stage;
    private final Director director;
    private final Map<UUID, Creature> alive = new HashMap<>();

    Creatures(Stage stage, Director director) {
        this.stage = stage;
        this.director = director;
    }

    /** Übernimmt freie Mobs von vor dem Neuladen und räumt alles andere weg. */
    void adopt() {
        for (World world : Bukkit.getWorlds()) {
            adopt(world.getEntities());
        }
    }

    void adopt(Collection<Entity> entities) {
        for (Entity entity : List.copyOf(entities)) {
            if (alive.containsKey(entity.getUniqueId())) {
                continue;
            }
            Kind kind = Kind.of(entity.getPersistentDataContainer().getOrDefault(stage.kindKey, PersistentDataType.STRING, ""));
            // In der Kreativwelt sind es nur Kopien
            if (kind != null && Mode.of(entity.getWorld()) == Mode.SURVIVAL && entity instanceof Mob mob && kind.base().isInstance(mob)
                && !entity.getPersistentDataContainer().has(stage.eventKey)) {
                prepare(new Creature(kind, mob, false));
            } else if (kind != null) {
                entity.remove();
            }
        }
    }

    /** Wenn das Paket abgeschaltet ist, bleibt auch keiner von vorher stehen. */
    void removeStrays() {
        for (World world : Bukkit.getWorlds()) {
            world.getEntities().stream().filter(entity -> entity.getPersistentDataContainer().has(stage.kindKey))
                .forEach(Entity::remove);
        }
    }

    /** Alle markierten Hilfsentitäten entfernen, etwa nach einem unsauberen Ende. */
    void removeHelpers() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (stage.isHelper(entity)) {
                    entity.remove();
                }
            }
        }
    }

    /** null, wenn die Welt voll ist. Für Ereignisse wird die Figur beim nächsten Laden nicht übernommen. */
    Mob spawn(Kind kind, Location spot, boolean event) {
        // Freie Mobs in der Nähe dürfen einem Ereignis keine Plätze wegnehmen
        if (count(spot.getWorld(), event) >= stage.settings.limit()) {
            return null;
        }
        Mob mob = (Mob) spot.getWorld().spawn(spot, kind.base(), CreatureSpawnEvent.SpawnReason.CUSTOM, entity -> {
            entity.setPersistent(false);
            entity.getPersistentDataContainer().set(stage.kindKey, PersistentDataType.STRING, kind.id());
            if (event) {
                entity.getPersistentDataContainer().set(stage.eventKey, PersistentDataType.BOOLEAN, true);
            }
        });
        if (!mob.isValid()) {
            return null;
        }
        mob.setRemoveWhenFarAway(!event);
        mob.setCanPickupItems(false);
        dress(kind, mob);
        prepare(new Creature(kind, mob, event));
        return mob;
    }

    private static void dress(Kind kind, Mob mob) {
        EntityEquipment equipment = mob.getEquipment();
        equipment.clear();
        // Erscheint in Todesmeldungen und beim Anvisieren
        mob.customName(Component.text(kind.title(), NamedTextColor.AQUA));
        switch (mob) {
            case Slime gift -> {
                gift.setSize(2);
                gift.setInvisible(true);
                gift.setSilent(true);
                gift.setWander(false);
                health(gift, 14);
                set(gift, Attribute.ATTACK_DAMAGE, 4);
                set(gift, Attribute.KNOCKBACK_RESISTANCE, 0.6);
            }
            case Fox thief -> {
                thief.setFoxType(Fox.Type.SNOW);
                thief.setAdult();
                thief.setBreed(false);
                health(thief, 14);
            }
            case Stray frostling -> {
                set(frostling, Attribute.SCALE, 0.7);
                frostling.setShouldBurnInDay(false);
                Color ice = Color.fromRGB(0xA8DCF5);
                equipment.setHelmet(leather(Material.LEATHER_HELMET, ice));
                equipment.setChestplate(leather(Material.LEATHER_CHESTPLATE, ice));
                equipment.setLeggings(leather(Material.LEATHER_LEGGINGS, ice));
                equipment.setBoots(leather(Material.LEATHER_BOOTS, ice));
                equipment.setItemInMainHand(new ItemStack(Material.SNOWBALL));
            }
            case Pillager pillager -> equipment.setItemInMainHand(new ItemStack(Material.CROSSBOW));
            case Vindicator captain -> {
                equipment.setItemInMainHand(new ItemStack(Material.IRON_AXE));
                equipment.setHelmet(new ItemStack(Material.LIGHT_BLUE_BANNER));
                health(captain, 40);
                // Eisenaxt und Grundschaden zusammen wären für ein Dorffest zu viel
                set(captain, Attribute.ATTACK_DAMAGE, 1);
                captain.setCustomNameVisible(true);
            }
            default -> { }
        }
        if (mob instanceof Raider raider) {
            // Sonst gäbe es böse Omen, oder die Bande liefe in einen fremden Überfall
            raider.setCanJoinRaid(false);
            raider.setPatrolLeader(false);
        }
        for (EquipmentSlot slot : List.of(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
            equipment.setDropChance(slot, 0);
        }
    }

    /** Setzt die Ziele. Läuft auch für wiedererkannte Mobs nach einem Neuladen. */
    private void prepare(Creature creature) {
        MobGoals goals = Bukkit.getMobGoals();
        switch (creature.mob) {
            case Slime gift -> {
                goals.removeAllGoals(gift);
                creature.gift = new BitingGiftGoal(stage, gift);
                goals.addGoal(gift, 1, creature.gift);
            }
            case Fox fox -> {
                // Bleiben darf nur, was einen Fuchs lebendig wirken lässt
                keepOnly(fox, List.of(VanillaGoal.FOX_FLOAT, VanillaGoal.WATER_AVOIDING_RANDOM_STROLL,
                    VanillaGoal.RANDOM_LOOK_AROUND, VanillaGoal.FOX_LOOK_AT_PLAYER));
                creature.thief = new CookieThiefGoal(stage, fox);
                goals.addGoal(fox, 1, creature.thief);
            }
            case Stray frostling -> {
                keepOnly(frostling, List.of(VanillaGoal.WATER_AVOIDING_RANDOM_STROLL, VanillaGoal.RANDOM_LOOK_AROUND,
                    VanillaGoal.LOOK_AT_PLAYER));
                creature.spacing = new Spacing(frostling);
                goals.addGoal(frostling, 1, new FrostlingGoal(stage, frostling, creature.spacing, !creature.event,
                    () -> director.busy(frostling)));
            }
            case Raider raider -> {
                // Ohne eigene Zielsuche greifen sie keine Dorfbewohner an, und Türen bleiben heil und zu
                goals.removeAllGoals(raider, GoalType.TARGET);
                goals.removeGoal(raider, VanillaGoal.RAIDER_MOVE_THROUGH_VILLAGE);
                goals.removeGoal(raider, VanillaGoal.RAIDER_LONG_DISTANCE_PATROL);
                goals.removeGoal(raider, VanillaGoal.RAIDER_PATHFIND_TO_RAID);
                goals.removeGoal(raider, VanillaGoal.RAIDER_CELEBRATION);
                // Hält sie sonst fest, bis ihnen jemand entgegenkommt
                removeByName(raider, "illager_hold_ground_attack");
                removeByName(raider, VanillaGoal.VINDICATOR_BREAK_DOOR.getNamespacedKey().getKey(),
                    VanillaGoal.RAIDER_OPEN_DOOR.getNamespacedKey().getKey());
                raider.getPathfinder().setCanOpenDoors(false);
                if (raider instanceof Pillager archer) {
                    // Das Spielziel nimmt ihm beim Aufhören das Ziel weg, dann fiele nie ein Schuss
                    goals.removeGoal(archer, VanillaGoal.RANGED_CROSSBOW_ATTACK);
                    creature.spacing = new Spacing(archer);
                    goals.addGoal(archer, 1, new ArcherGoal(stage, archer, creature.spacing, () -> !director.busy(archer)));
                }
            }
            default -> { }
        }
        alive.put(creature.mob.getUniqueId(), creature);
    }

    private static <T extends Mob> void keepOnly(T mob, List<GoalKey<?>> keep) {
        List<String> names = keep.stream().map(key -> key.getNamespacedKey().getKey()).toList();
        for (Goal<T> goal : List.copyOf(Bukkit.getMobGoals().getAllGoals(mob))) {
            if (!names.contains(goal.getKey().getNamespacedKey().getKey())) {
                Bukkit.getMobGoals().removeGoal(mob, goal);
            }
        }
    }

    private static <T extends Mob> void removeByName(T mob, String... names) {
        for (Goal<T> goal : List.copyOf(Bukkit.getMobGoals().getAllGoals(mob))) {
            if (List.of(names).contains(goal.getKey().getNamespacedKey().getKey())) {
                Bukkit.getMobGoals().removeGoal(mob, goal);
            }
        }
    }

    static void health(Mob mob, double value) {
        set(mob, Attribute.MAX_HEALTH, value);
        mob.setHealth(value);
    }

    private static void set(Mob mob, Attribute attribute, double value) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    private static ItemStack leather(Material material, Color color) {
        ItemStack item = new ItemStack(material);
        item.editMeta(LeatherArmorMeta.class, meta -> meta.setColor(color));
        return item;
    }

    /** null, wenn es keiner von uns ist. */
    Creature get(Entity entity) {
        return entity == null ? null : alive.get(entity.getUniqueId());
    }

    private int count(World world, boolean eventOnly) {
        return (int) alive.values().stream()
            .filter(creature -> creature.mob.getWorld() == world && (creature.event || !eventOnly)).count();
    }

    List<Creature> all() {
        return new ArrayList<>(alive.values());
    }

    /** Jede Sekunde. */
    void tick() {
        for (Creature creature : all()) {
            if (!creature.mob.isValid()) {
                forget(creature);
            } else if (!creature.event) {
                creature.lonely = stage.playersNear(creature.mob.getLocation(), LONELY_RADIUS).isEmpty()
                    ? creature.lonely + 1 : 0;
                if (creature.lonely >= LONELY_SECONDS) {
                    remove(creature.mob);
                }
            }
        }
    }

    /** Lässt einen eigenen Mob mit einem Schneewölkchen verschwinden. */
    void vanish(Mob mob) {
        Stage.particles(mob.getLocation().add(0, 0.7, 0), Particle.CLOUD, 12, 0.3);
        remove(mob);
    }

    void remove(Mob mob) {
        Creature creature = get(mob);
        if (creature != null) {
            forget(creature);
        }
        mob.remove();
    }

    void forget(Creature creature) {
        alive.remove(creature.mob.getUniqueId());
        if (creature.gift != null) {
            creature.gift.undress();
        }
    }

    int removeFree() {
        List<Creature> free = all().stream().filter(creature -> !creature.event).toList();
        free.forEach(creature -> remove(creature.mob));
        return free.size();
    }

    /** Freie Mobs bleiben stehen und werden nach dem Neuladen wiedererkannt, aber ohne unsere Ziele. */
    void disable() {
        for (Creature creature : all()) {
            if (creature.event) {
                remove(creature.mob);
                continue;
            }
            for (Goal<Mob> goal : List.copyOf(Bukkit.getMobGoals().getAllGoals(creature.mob))) {
                if (goal.getKey().getNamespacedKey().getNamespace().equals(stage.kindKey.getNamespace())) {
                    Bukkit.getMobGoals().removeGoal(creature.mob, goal);
                }
            }
            creature.mob.setTarget(null);
            creature.mob.getPathfinder().stopPathfinding();
            forget(creature);
        }
    }

    static int random(int bound) {
        return ThreadLocalRandom.current().nextInt(bound);
    }
}
