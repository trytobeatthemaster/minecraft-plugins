package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Bubbles;
import io.github.trytobeatthemaster.serverplugin.kreaturen.CreatureModule;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Director;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Layer;
import io.github.trytobeatthemaster.serverplugin.wald.Errand.Result;
import io.github.trytobeatthemaster.serverplugin.wald.ForestFloor.State;
import io.github.trytobeatthemaster.serverplugin.wald.ForestFloor.Verdict;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import io.github.trytobeatthemaster.serverplugin.wald.TreeScan.Foot;
import io.github.trytobeatthemaster.serverplugin.wald.TreeScan.Tree;
import io.github.trytobeatthemaster.serverplugin.welten.Maps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Förster pflanzen gefällte Bäume nach. Beim Fällen merkt sich das Plugin den Stumpf. Wer an einer Försterstelle arbeitet,
 * geht tagsüber hin, räumt ihn und setzt einen Setzling. Nur in der Survival-Welt.
 *
 * <p>Ein Förster ist ein Dorfbewohner ohne Beruf. Damit er sich keinen anderen sucht, trägt er den Mantel eines Nitwits.
 * Gebiete lädt hier nichts nach: Was liegen bleibt, holt er nach, sobald wieder jemand in der Gegend ist.
 */
public final class Foresters implements Listener {

    private static final String TITLE = "Förster";
    private static final int REVIEW_EVERY = 4;
    private static final int FOREST_EVERY = 20;
    private static final long SAVE_TICKS = 20 * 20;
    private static final int MAX_STUMPS = 4000;
    private static final int REMEMBERED_TREES = 24;
    /** So lange nach dem letzten Schlag ist ein Baum noch bekannt. */
    private static final int REMEMBER_TREE = 20 * 60 * 5;
    /** Dass Holz kein Baum ist, etwa eine Hauswand, gilt nur kurz. */
    private static final int REMEMBER_WALL = 20 * 30;
    private static final long FORGET = 40 * Pace.DAY;
    /** So oft prüft er eine Stelle wieder, an der der Baum noch steht. */
    private static final long LOOK_AGAIN = Pace.DAY / 4;
    /** Prüfungen je Blick ins Revier, jede liest gut zweitausend Blöcke. */
    private static final int LOOKS = 2;
    private static final int MAX_TRIES = 3;
    private static final int APPLICANTS = 32;
    /** Wer nicht zur Stelle findet, etwa hinter Gittern, wird so lange nicht mehr gefragt. */
    private static final long REFUSED = Pace.DAY;
    /** Nach dem Tod eines Försters kommt frühestens dann ein neuer von auswärts. */
    private static final long SUCCESSOR = 3 * Pace.DAY;
    /** Fehlt er so lange, obwohl die Gegend geladen ist, hat er gekündigt. */
    private static final long MISSING = 3 * Pace.DAY;
    private static final int UNSEEN = 48;
    private static final int ARRIVAL_UNSEEN = 20;
    private static final double STRAYED = 40;
    /** Zwei Stellen von Spielern liegen mindestens so weit auseinander. */
    private static final double APART = 32;
    private static final int AFTER_FRIGHT = 600;
    private static final int OFFER_CHANCE = 4;
    private static final long OFFER_PAUSE = 3 * Pace.DAY;

    /** Wer eine Stelle eingerichtet hat. */
    public enum Origin { SPIELER, SIEDLUNG, KARTE, SPIELLEITUNG }

    /** Was ein Aufruf von außen erreicht hat. problem ist null, wenn es geklappt hat. */
    public record Outcome(String id, String problem) {

        private static Outcome failed(String problem) {
            return new Outcome(null, problem);
        }
    }

    /** Auskunft über eine Försterstelle. */
    public record PostInfo(String id, String name, String origin, int x, int y, int z, String forest, boolean staffed, int waiting,
                           int planted) {
    }

    private record Known(Tree tree, long until) {
    }

    private final JavaPlugin plugin;
    private final Director director;
    private final Bubbles bubbles;
    private final CreatureModule creatures;
    private final World world;
    private final ForestFloor floor;
    private final PlacedLogs placed;
    private final Path file;
    private final NamespacedKey postKey;
    private final NamespacedKey beforeKey;
    private final NamespacedKey namedKey;

    private final Map<String, Post> posts = new LinkedHashMap<>();
    private final List<Stump> stumps = new ArrayList<>();
    private final List<Forest> forests = new ArrayList<>();
    /** Hochwälder, deren Stelle jemand abgebaut hat. */
    private final Set<String> closed = new LinkedHashSet<>();
    private final Map<String, Errand> errands = new HashMap<>();
    private final Map<String, Long> restUntil = new HashMap<>();
    private final Map<UUID, Long> refused = new HashMap<>();
    private final Map<UUID, Long> offered = new HashMap<>();
    private final Map<UUID, Integer> talks = new HashMap<>();
    /** Zuletzt gefundene Bäume und Wände, damit nicht jeder Schlag neu sucht. */
    private final Deque<Known> known = new ArrayDeque<>();
    private final Object writing = new Object();
    private long steps;
    private boolean active;
    private boolean dirty;
    private long saveAt;

