package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.auftrag.Agenda;
import io.github.trytobeatthemaster.serverplugin.auftrag.Assignment;
import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Performer;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.auftrag.Report;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;
import io.github.trytobeatthemaster.serverplugin.bewohner.handel.TradeBook;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Acts;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.AttendAct;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Doors;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Landmarks;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Ornaments;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Route;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Scene;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Spots;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Talks;
import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.BookVoice;
import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.FavorBook;
import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.Phrasebook;
import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.Replies;
import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.Words;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Chronicle;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deed;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.FarLife;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Gathering;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Manner;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Memory;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pace;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Objections;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Remark;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Section;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Situation;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Told;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trinkets;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Venture;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Village;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Where;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Will;
import io.github.trytobeatthemaster.serverplugin.kreaturen.CreatureModule;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Dwellers;
import io.github.trytobeatthemaster.serverplugin.rauchen.SmokeModule;
import io.github.trytobeatthemaster.serverplugin.welten.Mode;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.memory.MemoryKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Alle Bewohner der Survival-Welt: wer auflebt, wer gerade nah genug ist, wer dran ist. Läuft ganz im Haupt-Thread mit
 * begrenzter Rechenzeit je Tick, siehe {@link Pace}.
 */
public final class Residents implements Dwellers, Scene.Company {

    private static final int FAR_TICKS = 30 * 20;
    private static final int SAVE_TICKS = 60 * 20;
    private static final int RECHECK_TICKS = 5 * 60 * 20;
    private static final int SECOND_CHECK_TICKS = 10 * 20;
    private static final int BELL_TICKS = 15 * 20;
    private static final int ATTEND_PAUSE = 20 * 20;
    private static final int VILLAGE_RADIUS = 48;
    private static final int RAID_RADIUS = 64;
    private static final double HOMEWARD_FROM = 32;
    private static final double HOMEWARD_TO = 16;
    private static final int HOMEWARD_TICKS = 3 * 60 * 20;
    private static final int DOOR_TICKS = 5;
    private static final int ORNAMENT_TICKS = 5 * 20;
    private static final double CHILD_REACH = 32;
    private static final double ORPHAN_REACH = 16;
    private static final double FOE_TOO_CLOSE = 6;
    private static final int PEER_TICKS = 10;
    /** So lange trägt er etwas bei sich, danach ebenso lange nichts */
    private static final int CARRY_TICKS = 15 * 20;
    /** Nachts arbeitet im Auftrag nur weiter, wer so nah jemanden bei sich hat. Zum Wiederkommen muss man näher heran */
    private static final double COMPANY = 32;
    private static final double COMPANY_AGAIN = 16;

    private record Parents(UUID mother, UUID father) {
    }

    private final JavaPlugin plugin;
    private final BewohnerSettings settings;
    private final RealPlay real;
    private final CreatureModule creatures;
    private final MindStore store;
    private final MindStore.World shared;
    private final Minds minds;
    private final NamespacedKey markKey;
    private final VillageClock clock;
    private final Chronicle chronicle;
    private final Pace pace = new Pace();
    private final Senses senses;
    private final Handlings handlings;
    private final Talks talks;
    private final Replies replies;
    private final Scene scene;
    private final Hearing hearing;
    private final Doors doors = new Doors();
    private final Ornaments ornaments;
    private final Landmarks landmarks;
    private final Lookout lookout;
    private Dwellers.Manners manners = Dwellers.Manners.NONE;
    private Labour labour = Labour.NONE;
    private BiPredicate<UUID, Location> ownTown = (citizen, place) -> false;
    private final Map<UUID, Resident> byEntity = new LinkedHashMap<>();
    private final Map<UUID, Resident> byMind = new HashMap<>();
    private final Map<String, Village> villages = new HashMap<>();
    private final Map<UUID, Parents> parents = new HashMap<>();
    private final Deque<Resident> checks = new ArrayDeque<>();
    private List<Resident> near = List.of();
    private Handlings.Check check;
    private int turn;
    private boolean freeClock;
    /** Wie Handlungen seit dem Start ausgingen, je {@link Will.End} */
    private final Map<String, int[]> results = new TreeMap<>();
    private boolean closed;

