package io.github.trytobeatthemaster.serverplugin.kreaturen;

import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Formation;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.GroupPlan;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Plans;
import io.github.trytobeatthemaster.serverplugin.musik.MusicPlayer;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Bell;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BellRingEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/** Startet Ereignisse, lässt höchstens eins zugleich laufen und reicht ihm weiter, was in der Welt passiert. */
final class EventManager implements Listener {

    private static final int VILLAGE_RADIUS = 48;
    private static final int MIN_VILLAGERS = 3;
    private static final int COOKIES = 8;
    private static final int EVENING_START = 11000;
    private static final int EVENING_END = 13500;
    private static final int NIGHT_START = 13000;
    private static final int NIGHT_END = 16000;
    private static final int FESTIVAL_PAUSE = 2;
    private static final int RAID_PAUSE = 3;
    /** Abstand der Prüfung, ob nachts ein Raub beginnt */
    static final int NIGHT_CHECK_SECONDS = 20;
    private static final int STAY_SECONDS = 120;
    /** Wer später wieder einsteigt, landet wie sonst auch an seinem Bett */
    private static final int RETURN_TICKS = 5 * 60 * 20;

    private record Fallen(Location center, int tick) {
    }

    private final Stage stage;
    private final Bubbles bubbles;
    private final Director director;
    private final Creatures creatures;
    private final SnowedIn snowedIn;
    private final MusicPlayer music;
    /** Wie lange schon jemand im Dorf mit dieser Glocke ist, in Sekunden */
    private Map<Location, Integer> stays = new HashMap<>();
    private final Map<Location, Long> rolled = new HashMap<>();
    /** Wer im Raub gestorben ist und wohin er zurückkommt */
    private final Map<UUID, Fallen> returning = new HashMap<>();
    private GroupEvent current;

    EventManager(Stage stage, Bubbles bubbles, Director director, Creatures creatures, SnowedIn snowedIn, MusicPlayer music) {
        this.stage = stage;
        this.bubbles = bubbles;
        this.director = director;
        this.creatures = creatures;
        this.snowedIn = snowedIn;
        this.music = music;
    }

    GroupEvent current() {
        return current;
    }

    /** Startet ein Ereignis im Dorf an diesem Ort, per Befehl immer als Probe. Ergebnis ist eine Fehlermeldung, null wenn es geklappt hat. */
    String start(GroupPlan plan, Location near, boolean probe) {
        String problem = problem(plan, near, probe);
        if (problem != null) {
            return problem;
        }
        Block bell = bells(near).stream().min(Comparator.comparingDouble(
            block -> block.getLocation().distanceSquared(near))).orElse(null);
        if (bell == null) {
            return "Hier ist keine Glocke in " + VILLAGE_RADIUS + " Blöcken.";
        }
        problem = villageProblem(plan, bell.getLocation(), probe);
        if (problem == null) {
            begin(plan, bell.getLocation(), probe, null);
        }
        return problem;
    }

    private String villageProblem(GroupPlan plan, Location bell, boolean probe) {
        if (villagers(bell) < MIN_VILLAGERS) {
            return "Dafür braucht es mindestens " + MIN_VILLAGERS + " Dorfbewohner an der Glocke.";
        }
        return deserted(bell, plan, probe) ? "Es ist kein Spieler in der Nähe der Glocke." : null;
    }

    /** Geschenkeraub an einem beliebigen Ort, auch ohne Dorf. listener bekommt genau einmal das Ergebnis. */
    String startRaid(Location middle, boolean probe, Consumer<RaidReport> listener) {
        String problem = problem(Plans.RAID, middle, probe);
        if (problem == null && deserted(middle, Plans.RAID, probe)) {
            problem = "Es ist kein Spieler in der Nähe.";
        }
        if (problem == null) {
            begin(Plans.RAID, middle.clone(), probe, listener);
        }
        return problem;
    }

    private boolean deserted(Location spot, GroupPlan plan, boolean probe) {
        return stage.playersNear(spot, plan.radius()).stream().noneMatch(player -> probe || stage.plays(player));
    }