    public Foresters(JavaPlugin plugin, PlacedLogs placed, CreatureModule creatures) {
        this.plugin = plugin;
        this.creatures = creatures;
        director = creatures.director();
        bubbles = creatures.bubbles();
        world = SurvivalWorld.world();
        this.placed = placed;
        floor = new ForestFloor(world, placed);
        file = plugin.getDataFolder().toPath().resolve("wald").resolve("foerster.json");
        postKey = new NamespacedKey(plugin, "foerster");
        beforeKey = new NamespacedKey(plugin, "foerster_vorher");
        namedKey = new NamespacedKey(plugin, "foerster_name");
        if (!plugin.getConfig().getBoolean("wald.foerster")) {
            // Ohne Stellen wird jeder, der noch Förster ist, wieder ein gewöhnlicher Bewohner
            plugin.getServer().getPluginManager().registerEvent(EntitiesLoadEvent.class, this, EventPriority.NORMAL,
                (listener, event) -> onLoad((EntitiesLoadEvent) event), plugin);
            checkAll();
            return;
        }
        if (!load()) {
            return;
        }
        active = true;
        loadForests();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        checkAll();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40, Errand.INTERVAL);
    }

    public void disable() {
        errands.values().forEach(Errand::end);
        errands.clear();
        if (dirty) {
            dirty = false;
            write(text());
        }
    }

    // ------------------------------------------------------------ Schnittstelle

    /**
     * Baut nahe dieser Stelle eine Försterstelle aus Stamm, Schild und Kiste. Für Siedlungen, Karte und Spielleitung,
     * nur aus dem Haupt-Thread. Das Gebiet muss geladen sein.
     *
     * @param invites Findet sich kein Bewohner ohne Beruf, kommt ein Förster von auswärts
     */
    public Outcome establish(Origin origin, String name, int x, int z, int reach, boolean invites) {
        if (!active) {
            return Outcome.failed("Die Förster sind abgeschaltet.");
        }
        Post near = nearest(x, z);
        if (near != null && near.origin != Origin.KARTE && distance(near, x, z) < APART) {
            return Outcome.failed("Dort arbeitet schon ein Förster: " + near.id);
        }
        return raise(newId(name), origin, name, x, z, reach, invites, Wood.SPRUCE);
    }

    /** Wie {@link #establish}, lädt aber vorher das schon erzeugte Gebiet. */
    public CompletableFuture<Outcome> establishAnywhere(Origin origin, String name, int x, int z, int reach, boolean invites) {
        List<CompletableFuture<?>> chunks = new ArrayList<>();
        for (int chunkX = x - reach - 2 >> 4; chunkX <= x + reach + 2 >> 4; chunkX++) {
            for (int chunkZ = z - reach - 2 >> 4; chunkZ <= z + reach + 2 >> 4; chunkZ++) {
                chunks.add(world.getChunkAtAsync(chunkX, chunkZ, false));
            }
        }
        return CompletableFuture.allOf(chunks.toArray(CompletableFuture[]::new))
            .thenApply(loaded -> establish(origin, name, x, z, reach, invites));
    }

    /** Hebt eine Stelle auf. Der Förster ist wieder ein Bewohner ohne Beruf, die Blöcke bleiben stehen. */
    public boolean dismiss(String id) {
        Post post = posts.get(id);
        if (post == null) {
            return false;
        }
        close(post);
        return true;
    }

    /** Gibt einem bestimmten Bewohner die Stelle, etwa aus einer Siedlung. false, wenn sie besetzt ist oder er nicht kann. */
    public boolean employ(String id, Villager villager) {
        Post post = posts.get(id);
        if (post == null || post.forester != null || !villager.isAdult() || !SurvivalWorld.is(villager.getWorld())
            || villager.getPersistentDataContainer().has(postKey)) {
            return false;
        }
        hire(post, villager);
        return true;
    }

    /**
     * Merkt sich einen Baum, den kein Spieler gefällt hat, zum Beispiel ein Holzfäller einer Siedlung. x, y und z sind der
     * unterste Block des Stamms, direkt darunter ist Boden.
     */
    public void felled(int x, int y, int z, Wood wood, boolean square) {
        remember(new Foot(new Pos(x, y, z), square, List.of()), wood);
    }

    public Woodland woodland() {
        return new Woodland(world, floor, this);
    }

    public List<PostInfo> posts() {
        return posts.values().stream().map(post -> new PostInfo(post.id, post.name, post.origin.name().toLowerCase(Locale.ROOT),
            post.x, post.y, post.z, post.forest == null ? null : post.forest.name(), post.forester != null, waiting(post), post.planted)).toList();
    }

    /** Stümpfe, die in keinem Revier liegen. */
    public int unattended() {
        return (int) stumps.stream().filter(stump -> posts.values().stream().noneMatch(post -> post.covers(stump))).count();
    }

    /** false, wenn die Förster in der config.yml abgeschaltet sind oder ihre Datei kaputt ist. */
    public boolean isActive() {
        return active;
    }

    // ------------------------------------------------------------------ Stümpfe

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!SurvivalWorld.isRealPlay(event.getPlayer()) || !SurvivalWorld.is(block.getWorld())) {
            return;
        }
        Wood wood = Wood.ofLog(block.getType().getKey().getKey());
        if (wood == null) {
            return;
        }
        Pos pos = new Pos(block.getX(), block.getY(), block.getZ());
        Tree tree = tree(pos, wood, block);
        if (tree.isGrown()) {
            remember(tree.nearest(pos), wood);
        }
    }

    /** Nur der aufrechte Stamm am Fuß. Dieselbe Suche wie beim Merken des Stumpfs. */
    public int trunkAbove(Block block, int limit) {
        Wood wood = Wood.ofLog(block.getType().getKey().getKey());
        if (wood == null || placed.contains(block)) {
            return 0;
        }
        Pos pos = new Pos(block.getX(), block.getY(), block.getZ());
        Tree tree = world.equals(block.getWorld()) ? tree(pos, wood, block) : new ForestFloor(block.getWorld(), placed).tree(wood, block);
        if (!tree.isGrown()) {
            return 0;
        }
        Foot foot = tree.nearest(pos);
        int width = foot.square() ? 2 : 1;
        int dx = pos.x() - foot.at().x();
        int dz = pos.z() - foot.at().z();
        if (dx < 0 || dz < 0 || dx >= width || dz >= width) {
            return 0;
        }
        int count = 0;
        while (count < limit && tree.wood().contains(pos.plus(0, count + 1, 0))
            && clearOfBuildings(block.getRelative(0, count + 1, 0))) {
            count++;
        }
        return count;
    }

    private boolean clearOfBuildings(Block log) {
        for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP)) {
            Block next = log.getRelative(face);
            if (!next.getLocation().isChunkLoaded() || Surroundings.isBuilt(next.getWorld(), next.getX(), next.getY(), next.getZ())
                || Tag.LOGS.isTagged(next.getType()) && placed.contains(next)) {
                return false;
            }
        }
        return true;
    }

    private Tree tree(Pos pos, Wood wood, Block block) {
        long now = world.getGameTime();
        known.removeIf(entry -> entry.until() < now);
        Known found = known.stream().filter(entry -> entry.tree().wood().contains(pos)).findFirst().orElse(null);
        if (found != null && !found.tree().isGrown()) {
            return found.tree();
        }
        known.remove(found);
        Tree tree = found == null ? floor.tree(wood, block) : found.tree();
        known.addFirst(new Known(tree, now + (tree.isGrown() ? REMEMBER_TREE : REMEMBER_WALL)));
        if (known.size() > REMEMBERED_TREES) {
            known.removeLast();
        }
        return tree;
    }

    private void remember(Foot foot, Wood wood) {
        long now = world.getGameTime();
        for (Stump stump : stumps) {
            if (stump.wood() == wood && stump.isSame(foot.at())) {
                replace(stump, stump.at(now));
                return;
            }
        }
        if (stumps.size() >= MAX_STUMPS) {
            stumps.removeFirst();
        }
        stumps.add(new Stump(foot.at(), wood, foot.square() || wood.needsFour(), foot.wood(), now, 0, 0));
        markDirty();
    }

    private int waiting(Post post) {
        return (int) stumps.stream().filter(post::covers).count();
    }

    private void replace(Stump old, Stump now) {
        int index = stumps.indexOf(old);
        if (index < 0) {
            return;
        }
        stumps.set(index, now);
        for (Errand errand : errands.values()) {
            if (errand instanceof Errand.Plant plant && plant.stump.equals(old)) {
                plant.stump = now;
            }
        }
        markDirty();
    }

    private void forget(Stump stump) {
        stumps.remove(stump);
        markDirty();
    }

    // ------------------------------------------------------------ Försterstellen

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onSign(SignChangeEvent event) {
        if (!SurvivalWorld.is(event.getBlock().getWorld()) || event.line(0) == null || !Camp.isTitle(event.line(0))) {
            return;
        }
        Block block = event.getBlock();
        Player player = event.getPlayer();
        if (!player.hasPermission("wald.foerster")) {
            return;
        }
        if (!Camp.isAtLog(block)) {
            player.sendActionBar(Component.text("Für eine Försterstelle muss das Schild an einem Baumstamm hängen.", NamedTextColor.GOLD));
            return;
        }
        if (posts.values().stream().anyMatch(post -> isAt(post, block))) {
            return;
        }
        Post near = nearest(block.getX(), block.getZ());
        if (near != null && distance(near, block.getX(), block.getZ()) < APART) {
            player.sendActionBar(Component.text("Ganz in der Nähe ist schon eine Försterstelle.", NamedTextColor.GOLD));
            return;
        }
        event.line(0, event.line(0).color(NamedTextColor.DARK_GREEN));
        List<Component> rule = Camp.rule();
        for (int i = 0; i < rule.size(); i++) {
            event.line(i + 1, rule.get(i));
        }
        add(new Post(newId("spieler"), player.getName(), Origin.SPIELER, block.getX(), block.getY(), block.getZ(), false, world.getGameTime()));
        player.sendMessage(Component.text("Försterstelle eingerichtet. ", NamedTextColor.GREEN)
            .append(Component.text("Ein Bewohner ohne Beruf in der Nähe fängt tagsüber hier an und pflanzt im Umkreis von " + Post.REACH
                + " Blöcken gefällte Bäume nach. Steht Gebautes oder eine Fackel am Stumpf, lässt er ihn.", NamedTextColor.GRAY)));
    }

    private static boolean isAt(Post post, Block block) {
        return post.x == block.getX() && post.y == block.getY() && post.z == block.getZ();
    }

    private Post nearest(int x, int z) {
        return posts.values().stream().min(Comparator.comparingDouble(post -> distance(post, x, z))).orElse(null);
    }

    private static double distance(Post post, int x, int z) {
        return Math.hypot(post.x - x, post.z - z);
    }

    private String newId(String name) {
        String base = name.toLowerCase(Locale.ROOT).replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
            .replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        int number = 1;
        while (posts.containsKey(base + "-" + number)) {
            number++;
        }
        return base + "-" + number;
    }

    private Outcome raise(String id, Origin origin, String name, int x, int z, int reach, boolean invites, Wood wood) {
        Block sign = Camp.build(world, x, z, reach, wood);
        if (sign == null) {
            return Outcome.failed("Kein freier Waldboden im Umkreis von " + reach + " Blöcken, oder das Gebiet gibt es noch nicht.");
        }
        add(new Post(id, name, origin, sign.getX(), sign.getY(), sign.getZ(), invites, world.getGameTime()));
        return new Outcome(id, null);
    }

    private void add(Post post) {
        posts.put(post.id, post);
        markDirty();
    }

    private void close(Post post) {
        Errand errand = errands.remove(post.id);
        if (errand != null) {
            errand.end();
        }
        if (forester(post) instanceof Villager villager) {
            retire(villager);
        }
        if (post.forest != null) {
            closed.add(post.forest.name());
        }
        posts.remove(post.id);
        markDirty();
    }

    /** Stellen in den Hochwäldern der Karte entstehen, sobald jemand in der Gegend ist. */
    private void openForests() {
        for (Forest forest : forests) {
            if (closed.contains(forest.name()) || posts.values().stream().anyMatch(post -> post.forest == forest)
                || !world.isChunkLoaded(forest.postX() >> 4, forest.postZ() >> 4)) {
                continue;
            }
            Outcome outcome = raise(newId(forest.name()), Origin.KARTE, forest.name(), forest.postX(), forest.postZ(), 24, true, Wood.SPRUCE);
            if (outcome.problem() == null) {
                posts.get(outcome.id()).forest = forest;
                plugin.getLogger().info("Försterstelle eingerichtet: " + forest.name() + ", Förster aus " + forest.village());
            }
        }
    }

    // --------------------------------------------------------------- Bewohner

    private Villager forester(Post post) {
        return post.forester != null && world.getEntity(post.forester) instanceof Villager villager && villager.isValid() ? villager : null;
    }

    private void hire(Post post, Villager villager) {
        PersistentDataContainer data = villager.getPersistentDataContainer();
        data.set(postKey, PersistentDataType.STRING, post.id);
        data.set(beforeKey, PersistentDataType.STRING, villager.getProfession().getKey().toString());
        // Sonst nähme er sich die nächste freie Werkbank
        villager.setProfession(Villager.Profession.NITWIT);
        if (villager.customName() == null) {
            data.set(namedKey, PersistentDataType.BOOLEAN, true);
            villager.customName(Component.text(TITLE));
        }
        // Ab jetzt ist er Förster und hat keinen Tagesplan mehr. Sein Gedächtnis bleibt für später liegen
        creatures.changed(villager);
        post.forester = villager.getUniqueId();
        post.served = true;
        post.lastWork = world.getGameTime();
        restUntil.put(post.id, world.getGameTime() + 200);
        markDirty();
    }

    private void retire(Villager villager) {
        PersistentDataContainer data = villager.getPersistentDataContainer();
        String before = data.get(beforeKey, PersistentDataType.STRING);
        NamespacedKey key = before == null ? null : NamespacedKey.fromString(before);
        Villager.Profession profession = key == null ? null : Registry.VILLAGER_PROFESSION.get(key);
        villager.setProfession(profession == null ? Villager.Profession.NONE : profession);
        // Hat ihn inzwischen jemand mit einem Namensschild getauft, behält er den Namen
        if (data.has(namedKey) && villager.customName() != null && plain(villager.customName()).equals(TITLE)) {
            villager.customName(null);
        }
        villager.getEquipment().setItemInMainHand(null);
        data.remove(postKey);
        data.remove(beforeKey);
        data.remove(namedKey);
        creatures.changed(villager);
    }

    private static String plain(Component text) {
        return PlainTextComponentSerializer.plainText().serialize(text);
    }

    private void checkAll() {
        Bukkit.getWorlds().forEach(loaded -> loaded.getEntitiesByClass(Villager.class).forEach(this::check));
    }

    /** Passt ein geladener Dorfbewohner noch zu seiner Stelle? In der Kreativwelt sind es nur Kopien. */
    private void check(Villager villager) {
        String id = villager.getPersistentDataContainer().get(postKey, PersistentDataType.STRING);
        // Wer auf der Karte lebt, die gerade ruht, ist dort nach der Rückkehr weiter Förster
        if (id == null || Maps.isResting(villager.getWorld())) {
            return;
        }
        Post post = posts.get(id);
        if (!SurvivalWorld.is(villager.getWorld()) || post == null || !villager.getUniqueId().equals(post.forester)) {
            retire(villager);
        } else {
            // Nach einem Absturz kann er noch Werkzeug halten
            villager.getEquipment().setItemInMainHand(null);
        }
    }

    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Villager villager) {
                check(villager);
            }
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        lose(event.getEntity());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onTransform(EntityTransformEvent event) {
        lose(event.getEntity());
    }

    private void lose(Entity entity) {
        Post post = postOf(entity);
        if (post != null) {
            Errand errand = errands.remove(post.id);
            if (errand != null) {
                errand.end();
            }
            post.leave(world.getGameTime());
            markDirty();
        }
    }

    private Post postOf(Entity entity) {
        return !(entity instanceof Villager) || entity.getWorld() != world ? null
            : posts.values().stream().filter(post -> entity.getUniqueId().equals(post.forester)).findFirst().orElse(null);
    }

    /** Wer Schläge abbekommt, läuft erst einmal weg. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onHurt(EntityDamageEvent event) {
        Post post = postOf(event.getEntity());
        if (post != null) {
            Errand errand = errands.remove(post.id);
            if (errand != null) {
                errand.end();
            }
            restUntil.put(post.id, world.getGameTime() + AFTER_FRIGHT);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTalk(PlayerInteractEntityEvent event) {
        Post post = postOf(event.getRightClicked());
        Material held = event.getPlayer().getInventory().getItem(event.getHand()).getType();
        if (post == null || held == Material.NAME_TAG || held == Material.LEAD) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        int turn = talks.merge(player.getUniqueId(), 1, Integer::sum);
        String text = switch (turn % 3) {
            case 1 -> ForesterLines.RULE;
            case 2 -> ForesterLines.status(waiting(post));
            default -> pick(ForesterLines.TALK);
        };
        say((Villager) event.getRightClicked(), text, List.of(player));
        Errand.sound(event.getRightClicked().getLocation(), Sound.ENTITY_VILLAGER_AMBIENT, 0.6f, 0.8f);
    }

    private void say(Villager villager, String text, Collection<Player> audience) {
        String name = villager.customName() == null ? TITLE : plain(villager.customName());
        bubbles.speak(villager, Layer.EVERYDAY, name, text, audience);
    }

    /** Beiläufig, nur für Leute in der Nähe, die gerade nichts anderes gehört haben. */
    private void mention(Villager villager, List<String> lines, double chance) {
        if (ThreadLocalRandom.current().nextDouble() < chance) {
            say(villager, pick(lines), bubbles.audience(villager));
        }
    }

    private static String pick(List<String> lines) {
        return ForesterLines.pick(lines, ThreadLocalRandom.current());
    }

    // ------------------------------------------------------------------ Ablauf

    private void tick() {
        steps++;
        long now = world.getGameTime();
        int turn = 0;
        for (Post post : List.copyOf(posts.values())) {
            Errand errand = errands.get(post.id);
            try {
                if (errand != null) {
                    step(post, errand, now);
                } else if (steps % REVIEW_EVERY == turn++ % REVIEW_EVERY) {
                    review(post, now);
                }
            } catch (RuntimeException e) {
                // Eine Stelle darf die übrigen nicht anhalten
                Errand broken = errands.remove(post.id);
                if (broken != null) {
                    broken.end();
                }
                restUntil.put(post.id, now + Pace.DAY / 4);
                plugin.getLogger().log(Level.WARNING, "Förster an der Stelle " + post.id + " unterbrochen", e);
            }
        }
        if (steps % FOREST_EVERY == 0) {
            openForests();
            offer(now);
            refused.values().removeIf(until -> until <= now);
            if (stumps.removeIf(stump -> now - stump.felled() > FORGET)) {
                markDirty();
            }
        }
        if (dirty && now >= saveAt) {
            save();
        }
    }

    private void step(Post post, Errand errand, long now) {
        Villager villager = errand.villager;
        boolean over = !villager.isValid() || villager.isSleeping() || creatures.inEvent(villager) || !isWork(villager);
        Result result = over ? Result.FAILED : errand.step();
        if (result == Result.GOING) {
            return;
        }
        errands.remove(post.id);
        errand.end();
        restUntil.put(post.id, now + Pace.REST + ThreadLocalRandom.current().nextInt(Pace.REST_EXTRA));
        if (errand instanceof Errand.Plant plant) {
            finish(post, plant, result, over, now);
        } else if (post.forester == null) {
            if (result == Result.DONE && isApplicant(villager)) {
                hire(post, villager);
                villager.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, villager.getLocation().add(0, 1.5, 0), 12, 0.4, 0.4, 0.4, 0);
                Errand.sound(villager.getLocation(), Sound.ENTITY_VILLAGER_YES, 0.6f, 0.8f);
                mention(villager, ForesterLines.HIRED, 1);
            } else if (!over) {
                refused.put(villager.getUniqueId(), now + REFUSED);
            }
        }
    }

    private void finish(Post post, Errand.Plant errand, Result result, boolean over, long now) {
        Stump stump = errand.stump;
        if (result == Result.DONE) {
            forget(stump);
            post.count(now);
            post.lastWork = now;
            if (errand.fromChest) {
                mention(errand.villager, List.of(ForesterLines.CHEST), 0.5);
            } else {
                mention(errand.villager, ForesterLines.PLANTED, 0.3);
            }
        } else if (errand.verdict.state() == State.BUILT) {
            forget(stump);
            mention(errand.villager, ForesterLines.LEFT, 1);
        } else if (!over) {
            // Beim nächsten Blick entscheidet sich, ob er noch einmal hingeht
            replace(stump, stump.missed(now + LOOK_AGAIN));
        }
    }

    /** Nachts, bei Gewitter und beim Handeln ist keine Arbeit. */
    private boolean isWork(Villager villager) {
        return Pace.isWorkingHours(world.getTime()) && !world.isThundering() && !villager.isTrading() && !villager.isInsideVehicle();
    }

    private void review(Post post, long now) {
        if (world.isChunkLoaded(post.x >> 4, post.z >> 4) && !Camp.isIntact(world.getBlockAt(post.x, post.y, post.z))) {
            // Schild oder Stamm ist weg
            close(post);
            return;
        }
        if (post.forester == null) {
            recruit(post, now);
            return;
        }
        Villager villager = forester(post);
        if (villager != null && !post.id.equals(villager.getPersistentDataContainer().get(postKey, PersistentDataType.STRING))) {
            // Solange die Förster abgeschaltet waren, ist er wieder ein gewöhnlicher Bewohner geworden
            post.leave(now);
            markDirty();
            return;
        }
        boolean ready = villager != null && villager.isTicking() && !villager.isSleeping() && !creatures.inEvent(villager) && isWork(villager)
            && director.available(this, villager);
        if (villager != null) {
            post.missing = 0;
        } else if (isTicking(post) && (post.missing += (long) REVIEW_EVERY * Errand.INTERVAL) > MISSING) {
            // Hier ist jemand unterwegs, nur er nicht, etwa weil ihn jemand mitgenommen hat
            post.leave(now);
            markDirty();
            return;
        }
        if (ready && now >= restUntil.getOrDefault(post.id, 0L)) {
            if (post.hasQuota(now) && setOut(post, villager, now)) {
                return;
            }
            Location home = post.at(world);
            if (Director.flatDistance(home, villager.getLocation()) > STRAYED && isTicking(post)) {
                errands.put(post.id, new Errand.Go(director, villager, home, 3, null));
                return;
            }
            restUntil.put(post.id, now + 100);
        }
        catchUp(post, now);
    }

    private boolean isTicking(Post post) {
        return world.isChunkLoaded(post.x >> 4, post.z >> 4) && world.getChunkAt(post.x >> 4, post.z >> 4).isEntitiesLoaded();
    }

    private boolean setOut(Post post, Villager villager, long now) {
        Location from = villager.getLocation();
        List<Stump> near = stumps.stream().filter(stump -> isDue(stump, now) && stump.tries() < MAX_TRIES && now >= stump.retry()
                && stump.distance(post.x, post.z) <= Post.REACH && !isTaken(stump) && floor.isLoaded(stump))
            .sorted(Comparator.comparingDouble(stump -> stump.distance(from.getX(), from.getZ()))).limit(LOOKS).toList();
        for (Stump stump : near) {
            Verdict verdict = look(stump, villager, now);
            if (verdict != null) {
                Chest chest = ThreadLocalRandom.current().nextBoolean() ? Camp.chest(world.getBlockAt(post.x, post.y, post.z)) : null;
                boolean useful = chest != null && chest.getInventory().contains(Material.matchMaterial(stump.wood().sapling()));
                errands.put(post.id, new Errand.Plant(director, villager, floor, stump, verdict, useful ? chest : null));
                return true;
            }
        }
        return false;
    }

    private static boolean isDue(Stump stump, long now) {
        return now - stump.felled() >= Pace.SETTLE;
    }

    private boolean isTaken(Stump stump) {
        return errands.values().stream().anyMatch(errand -> errand instanceof Errand.Plant plant && plant.stump.isSame(stump.at()));
    }

    /** Prüft eine Stelle und räumt sie aus der Liste, wenn dort nichts mehr hingehört. null, wenn gerade nichts zu tun ist. */
    private Verdict look(Stump stump, Villager villager, long now) {
        Verdict verdict = floor.judge(stump);
        switch (verdict.state()) {
            case READY -> {
                return verdict;
            }
            case STANDING -> replace(stump, stump.later(now + LOOK_AGAIN));
            case BUILT -> {
                forget(stump);
                if (villager != null && villager.getLocation().distance(new Location(world, stump.at().x(), stump.at().y(), stump.at().z())) < 24) {
                    mention(villager, ForesterLines.LEFT, 1);
                }
            }
            case GROWING, UNFIT -> forget(stump);
            case UNLOADED -> { }
        }
        return null;
    }

    /**
     * Was liegen geblieben ist, während niemand da war, oder zu weit weg liegt. Er macht es dort, wo ihm keiner zusieht,
     * und nie mehr, als er in der Zeit geschafft hätte.
     */
    private void catchUp(Post post, long now) {
        if (Pace.owed(post.lastWork, now) < 1) {
            return;
        }
        stumps.stream().filter(stump -> now - stump.felled() >= Pace.OVERDUE && now >= stump.retry()
                && post.covers(stump) && !isTaken(stump) && floor.isLoaded(stump) && isUnseen(stump.at(), UNSEEN))
            .findFirst().ifPresent(stump -> {
                Verdict verdict = look(stump, null, now);
                if (verdict != null) {
                    verdict.remove().forEach(floor::clear);
                    floor.plant(stump, verdict);
                    forget(stump);
                    post.lastWork = Pace.caughtUp(post.lastWork, now);
                    post.planted++;
                }
            });
    }

    private boolean isUnseen(Pos pos, int distance) {
        return world.getPlayers().stream().allMatch(player -> Math.hypot(player.getX() - pos.x(), player.getZ() - pos.z()) > distance);
    }

    private void recruit(Post post, long now) {
        if (!Pace.isWorkingHours(world.getTime()) || !isTicking(post) || now < restUntil.getOrDefault(post.id, 0L)) {
            return;
        }
        restUntil.put(post.id, now + 200);
        Location at = post.at(world);
        Villager applicant = world.getNearbyEntitiesByType(Villager.class, at, APPLICANTS, 16, villager -> isApplicant(villager)
                && villager.isTicking() && !refused.containsKey(villager.getUniqueId()) && director.available(this, villager)
                && errands.values().stream().noneMatch(errand -> errand.villager.equals(villager)))
            .stream().min(Comparator.comparingDouble(villager -> villager.getLocation().distanceSquared(at))).orElse(null);
        if (applicant != null) {
            errands.put(post.id, new Errand.Go(director, applicant, at, 2, at));
        } else if (post.invites && (!post.served || now - post.vacantSince >= SUCCESSOR)
            && isUnseen(new Pos(post.x, post.y, post.z), ARRIVAL_UNSEEN)) {
            Verdict here = new Verdict(State.READY, List.of(new Pos(post.x, post.y, post.z)), List.of());
            Location spot = floor.standing(here, at);
            if (spot != null) {
                hire(post, world.spawn(spot, Villager.class, villager -> {
                    villager.setAdult();
                    villager.setProfession(Villager.Profession.NONE);
                }));
            }
        }
    }

    /** Erwachsen, ohne Beruf und wirklich lebendig, also keine geführte Figur vom Weihnachtsmarkt. */
    private boolean isApplicant(Villager villager) {
        return villager.isValid() && villager.hasAI() && villager.isAdult() && !villager.isSleeping() && !villager.isTrading()
            && !villager.isInsideVehicle() && !villager.getPersistentDataContainer().has(postKey) && !creatures.inEvent(villager)
            && (villager.getProfession() == Villager.Profession.NONE || villager.getProfession() == Villager.Profession.NITWIT);
    }

    /** Wo viel gefällt wurde und noch niemand nachpflanzt, bietet sich ein Bewohner ohne Beruf an. So erfährt man davon. */
    private void offer(long now) {
        if (!Pace.isWorkingHours(world.getTime()) || ThreadLocalRandom.current().nextInt(OFFER_CHANCE) != 0) {
            return;
        }
        for (Player player : world.getPlayers()) {
            if (!SurvivalWorld.isRealPlay(player) || now < offered.getOrDefault(player.getUniqueId(), 0L)) {
                continue;
            }
            Location at = player.getLocation();
            if (posts.values().stream().anyMatch(post -> distance(post, at.getBlockX(), at.getBlockZ()) <= Post.REACH)
                || stumps.stream().filter(stump -> stump.distance(at.getX(), at.getZ()) <= Post.REACH).limit(3).count() < 3) {
                continue;
            }
            world.getNearbyEntitiesByType(Villager.class, at, 8, this::isApplicant).stream().findFirst().ifPresent(villager -> {
                if (bubbles.audience(villager).contains(player)) {
                    offered.put(player.getUniqueId(), now + OFFER_PAUSE);
                    bubbles.speak(villager, Layer.EVERYDAY, null, ForesterLines.WANTED, List.of(player));
                }
            });
        }
    }

    // ----------------------------------------------------------------- Dateien

    private void markDirty() {
        if (!dirty) {
            dirty = true;
            saveAt = world.getGameTime() + SAVE_TICKS;
        }
    }

    private void save() {
        dirty = false;
        String text = text();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(text));
    }

    private String text() {
        return ForesterFile.write(world.getUID(), posts.values(), stumps, closed);
    }

    private void write(String text) {
        synchronized (writing) {
            try {
                Files.createDirectories(file.getParent());
                Path temp = file.resolveSibling("foerster.tmp");
                Files.writeString(temp, text);
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Försterstellen nicht gespeichert", e);
            }
        }
    }

    /** false, wenn die Datei da, aber kaputt ist. Dann bleibt sie zum Nachsehen liegen und die Förster ruhen. */
    private boolean load() {
        if (!Files.exists(file)) {
            return true;
        }
        try {
            ForesterFile.Content content = ForesterFile.read(Files.readString(file));
            if (!content.world().equals(world.getUID())) {
                // Nach einem Umzug auf eine andere Karte gälten die alten Orte und Zeiten sonst einfach weiter
                Path aside = file.resolveSibling("foerster-" + content.world() + ".json");
                Files.move(file, aside, StandardCopyOption.REPLACE_EXISTING);
                plugin.getLogger().info("Die Försterstellen gehören zu einer anderen Welt und liegen jetzt in " + aside.getFileName());
                return true;
            }
            content.posts().forEach(post -> posts.put(post.id, post));
            stumps.addAll(content.stumps());
            closed.addAll(content.closed());
            return true;
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "wald/foerster.json ist nicht lesbar, die Förster ruhen", e);
            return false;
        }
    }

    private void loadForests() {
        Path map = file.resolveSibling("waelder.json");
        if (!Files.exists(map)) {
            return;
        }
        try {
            Location spawn = world.getSpawnLocation();
            forests.addAll(Forest.read(Files.readString(map), spawn.getBlockX(), spawn.getBlockZ()));
            for (Post post : posts.values()) {
                post.forest = post.origin != Origin.KARTE ? null
                    : forests.stream().filter(forest -> forest.name().equals(post.name)).findFirst().orElse(null);
            }
            plugin.getLogger().info(forests.size() + " Hochwälder mit Förster aus waelder.json");
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "waelder.json ist nicht lesbar", e);
        }
    }
}