    Residents(JavaPlugin plugin, BewohnerSettings settings, RealPlay real, CreatureModule creatures, MindStore store,
              Supplier<List<Location>> festive) {
        this.plugin = plugin;
        this.settings = settings;
        this.real = real;
        this.creatures = creatures;
        this.store = store;
        shared = store.world();
        markKey = new NamespacedKey(plugin, "bewohner");
        clock = new VillageClock(shared.time);
        chronicle = new Chronicle(clock, shared.nextIncident, shared.runs);
        minds = new Minds(shared, store, chronicle, task -> {
            if (!closed && plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, task);
            }
        });
        handlings = new Handlings(markKey, SmokeModule.marks(plugin));
        talks = new Talks(creatures.bubbles(), byMind::get);
        Words words = new Words(Phrasebook.load(ThreadLocalRandom.current()), this::nameOf, this::surroundings, clock::time);
        replies = new Replies(words, ThreadLocalRandom.current());
        ornaments = new Ornaments(plugin, clock, settings.decor());
        landmarks = new Landmarks(festive);
        lookout = new Lookout(plugin, creatures, settings.reach());
        scene = new Scene(new BookVoice(replies, ThreadLocalRandom.current()), talks, byMind::get, ornaments, this);
        senses = new Senses(clock, landmarks, scene);
        hearing = new Hearing(plugin, this);
    }

    // ------------------------------------------------------- Kommen und Gehen

    void welcome(Entity entity) {
        if (entity instanceof Villager && Mode.of(entity.getWorld()) != Mode.SURVIVAL) {
            // In der Kreativwelt sind es nur Kopien
            entity.getPersistentDataContainer().remove(markKey);
            return;
        }
        if (entity instanceof Villager villager && real.home(villager.getWorld())
            && !byEntity.containsKey(villager.getUniqueId())) {
            Resident resident = new Resident(villager,
                new Stagehand(villager, creatures.director(), creatures.bubbles(), pace, doors));
            byEntity.put(villager.getUniqueId(), resident);
            checks.add(resident);
        }
    }

    /** Entladen, tot oder in einer anderen Welt. */
    void farewell(Entity entity) {
        Resident resident = byEntity.remove(entity.getUniqueId());
        if (resident != null) {
            retire(resident, entity.isDead() ? Reason.DIED : Reason.LOST);
            if (resident.mind != null && byMind.remove(resident.mind.id(), resident)) {
                minds.sleep(resident.mind);
            }
        }
    }

    /** Gibt ihn an Vanilla zurück. Der Zustand bleibt erhalten. */
    private void retire(Resident resident, Reason why) {
        if (resident.agenda != null) {
            resident.agenda.close(why);
        }
        interrupt(resident, why);
        if (resident.villager().isValid()) {
            putAway(resident);
        }
        resident.near = false;
    }

    /** Kennung am Villager, dieselbe wie in seinem {@link Mind}. null, wenn er noch keine hat. */
    public UUID mark(Entity entity) {
        String mark = entity.getPersistentDataContainer().get(markKey, PersistentDataType.STRING);
        try {
            return mark == null ? null : UUID.fromString(mark);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Zombie-Umwandlung und Heilung vergeben eine neue Kennung, das Gedächtnis zieht mit um. */
    void moveMark(Entity from, Entity to) {
        UUID mark = mark(from);
        if (mark != null) {
            mark(to, mark);
        }
    }

    /** Dieser Villager ist ab jetzt der Körper dieser Person. Bevor er in die Welt kommt, sonst ist er schon jemand anderes. */
    public void mark(Entity entity, UUID person) {
        entity.getPersistentDataContainer().set(markKey, PersistentDataType.STRING, person.toString());
    }

    void bred(Entity child, Entity mother, Entity father) {
        Resident first = byEntity.get(mother.getUniqueId());
        Resident second = byEntity.get(father.getUniqueId());
        if (first != null && second != null && first.mind != null && second.mind != null) {
            parents.put(child.getUniqueId(), new Parents(first.mind.id(), second.mind.id()));
        }
    }

    // ------------------------------------------------------------- Einstufung

    private void classify(long now, List<Player> watchers) {
        if (check != null) {
            Resident resident = check.resident;
            Handling handling = !resident.villager().isValid() ? resident.handling : instantly(resident);
            boolean unsure = false;
            if (handling == null) {
                handling = check.tick();
                unsure = check.unsure();
            }
            if (handling != null) {
                check = null;
                if (unsure) {
                    checkLater(resident);
                } else {
                    judge(resident, handling);
                }
            }
        } else if (!checks.isEmpty()) {
            // Wer nah an einem Spieler ist, zuerst
            Resident next = checks.stream().min(Comparator.comparingDouble(resident -> distance(resident, watchers))).orElseThrow();
            checks.remove(next);
            if (next.villager().isValid()) {
                check = handlings.check(next);
            }
        } else if (now % RECHECK_TICKS == 0) {
            checks.addAll(byEntity.values());
        }
    }

    @Override
    public void recheck(Villager villager) {
        Resident resident = byEntity.get(villager.getUniqueId());
        Handling handling = resident == null || !villager.isValid() ? null : instantly(resident);
        if (handling == null) {
            recheck((Entity) villager);
        } else {
            judge(resident, handling);
        }
    }

    /** Boot, Lore oder Leine: gilt sofort. Danach wird sein neuer Platz gleich angesehen. */
    void recheck(Entity entity) {
        if (!byEntity.containsKey(entity.getUniqueId())) {
            return;
        }
        // Beim Ereignis selbst sitzt er noch nicht
        Bukkit.getScheduler().runTask(plugin, () -> {
            Resident resident = byEntity.get(entity.getUniqueId());
            if (closed || resident == null || !resident.villager().isValid()) {
                return;
            }
            Handling handling = instantly(resident);
            if (handling != null) {
                judge(resident, handling);
            } else if (!checks.contains(resident) && (check == null || check.resident != resident)) {
                checks.addFirst(resident);
            }
        });
    }

    /** null, wenn erst die Umgebung entscheidet. */
    private Handling instantly(Resident resident) {
        Handling handling = handlings.atOnce(resident.villager());
        if (handling != null) {
            resident.verdict = handling == Handling.FREMD ? "ohne KI oder mit eigener Markierung"
                : "angebunden, im Fahrzeug oder so benannt";
        } else if (minds.isCitizen(mark(resident.villager()))) {
            // Hinter einer geschlossenen Haustür sähe er sonst eingesperrt aus
            resident.verdict = "gehört zu einer Siedlung";
            return Handling.BEWOHNER;
        }
        return handling;
    }

    /** VANILLA gilt sofort, aufleben braucht zwei gleiche Prüfungen. Wer schon einmal auflebte, nur eine. */
    private void judge(Resident resident, Handling handling) {
        boolean known = resident.checked || mark(resident.villager()) != null;
        if (handling != Handling.BEWOHNER) {
            resident.checked = false;
            if (resident.handling == Handling.BEWOHNER) {
                retire(resident, Reason.LOST);
                resident.homeward = false;
                if (resident.body != null) {
                    // Wer verladen wird, soll danach nicht an den alten Platz zurücklaufen
                    resident.body.settle();
                }
            }
            resident.handling = handling;
        } else if (!known) {
            resident.checked = true;
            resident.verdict += ", wird noch einmal geprüft";
            checkLater(resident);
        } else {
            resident.handling = Handling.BEWOHNER;
            if (resident.mind == null && !resident.loading) {
                awaken(resident);
            }
        }
    }

    private void checkLater(Resident resident) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> checks.add(resident), SECOND_CHECK_TICKS);
    }

    private void awaken(Resident resident) {
        UUID mark = mark(resident.villager());
        // Die Welt speichert die Kennung erst nach Minuten. Mit der des Villagers bleibt er auch nach einem Absturz derselbe
        UUID id = mark != null ? mark : resident.villager().getUniqueId();
        if (byMind.containsKey(id) && minds.isCitizen(id)) {
            // Nach einem Absturz kam er noch einmal an, und jetzt taucht auch der alte Körper wieder auf
            plugin.getLogger().info(minds.get(id).title() + " war doppelt da, einer von beiden verschwindet");
            Bukkit.getScheduler().runTask(plugin, resident.villager()::remove);
            return;
        }
        if (byMind.containsKey(id)) {
            // Eine Kopie desselben Villagers bekommt ein eigenes Leben
            id = UUID.randomUUID();
        }
        awaken(resident, id);
    }

    private void awaken(Resident resident, UUID id) {
        resident.loading = true;
        minds.fetch(id).whenComplete((found, problem) -> {
            resident.loading = false;
            if (problem != null) {
                plugin.getLogger().log(Level.WARNING, "Bewohner nicht geladen: " + id, problem);
            } else if (byEntity.get(resident.villager().getUniqueId()) == resident && !byMind.containsKey(id)) {
                settle(resident, found.orElseGet(() -> create(id, resident.villager())));
                if (found.isEmpty()) {
                    // Name und Kennung gehören zusammen auf die Platte, sonst heißt er nach einem Absturz anders
                    store.save(resident.mind);
                    saveShared();
                }
            }
        });
    }

    private Mind create(UUID id, Villager villager) {
        Parents family = parents.remove(villager.getUniqueId());
        return minds.create(id, family == null ? null : minds.get(family.mother()), family == null ? null : minds.get(family.father()));
    }

    private void settle(Resident resident, Mind mind) {
        resident.mind = mind;
        resident.body = new OrderBody(this, resident);
        resident.agenda = new Agenda(mind.key(), resident.body);
        byMind.put(mind.id(), resident);
        minds.wake(mind);
        if (shared.dead.remove(mind.id()) != null) {
            // Zurückgeholt oder nach einem Absturz wieder da: Niemand trauert um einen Lebenden
            byMind.values().forEach(other -> chronicle.lives(other.mind, mind.id()::equals));
            saveShared();
        }
        chronicle.lives(mind, id -> !shared.dead.containsKey(id));
        mark(resident.villager(), mind.id());
        observe(resident);
        mind.pass(clock.time(), Senses.lodging(resident.villager()));
        // Damit nicht alle gleichzeitig loslegen
        resident.will().nudge(now() + ThreadLocalRandom.current().nextInt(40, 200));
    }

    private void observe(Resident resident) {
        Villager villager = resident.villager();
        String given = villager.customName() == null ? null
            : PlainTextComponentSerializer.plainText().serialize(villager.customName());
        if (minds.isCitizen(resident.mind.id())) {
            grow(villager, resident.mind.adult());
        }
        resident.mind.observe(villager.getProfession().getKey().getKey(), villager.isAdult(), given);
        resident.village = villageOf(resident);
    }

    /** Bürger werden nach der Rechnung ihrer Siedlung groß, auch wenn sie dabei nicht geladen sind. */
    private static void grow(Villager villager, boolean adult) {
        villager.setAgeLock(!adult);
        if (adult && !villager.isAdult()) {
            villager.setAdult();
        } else if (!adult && villager.isAdult()) {
            villager.setBaby();
        }
    }

    /** Gleiche Glocke, gleiches Dorf. Ohne Glocke zählt der nächste Bewohner. */
    private Village villageOf(Resident resident) {
        Location bell = Senses.near(resident.villager(), MemoryKey.MEETING_POINT);
        if (bell != null) {
            return villages.computeIfAbsent(bell.getBlockX() + "," + bell.getBlockZ(), Village::new);
        }
        Location here = resident.villager().getLocation();
        return byMind.values().stream().filter(other -> other != resident && other.village != null)
            .min(Comparator.comparingDouble(other -> other.villager().getLocation().distanceSquared(here)))
            .filter(other -> other.villager().getLocation().distance(here) < VILLAGE_RADIUS).map(other -> other.village)
            .orElseGet(() -> resident.village != null ? resident.village
                : villages.computeIfAbsent("bei " + resident.mind.key(), Village::new));
    }

    /** Wer einen Bewohner ansieht, will etwas von ihm: Er bleibt kurz stehen und schaut zurück. */
    void attend(Resident resident, Player player) {
        long now = now();
        if (resident.near && now >= resident.attendAt && resident.priority().compareTo(Priority.TREFFEN) >= 0
            && take(resident, Priority.GESPRAECH, new AttendAct(resident.hand(), player), reason -> { })) {
            resident.attendAt = now + ATTEND_PAUSE;
        }
    }

    // ------------------------------------------------------------------- Takt

    static long now() {
        return Bukkit.getCurrentTick();
    }

    /** Jeden Tick. */
    void tick() {
        long begin = System.nanoTime();
        long now = now();
        pace.start();
        List<Player> watchers = Bukkit.getOnlinePlayers().stream().filter(real::watches).<Player>map(player -> player).toList();
        clock.tick(System.currentTimeMillis(), real.anyone(), freeClock);
        classify(now, watchers);
        if (now % 20 == 0) {
            locate(watchers);
            lookout.gather(watchers, now);
        }
        landmarks.tick();
        if (now % DOOR_TICKS == 0) {
            doors.tick((int) now);
        }
        if (now % ORNAMENT_TICKS == 0) {
            ornaments.tick();
        }
        villages.values().forEach(village -> village.tick(now, this::begin));
        minds.live(now, FAR_TICKS, clock.time(), (int) SurvivalWorld.world().getTime());
        talks.tick(now);
        int index = 0;
        for (Resident resident : List.copyOf(byMind.values())) {
            index++;
            if (!resident.alive()) {
                continue;
            }
            try {
                live(resident, now, index);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Fehler bei " + resident.mind.title() + ", er macht Vanilla weiter", e);
                retire(resident, Reason.BROKEN);
                resident.near = false;
            }
        }
        if (settings.everyday() && pace.everyday()) {
            think(now);
        }
        if (now % SAVE_TICKS == 0) {
            saveShared();
        }
        pace.finish(System.nanoTime() - begin);
    }

    private void live(Resident resident, long now, int index) {
        if (resident.near || resident.agenda.current() != null || resident.homeward) {
            if ((now + index) % pace.step() == 0) {
                step(resident, now);
            }
        } else if ((now + index * 7L) % FAR_TICKS == 0) {
            drift(resident, now);
        }
        if (resident.near && (now + index * 3L) % 20 == 0) {
            carry(resident, now + index * 41L);
            lookout.look(resident, now);
            if (resident.alarmed(now)) {
                resident.will().nudge(now);
            }
        }
        if ((now + index * 11L) % SAVE_TICKS == 0) {
            store.save(resident.mind);
        }
        if ((now + index * 13L) % 100 == 0) {
            observe(resident);
            resident.mind.pass(clock.time(), Senses.lodging(resident.villager()));
        }
    }

    /** In der Vanilla-Zeit sieht man wenigstens, wer er ist. Sein Gehirn merkt davon nichts. */
    private void carry(Resident resident, long time) {
        boolean free = resident.act() == null && resident.agenda.current() == null;
        if (free && !resident.held && !resident.villager().isSleeping() && time / CARRY_TICKS % 2 == 0) {
            resident.carries = true;
            resident.hand().hold(Material.matchMaterial(Trinkets.of(resident.mind, time / CARRY_TICKS)));
        } else if (free) {
            putAway(resident);
        }
    }

    private static void putAway(Resident resident) {
        if (resident.carries) {
            resident.carries = false;
            resident.hand().hold(null);
        }
    }

    private static double distance(Resident resident, List<Player> watchers) {
        Location spot = resident.villager().getLocation();
        return watchers.stream().map(Player::getLocation).filter(at -> at.getWorld() == spot.getWorld())
            .mapToDouble(at -> at.distance(spot)).min().orElse(Double.MAX_VALUE);
    }

    /** Wer ist nah genug an einem Zuschauer. Sind es zu viele, zählen die Nächsten. */
    private void locate(List<Player> watchers) {
        World home = watchers.isEmpty() ? null : watchers.getFirst().getWorld();
        boolean raids = home != null && !home.getRaids().isEmpty();
        Map<Resident, Double> close = new HashMap<>();
        for (Resident resident : byMind.values()) {
            Location spot = resident.villager().getLocation();
            double distance = distance(resident, watchers);
            // Etwas Spielraum, damit am Rand niemand ständig wechselt
            if (distance <= settings.reach() + (resident.near ? 6 : 0) && resident.alive()) {
                close.put(resident, distance);
            }
            resident.raid = raids && home.locateNearestRaid(spot, RAID_RADIUS) != null;
        }
        near = close.entrySet().stream().sorted(Map.Entry.comparingByValue()).limit(settings.limit()).map(Map.Entry::getKey)
            .toList();
        for (Resident resident : byMind.values()) {
            boolean chosen = near.contains(resident);
            if (resident.near && !chosen) {
                interrupt(resident, Reason.LOST);
                putAway(resident);
            }
            resident.near = chosen;
        }
    }

    /** Ein Takt des Körpers. */
    private void step(Resident resident, long now) {
        Reason hold = hold(resident);
        resident.held = hold != null;
        Assignment order = resident.agenda.current();
        if (order != null) {
            interrupt(resident, Reason.BUSY);
            if (resident.body.health() < Objections.WEAK) {
                // Verletzt spielt niemand weiter. Er geht heim und erholt sich
                resident.agenda.close(Reason.DANGER);
                resident.releaseIdle();
                return;
            }
            Reason pause = frozen(order) ? Reason.WORLD_PAUSED : hold != null ? hold : unsettled(resident, now);
            resident.agenda.tick(System.nanoTime() / 1_000_000, pause);
            if (pause == Reason.TALKING) {
                resident.hand().stand();
                resident.hand().lookAt(resident.partner);
            } else if (pause != null || resident.agenda.current() == null) {
                resident.hand().release();
            }
            return;
        }
        if (hold == null && resident.homeward && threatened(resident, now)) {
            hold = Reason.DANGER;
        }
        if (hold != null) {
            interrupt(resident, hold);
            return;
        }
        resident.calmAt = 0;
        Body.Act act = resident.act();
        if (act == null) {
            if (resident.homeward) {
                goHome(resident);
            }
            return;
        }
        Body.Status status = act.tick();
        if (status.finished()) {
            resident.stop(status.problem());
        } else if (resident.will().overdue(now)) {
            resident.stop(Reason.UNREACHABLE);
        }
    }

    /** Was ihn im Auftrag außerdem aufhält: ein Gegner, der Schreck danach, die Nacht oder ein Gespräch. */
    private Reason unsettled(Resident resident, long now) {
        if (threatened(resident, now)) {
            return Reason.DANGER;
        }
        if (offDuty(resident)) {
            return Reason.ASLEEP;
        }
        if (resident.calmAt > 0) {
            resident.calmAt = 0;
            if (Manner.of(resident.mind).chatty()) {
                hearing.speak(resident, Remark.CALM.line(resident.mind, ThreadLocalRandom.current()), null,
                    resident.agenda.current().rank());
            }
        }
        return hearing.interrupts(resident) ? Reason.TALKING : null;
    }

    /** Ein Gegner ist ganz nah oder war es eben. Dann soll Vanilla ihn fliehen lassen, statt dass er stehen bleibt. */
    private boolean threatened(Resident resident, long now) {
        if (now >= resident.peerAt) {
            resident.peerAt = now + PEER_TICKS;
            Manner manner = Manner.of(resident.mind);
            if (Senses.threat(resident.villager(), manner.shy()) != null) {
                resident.calmAt = now + 20L * manner.calming();
            }
        }
        return resident.calmAt > now;
    }

    /** Allein steht nachts niemand draußen, sonst fände ihn der nächste Zombie. */
    private boolean offDuty(Resident resident) {
        Location here = resident.villager().getLocation();
        return resident.offDuty = Section.dark((int) here.getWorld().getTime()) && here.getWorld()
            .getNearbyPlayers(here, resident.offDuty ? COMPANY_AGAIN : COMPANY, real::watches).isEmpty();
    }

    /** Ein Auftrag ist vorbei. Wer dabei weit weggekommen ist, macht sich auf den Rückweg. */
    void released(Resident resident, Report last) {
        Reason why = last.reason();
        if (resident.agenda == null || resident.agenda.current() != null || why == Reason.RELOADED || why != null && why.dropsOut()) {
            return;
        }
        resident.seat = null;
        resident.calmAt = 0;
        resident.pausesForPartner = false;
        Location here = resident.villager().getLocation();
        double way = resident.body.home().distance(here);
        resident.homeward = way > HOMEWARD_FROM;
        if (way <= HOMEWARD_TO) {
            resident.body.settle();
        }
        resident.will().nudge(now() + ThreadLocalRandom.current().nextInt(40, 120));
    }

    private void goHome(Resident resident) {
        Route route = new Route(resident.hand());
        long limit = now() + HOMEWARD_TICKS;
        take(resident, Priority.BEGLEITUNG, () -> now() > limit ? Body.Status.failed(Reason.TIME_UP)
            : switch (route.walk(resident.body.home(), HOMEWARD_TO, Stagehand.STROLL)) {
                case RUNNING -> Body.Status.RUNNING;
                case THERE -> Body.Status.DONE;
                case STUCK, UNREACHABLE -> Body.Status.failed(Reason.UNREACHABLE);
            }, reason -> {
                resident.homeward = reason != null && reason != Reason.TIME_UP && reason != Reason.UNREACHABLE;
                if (reason == null) {
                    resident.body.settle();
                }
            });
    }

    /** Ein echter Auftrag wartet, bis alle wieder normal spielen. */
    boolean frozen(Assignment order) {
        return !order.probe() && !real.open();
    }

    /** Was gerade Vorrang hat, null wenn nichts. */
    Reason hold(Resident resident) {
        Villager villager = resident.villager();
        if (villager.isSleeping()) {
            return Reason.ASLEEP;
        }
        if (villager.isTrading()) {
            return Reason.TRADING;
        }
        Long bell = villager.getMemory(MemoryKey.HEARD_BELL_TIME);
        if (resident.raid || resident.panics(now())
            || bell != null && villager.getWorld().getGameTime() - bell < BELL_TICKS) {
            resident.calmAt = now() + 20L * Manner.of(resident.mind).calming();
            return Reason.DANGER;
        }
        return inEvent(resident) ? Reason.BUSY : null;
    }

    /** Lichterfest, Raub oder jemand anderes führt ihn gerade. */
    boolean inEvent(Resident resident) {
        return creatures.inEvent(resident.villager()) || creatures.director().claimed(resident.hand(), resident.villager());
    }

    /** Hört auf, macht danach aber vielleicht weiter. */
    private void interrupt(Resident resident, Reason why) {
        if (resident.act() != null) {
            resident.stop(why);
        }
    }

    private void think(long now) {
        for (int i = 0; i < near.size(); i++) {
            Resident resident = near.get((turn + i) % near.size());
            if (!resident.alive() || resident.held || !resident.will().due(now)
                || resident.priority().above(resident.alarmed(now) ? Priority.GESPRAECH : Priority.TREFFEN)) {
                continue;
            }
            if (!pace.decide()) {
                turn = (turn + i) % near.size();
                return;
            }
            decide(resident, now);
        }
    }

    private void decide(Resident resident, long now) {
        Situation situation = senses.look(resident, byMind.values(), now);
        resident.mind.planDay(situation.worldDay());
        Will will = resident.will();
        Optional<Choice> choice = will.think(resident.mind, situation, resident.village);
        if (choice.isPresent()) {
            play(resident, choice.get());
        }
        if (will.takeDoubt()) {
            checks.addFirst(resident);
        }
    }

    private void play(Resident resident, Choice choice) {
        if (choice.deed().where() == Where.ENTWARNUNG) {
            resident.calm();
        }
        // Das alte Ende betrifft den Willen nicht mehr, er hat schon neu entschieden
        resident.play(Acts.of(choice.deed()).begin(resident, choice, scene), choice.deed().priority(),
            reason -> finished(resident, choice, reason));
        Gathering gathering = choice.gathering();
        if (gathering != null && resident.mind.id().equals(gathering.host())) {
            for (Resident other : near) {
                if (other != resident && other.village == resident.village) {
                    other.will().nudge(now() + ThreadLocalRandom.current().nextInt(10, 70));
                }
            }
        }
    }

    private void finished(Resident resident, Choice choice, Reason reason) {
        if (resident.will().current() != choice) {
            return;
        }
        boolean working = resident.villager().getMemory(MemoryKey.JOB_SITE) != null
            && Section.workTime((int) resident.villager().getWorld().getTime());
        Will.End end = reason == null ? Will.End.DONE : switch (reason) {
            case UNREACHABLE -> Will.End.FAILED;
            case TARGET_GONE -> Will.End.LONELY;
            default -> Will.End.INTERRUPTED;
        };
        if (end == Will.End.FAILED && choice.deed().where() == Where.LIEBLINGSPLATZ) {
            resident.mind.favour(null);
        }
        resident.will().end(end, resident.mind, now(), working);
        results.computeIfAbsent(choice.deed().id(), key -> new int[Will.End.values().length])[end.ordinal()]++;
    }

    /** Ein Treffen geht genau jetzt los. */
    private void begin(Gathering gathering) {
        List<Mind> members = gathering.members().stream().map(byMind::get).filter(Objects::nonNull)
            .map(Resident::mind).toList();
        if (!members.isEmpty()) {
            List<Told> news = chronicle.together(gathering.deed(), members);
            Venture venture = !gathering.deed().gossips() ? null : Venture.propose(members, clock.time(),
                (int) byMind.get(members.getFirst().id()).villager().getWorld().getTime()).orElse(null);
            talks.start(gathering, scene.voice().exchange(new Voice.Round(gathering.deed(), members, news, venture)));
        }
    }

    /** Geladen, aber niemand sieht hin. */
    private void drift(Resident resident, long now) {
        List<Mind> others = byMind.values().stream()
            .filter(other -> other != resident && other.village == resident.village).map(Resident::mind).toList();
        FarLife.step(resident.mind, others, now, (int) resident.villager().getWorld().getTime(),
            (listener, teller) -> chronicle.told(listener, teller));
    }

    // ---------------------------------------------------------- Für die anderen

    /**
     * Übernimmt einen Bewohner für etwas Eigenes, zum Beispiel ein Gespräch. Vanilla-Vorrang und Aufträge unterbrechen
     * es trotzdem.
     *
     * @param ended bekommt den Grund, null wenn die Handlung fertig wurde
     * @return false, wenn gerade etwas Wichtigeres läuft
     */
    @Override
    public boolean take(Resident resident, Priority priority, Body.Act act, Consumer<Reason> ended) {
        if (!resident.alive() || resident.agenda.current() != null || hold(resident) != null
            || resident.priority().above(priority)) {
            return false;
        }
        resident.play(act, priority, ended);
        return true;
    }

    @Override
    public List<Resident> idle(Resident around, double radius) {
        Location here = around.villager().getLocation();
        long now = now();
        return near.stream().filter(other -> other != around && other.alive() && !other.held
            && other.villager().getLocation().distance(here) <= radius
            && other.sociable(now, Section.workTime((int) here.getWorld().getTime())
                && other.villager().getMemory(MemoryKey.JOB_SITE) != null)).toList();
    }

    /** Das eigene Kind, oder eins ohne Eltern gleich nebenan. Wer dafür am Gegner vorbei müsste, lässt es. */
    @Override
    public Resident childInDanger(Resident adult) {
        UUID me = adult.mind.id();
        Location here = adult.villager().getLocation();
        return near.stream().filter(child -> {
            if (!child.alive() || child.held || child.mind.adult() || child.foe() == null || !child.foe().isValid()
                || child.priority() == Priority.GEFAHR && child.will().current() == null) {
                return false;
            }
            Location spot = child.villager().getLocation();
            boolean own = me.equals(child.mind.mother()) || me.equals(child.mind.father());
            return (own || child.mind.mother() == null) && spot.distance(here) < (own ? CHILD_REACH : ORPHAN_REACH)
                && child.foe().getLocation().distance(spot) > FOE_TOO_CLOSE && Spots.openSky(spot);
        }).min(Comparator.comparingDouble(child -> child.villager().getLocation().distanceSquared(here))).orElse(null);
    }

    @Override
    public boolean firstToSee(Mob foe) {
        return lookout.firstToSee(foe, now());
    }

    /** Wirft einen harmlosen Schneeball. */
    @Override
    public void lob(Resident resident, Location target) {
        creatures.lob(resident.villager(), target);
    }

    /** Beendet, was mit {@link #take} begann, falls es noch läuft. */
    public void dismiss(Resident resident, Body.Act act, Reason why) {
        if (resident.act() == act) {
            resident.stop(why);
        }
    }

    public Optional<Resident> of(Entity villager) {
        return Optional.ofNullable(byEntity.get(villager.getUniqueId()));
    }

    /** Nur Geladene. */
    public Optional<Resident> of(UUID mind) {
        return Optional.ofNullable(byMind.get(mind));
    }

    public Collection<Resident> all() {
        return List.copyOf(byEntity.values());
    }

    /** Alle, die wirklich leben. */
    public List<Resident> living() {
        return byMind.values().stream().filter(Resident::alive).toList();
    }

    /** Seine Seite für Auftraggeber. */
    public Performer performer(Resident resident) {
        return new ResidentPerformer(this, resident);
    }

    /** Alle Personen, auch Bürger, die nicht geladen sind. */
    public Minds minds() {
        return minds;
    }

    public Chronicle chronicle() {
        return chronicle;
    }

    /** Alles, was Spieler zu Bewohnern sagen, geht hier durch. */
    public Hearing hearing() {
        return hearing;
    }

    Voice voice() {
        return scene.voice();
    }

    public VillageClock clock() {
        return clock;
    }

    public RealPlay real() {
        return real;
    }

    public Pace pace() {
        return pace;
    }

    Senses senses() {
        return senses;
    }

    Map<String, int[]> results() {
        return results;
    }

    /** Alle, die gerade voll aktiv sind. */
    public List<Resident> near() {
        return near;
    }

    /** Das Antwortbuch, gesprochen von einem Bewohner. */
    public Replies replies() {
        return replies;
    }

    public FavorBook favors() {
        return shared.favors;
    }

    public TradeBook trades() {
        return shared.trade;
    }

    /** Sichert sofort, was das Dorf teilt. Nach jeder Zusage, jedem Lohn und jedem Geschäft aufrufen. */
    public void remember() {
        saveShared();
    }

    /** Wie sich Bewohner Spielern gegenüber verhalten. */
    public void setManners(Dwellers.Manners manners) {
        this.manners = manners;
    }

    /** @param ownTown Liegt diese Stelle in dem Ort, zu dem er gehört? Dort ist ihm kein Weg zu weit */
    public void setOwnTown(BiPredicate<UUID, Location> ownTown) {
        this.ownTown = ownTown;
    }

    boolean ownTown(Mind mind, Location place) {
        return mind.adult() && ownTown.test(mind.id(), place);
    }

    void setLabour(Labour labour) {
        this.labour = labour;
    }

    Labour labour() {
        return labour;
    }

    /** Was sie im Auftrag alles können. */
    Set<Skill> skills() {
        Set<Skill> all = EnumSet.copyOf(OrderBody.SKILLS);
        all.addAll(labour.skills());
        return all;
    }

    @Override
    public String reply(Villager villager, Occasion occasion, Player player) {
        return of(villager).filter(Resident::alive).map(resident -> manners.reply(villager, occasion, player)).orElse(null);
    }

    /** Marken für Tageszeit und Wetter dort, wo er ist. */
    public Set<String> surroundings(Mind mind) {
        Resident resident = byMind.get(mind.id());
        if (resident == null) {
            return Set.of();
        }
        Location spot = resident.villager().getLocation();
        World world = spot.getWorld();
        return Words.surroundings((int) world.getTime(), world.hasStorm(), Senses.cold(spot), world.isThundering());
    }

    int nearCount() {
        return near.size();
    }

    boolean toggleFreeClock() {
        freeClock = !freeClock;
        return freeClock;
    }

    /** Lässt ihn sofort etwas Bestimmtes tun, nur zum Ausprobieren. Bedürfnisse und Gedächtnis bleiben, wie sie sind. */
    String demonstrate(Resident resident, Deed deed) {
        if (deed.shared()) {
            return "Das geht nur zusammen mit anderen und nicht auf Befehl.";
        }
        Point place = senses.look(resident, byMind.values(), now()).spots().get(deed.where());
        if (place == null) {
            return "Dafür fehlt ihm der Ort.";
        }
        Choice choice = new Choice(deed, place, null, null, 0, List.of());
        return take(resident, Priority.GESPRAECH, Acts.of(deed).begin(resident, choice, scene), reason -> { }) ? null
            : "Gerade hat etwas anderes Vorrang.";
    }

    /** null, wenn ihn hier niemand mehr kennt. */
    public String nameOf(UUID id) {
        String name = minds.nameOf(id);
        return name != null ? name : Bukkit.getOfflinePlayer(id).getName();
    }

    /** Eine Erinnerung in einem Satz mit Alter und Quelle. */
    String describe(Memory memory) {
        return Words.when(memory, clock.time()) + ": " + Words.fact(memory, this::nameOf).orElse(memory.topic().name().toLowerCase(Locale.ROOT));
    }

    /** @param tried beim Ausprobieren gestorben, dann bleiben auch seine Bitten */
    void bury(Resident resident, String snapshot, boolean tried) {
        Mind mind = resident.mind;
        // Erst abmelden, sonst speichert farewell die Datei noch einmal
        byMind.remove(mind.id(), resident);
        minds.forget(mind.id());
        retire(resident, Reason.DIED);
        resident.mind = null;
        if (!tried) {
            shared.favors.drop(mind.id());
        }
        shared.dead.put(mind.id(), System.currentTimeMillis());
        store.bury(mind, snapshot, tried);
        saveShared();
    }

    /** Starb, ohne gerade ein Villager zu sein, etwa als Zombie. */
    public void lost(UUID id) {
        Mind mind = minds.get(id);
        if (mind != null) {
            minds.forget(id);
            shared.favors.drop(id);
            shared.dead.put(id, System.currentTimeMillis());
            store.bury(mind, null, false);
            saveShared();
        }
    }

    /** Steht schon wieder in der Welt, auch wenn er noch nicht aufgelebt ist. */
    public boolean stands(UUID mind) {
        return byMind.containsKey(mind) || byEntity.values().stream().anyMatch(resident -> mind.equals(mark(resident.villager())));
    }

    @Override
    public boolean untouched(Villager villager) {
        return of(villager).map(resident -> resident.handling == Handling.VANILLA).orElse(false);
    }

    @Override
    public boolean lively(Villager villager) {
        return of(villager).filter(Resident::alive).isPresent();
    }

    /** Farmen nie. Bewohner geben ihren Alltag her, aber kein Treffen, kein Gespräch und keinen Auftrag, und nicht bei Gefahr. */
    @Override
    public boolean spares(Villager villager, Object owner, Object holder) {
        Resident resident = byEntity.get(villager.getUniqueId());
        if (resident == null || resident.handling == Handling.FREMD) {
            return holder == null;
        }
        if (owner == resident.hand()) {
            return holder == null;
        }
        return resident.alive() && (holder == null || holder == resident.hand()) && !resident.priority().above(Priority.ALLTAG)
            && !resident.homeward && resident.foe() == null && hold(resident) == null;
    }

    @Override
    public void lend(Villager villager, Object owner) {
        of(villager).filter(resident -> owner != resident.hand()).ifPresent(resident -> {
            interrupt(resident, Reason.BUSY);
            putAway(resident);
        });
    }

    List<Performer> performers() {
        return living().stream().<Performer>map(resident -> new ResidentPerformer(this, resident)).toList();
    }

    // -------------------------------------------------------------- Speichern

    private void saveShared() {
        shared.time = clock.time();
        shared.nextIncident = chronicle.nextIncident();
        shared.runs = chronicle.runs();
        store.save(shared);
    }

    /** Gibt alle zurück und speichert. Danach ist dieses Objekt verbraucht. */
    void close() {
        closed = true;
        for (Resident resident : all()) {
            retire(resident, Reason.RELOADED);
            if (resident.mind != null) {
                store.save(resident.mind);
            }
        }
        minds.saveCitizens();
        talks.clear();
        doors.closeAll();
        ornaments.clear();
        saveShared();
        byEntity.clear();
        byMind.clear();
    }
}