    private void begin(GroupPlan plan, Location spot, boolean probe, Consumer<RaidReport> listener) {
        current = new GroupEvent(stage, bubbles, director, creatures, snowedIn, music, plan, spot, probe, listener);
    }

    /** Was unabhängig vom Dorf gegen den Start spricht, null wenn nichts. */
    String problem(GroupPlan plan, Location spot, boolean probe) {
        if (!stage.plugin.isEnabled()) {
            return "Der Server lädt gerade neu.";
        }
        if (current != null) {
            return "Es läuft schon etwas: " + current.plan().title() + ".";
        }
        if (!(plan == Plans.FESTIVAL ? stage.settings.festival() : stage.settings.raid())) {
            return plan.title() + " ist in der config.yml abgeschaltet.";
        }
        if (stage.gameRunning()) {
            return "Erst muss das laufende Minispiel vorbei sein.";
        }
        if (!probe && !stage.open()) {
            return "Gerade sind nicht alle in der Survival-Welt. Wartet, bis alle normal spielen.";
        }
        if (!plan.peaceful() && stage.settings.limit() < Plans.MIN_FOES) {
            return "In der config.yml sind zu wenige Kreaturen erlaubt (obergrenze).";
        }
        if (!plan.peaceful() && spot.getWorld().getDifficulty() == Difficulty.PEACEFUL) {
            return "Auf Friedlich traut sich die Bande nicht. Stellt die Schwierigkeit um.";
        }
        return spot.getWorld().locateNearestRaid(spot, 96) != null ? "Hier läuft gerade ein echter Überfall." : null;
    }

    boolean stop() {
        GroupEvent event = current;
        if (event == null) {
            return false;
        }
        try {
            event.abandon();
        } finally {
            clear(event);
        }
        return true;
    }

    /** Jede Sekunde. */
    void second() {
        GroupEvent event = current;
        if (event != null) {
            try {
                event.second();
            } finally {
                clear(event);
            }
        }
    }

    void skip() {
        GroupEvent event = current;
        try {
            event.skip();
        } finally {
            clear(event);
        }
    }

    private void clear(GroupEvent event) {
        if (event.over() && current == event) {
            // Erst freigeben: Wer das Ergebnis bekommt, darf gleich etwas Neues starten
            current = null;
            if (event.counts()) {
                mark(event.bell().getBlock(), event.plan());
            }
            event.deliver();
        }
    }

    void step() {
        if (current != null) {
            current.step();
        }
    }

    // ------------------------------------------------------------- Dorf finden

    /** Glocken in der Nähe, nur in geladenen Chunks. */
    private static List<Block> bells(Location near) {
        World world = near.getWorld();
        List<Block> bells = new ArrayList<>();
        int chunkX = near.getBlockX() >> 4;
        int chunkZ = near.getBlockZ() >> 4;
        int reach = VILLAGE_RADIUS / 16;
        for (int x = chunkX - reach; x <= chunkX + reach; x++) {
            for (int z = chunkZ - reach; z <= chunkZ + reach; z++) {
                if (world.isChunkLoaded(x, z)) {
                    Collection<BlockState> found = world.getChunkAt(x, z)
                        .getTileEntities(block -> block.getType() == Material.BELL, false);
                    found.stream().map(BlockState::getBlock)
                        .filter(block -> block.getLocation().distance(near) <= VILLAGE_RADIUS).forEach(bells::add);
                }
            }
        }
        return bells;
    }

    private static int villagers(Location bell) {
        return Stage.villagers(bell, VILLAGE_RADIUS).size();
    }

    private NamespacedKey key(GroupPlan plan) {
        return new NamespacedKey(stage.plugin, "zuletzt_" + plan.id());
    }

    private static long day(World world) {
        return world.getFullTime() / 24000;
    }

    /** Merkt sich den Tag an der Glocke selbst, damit die Pause auch einen Neustart übersteht. */
    private void mark(Block bell, GroupPlan plan) {
        if (bell.getState() instanceof Bell state) {
            state.getPersistentDataContainer().set(key(plan), PersistentDataType.LONG, day(bell.getWorld()));
            state.update(false, false);
        }
    }

    /** Tage, die das Dorf noch Ruhe hat. Alle Glocken zählen, sonst ließe sich die Pause mit einer zweiten umgehen. */
    private long rest(Location near, GroupPlan plan, int pause) {
        long today = day(near.getWorld());
        long left = 0;
        for (Block bell : bells(near)) {
            if (bell.getState(false) instanceof Bell state) {
                PersistentDataContainer data = state.getPersistentDataContainer();
                long last = data.getOrDefault(key(plan), PersistentDataType.LONG, Long.MIN_VALUE / 2);
                // Liegt der Tag in der Zukunft, wurde die Uhr zurückgestellt
                if (last <= today) {
                    left = Math.max(left, last + pause - today);
                }
            }
        }
        return left;
    }

    // --------------------------------------------------------- Von allein starten

    /** Lichterfest: abends schleichen und mit acht Keksen in der Hand auf die Glocke klicken. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onBellClick(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
            || event.getClickedBlock().getType() != Material.BELL || !player.isSneaking()
            || event.useInteractedBlock() == Event.Result.DENY || !stage.settings.festival() || !stage.present(player)
            || !stage.home(player.getWorld())) {
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() != Material.COOKIE) {
            return;
        }
        event.setCancelled(true);
        Location bell = event.getClickedBlock().getLocation();
        long time = bell.getWorld().getTime();
        if (!stage.plays(player)) {
            tell(player, "Im Kreativmodus beginnt kein Fest. /kreatur fest macht eine Probe.");
            return;
        }
        long rest = rest(bell, Plans.FESTIVAL, FESTIVAL_PAUSE);
        if (hand.getAmount() < COOKIES) {
            tell(player, "Für ein Lichterfest braucht es " + COOKIES + " Kekse in der Hand.");
        } else if (time < EVENING_START || time > EVENING_END) {
            tell(player, "Ein Lichterfest beginnt abends, wenn es dämmert.");
        } else if (rest > 0) {
            tell(player, rest == 1 ? "Das Dorf räumt noch auf. Morgen wieder." : "Das Dorf räumt noch auf. In "
                + rest + " Tagen wieder.");
        } else {
            String problem = start(Plans.FESTIVAL, bell, false);
            if (problem == null) {
                hand.subtract(COOKIES);
            } else {
                tell(player, problem);
            }
        }
    }

    private static void tell(Player player, String text) {
        player.sendActionBar(Layer.EVENT.text(text));
    }

    /** Geschenkeraub: nachts mit etwas Glück, wenn schon länger jemand im Dorf ist. */
    void checkNight() {
        if (!stage.settings.raid() || stage.settings.raidChance() == 0) {
            return;
        }
        Set<Location> seen = new HashSet<>();
        Map<Location, Integer> before = stays;
        Map<Location, Integer> next = new HashMap<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!stage.plays(player) || !stage.home(player.getWorld())) {
                continue;
            }
            bells(player.getLocation()).stream().map(Block::getLocation)
                .min(Comparator.comparingDouble(bell -> bell.distanceSquared(player.getLocation())))
                .filter(seen::add)
                .ifPresent(bell -> next.put(bell, before.getOrDefault(bell, 0) + NIGHT_CHECK_SECONDS));
        }
        stays = next;
        for (Map.Entry<Location, Integer> stay : next.entrySet()) {
            Location bell = stay.getKey();
            long time = bell.getWorld().getTime();
            long today = day(bell.getWorld());
            if (current != null || stay.getValue() < STAY_SECONDS || time < NIGHT_START || time > NIGHT_END
                || rolled.getOrDefault(bell, -1L) == today || rest(bell, Plans.RAID, RAID_PAUSE) > 0
                // Erst prüfen, dann würfeln: Sonst wäre der Versuch dieser Nacht umsonst verbraucht
                || problem(Plans.RAID, bell, false) != null || villageProblem(Plans.RAID, bell, false) != null) {
                continue;
            }
            rolled.put(bell, today);
            if (Creatures.random(100) < stage.settings.raidChance()) {
                begin(Plans.RAID, bell, false, null);
            }
        }
    }

    // --------------------------------------------------------------- Weiterreichen

    @EventHandler(ignoreCancelled = true)
    public void onRing(BellRingEvent event) {
        if (current == null || !current.isBell(event.getBlock().getLocation())) {
            return;
        }
        if (current.plan().peaceful()) {
            // Echtes Läuten schickt Dorfbewohner ins Haus, beim Fest klingt sie nur
            event.setCancelled(true);
            Stage.sound(current.center(), Sound.BLOCK_BELL_USE, 0.6f, 1);
        } else if (event.getEntity() instanceof Player player && current.admits(player)
            || event.getEntity() instanceof Projectile ball && ball.getShooter() instanceof Player shooter
            && current.admits(shooter)) {
            current.ring();
        }
    }

    @EventHandler
    public void onClick(PlayerInteractEntityEvent event) {
        if (current != null && stage.isHelper(event.getRightClicked())
            && current.admits(event.getPlayer()) && current.click(event.getRightClicked(), event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPunch(PrePlayerAttackEntityEvent event) {
        if (current != null && stage.isHelper(event.getAttacked()) && current.admits(event.getPlayer())
            && current.click(event.getAttacked(), event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onJump(PlayerJumpEvent event) {
        if (current != null && current.admits(event.getPlayer())) {
            current.jump(event.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onDrop(PlayerDropItemEvent event) {
        if (current != null && current.admits(event.getPlayer())) {
            current.dropped(event.getPlayer(), event.getItemDrop());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMerge(ItemMergeEvent event) {
        if (current != null && (current.reserved(event.getEntity()) || current.reserved(event.getTarget()))) {
            event.setCancelled(true);
        }
    }

    /** Wer nur ausprobiert, soll den anderen nicht den Sieg schenken. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onOutsider(EntityDamageByEntityEvent event) {
        if (current != null && event.getDamageSource().getCausingEntity() instanceof Player player
            && current.isFoe(event.getEntity()) && !current.admits(player)) {
            event.setCancelled(true);
            tell(player, "Du bist nicht im Überlebensmodus und spielst hier nicht mit.");
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onHit(EntityDamageByEntityEvent event) {
        if (current != null && event.getDamageSource().getCausingEntity() instanceof Player player) {
            current.hit(event.getEntity(), player);
        }
    }

    /** Eine Probe bringt auch keine Beute. */
    @EventHandler(ignoreCancelled = true)
    public void onProbeLoot(EntityDeathEvent event) {
        if (current != null && current.probe() && current.isFoe(event.getEntity())) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        if (current != null) {
            current.died(event.getEntity());
        }
    }

    /** Beim Geschenkeraub verliert niemand seine Sachen, und zurück geht es an denselben Ort. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        if (current == null || current.plan().peaceful() || !current.takesPart(player)) {
            return;
        }
        event.setKeepInventory(true);
        event.getDrops().clear();
        event.setKeepLevel(true);
        event.setDroppedExp(0);
        returning.put(player.getUniqueId(), new Fallen(current.center(), Stage.now()));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        if (event.getRespawnReason() == PlayerRespawnEvent.RespawnReason.END_PORTAL) {
            return;
        }
        Fallen fallen = returning.remove(event.getPlayer().getUniqueId());
        if (fallen == null || Stage.now() - fallen.tick() > RETURN_TICKS) {
            return;
        }
        Location center = fallen.center();
        Formation.Offset offset = Formation.circle(Creatures.random(8), 8, 4, 0);
        Location spot = Stage.ground(center, center.getX() + offset.x(), center.getZ() + offset.z(), 4);
        event.setRespawnLocation(spot != null ? spot : center.clone());
    }

    /** Während des Festes bleibt das Dorf frei von Monstern. */
    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (current != null && current.plan().peaceful() && event.getEntity() instanceof Monster
            && event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL && current.covers(event.getLocation())) {
            event.setCancelled(true);
        }
    }
}
