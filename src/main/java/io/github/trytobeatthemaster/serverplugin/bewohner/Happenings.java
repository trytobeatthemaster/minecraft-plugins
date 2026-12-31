package io.github.trytobeatthemaster.serverplugin.bewohner;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.SnowballAct;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Spots;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Encounter;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Encounter.Cause;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Encounter.Claim;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Encounter.Target;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Incident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.kreaturen.CreatureModule;
import io.papermc.paper.event.player.PlayerTradeEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.EntityUnleashEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.event.world.ClockTimeSkipEvent;
import org.bukkit.event.world.TimeSkipEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Was in der Welt geschieht und Bewohner angeht. Nur echtes Spiel hinterlässt Erinnerungen, siehe {@link Encounter}. */
final class Happenings implements Listener {

    private static final double SIGHT = 16;
    private static final double HELP = 12;

    private static final Pattern DEADLY = Pattern.compile("\\b(kill|damage)\\b");

    private final JavaPlugin plugin;
    private final Residents residents;
    private final CreatureModule creatures;
    private final Repute repute;
    /** Letzter echter Schlag je Spieler, damit {@code /damage ... by} nicht zählt */
    private final Map<UUID, Integer> strikes = new HashMap<>();
    /** Zuletzt ein Befehl, der verletzt */
    private int commandedAt = -1;
    /** Beim Ausprobieren Getötete, die noch niemand gemeldet hat */
    private final List<String> lost = new ArrayList<>();

    Happenings(JavaPlugin plugin, Residents residents, CreatureModule creatures) {
        this.plugin = plugin;
        this.residents = residents;
        this.creatures = creatures;
        repute = new Repute(plugin);
    }

    void close() {
        repute.restoreAll();
        report();
    }

    @EventHandler
    public void onAdd(EntityAddToWorldEvent event) {
        residents.welcome(event.getEntity());
    }

    @EventHandler
    public void onRemove(EntityRemoveFromWorldEvent event) {
        residents.farewell(event.getEntity());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onTransform(EntityTransformEvent event) {
        event.getTransformedEntities().forEach(entity -> residents.moveMark(event.getEntity(), entity));
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onBreed(EntityBreedEvent event) {
        if (event.getEntity() instanceof Villager) {
            residents.bred(event.getEntity(), event.getMother(), event.getFather());
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onWeather(WeatherChangeEvent event) {
        if (residents.real().home(event.getWorld())) {
            residents.senses().weatherChanged(Residents.now());
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onSlept(TimeSkipEvent event) {
        if (event.getSkipReason() == ClockTimeSkipEvent.SkipReason.NIGHT_SKIP && residents.real().home(event.getWorld())) {
            residents.clock().slept(event.getSkipAmount());
        }
    }

    // ------------------------------------------------------- Boot und Leine

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onMount(EntityMountEvent event) {
        residents.recheck(event.getEntity());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onDismount(EntityDismountEvent event) {
        residents.recheck(event.getEntity());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onLeash(PlayerLeashEntityEvent event) {
        residents.recheck(event.getEntity());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onUnleash(EntityUnleashEvent event) {
        residents.recheck(event.getEntity());
    }

    // ---------------------------------------------------------------- Taten

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        ordered(event.getMessage());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onCommand(ServerCommandEvent event) {
        ordered(event.getCommand());
    }

    private void ordered(String command) {
        if (DEADLY.matcher(command).find()) {
            commandedAt = Bukkit.getCurrentTick();
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onStrike(PrePlayerAttackEntityEvent event) {
        strikes.put(event.getPlayer().getUniqueId(), Bukkit.getCurrentTick());
    }

    /**
     * Kam der Schaden per Befehl? {@code /damage ... by} nennt den Spieler als Angreifer, ohne dass er zugeschlagen hat.
     * Geschosse, TNT und Ähnliches sind dagegen echte Taten ihres Besitzers.
     */
    private boolean byCommand(DamageSource source, Player player) {
        int now = Bukkit.getCurrentTick();
        DamageType type = source.getDamageType();
        return commandedAt == now || type == DamageType.GENERIC_KILL || type == DamageType.GENERIC && source.getCausingEntity() == null
            || player != null && player.equals(source.getDirectEntity()) && strikes.getOrDefault(player.getUniqueId(), -1) != now;
    }

    /** Vor Vanilla, für alle Villager und auch ohne Schaden: Der Ruf leidet schon durch einen Schneeball. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Villager villager) {
            if (event.getDamageSource().getCausingEntity() instanceof Player player
                && !encounter(event.getDamageSource(), villager).counts()) {
                repute.keep(player, villager.getLocation());
            }
            if (event.getFinalDamage() > 0) {
                residents.of(villager).ifPresent(Resident::hurt);
            }
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onTrade(PlayerTradeEvent event) {
        if (event.getVillager() instanceof Villager villager && residents.real().actor(event.getPlayer()).isEmpty()) {
            repute.keep(event.getPlayer(), villager.getLocation());
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getFinalDamage() > 0 && event.getEntity() instanceof Villager villager
            && event.getDamageSource().getCausingEntity() instanceof Player player && villager.getHealth() > event.getFinalDamage()) {
            residents.of(villager).filter(Resident::alive).ifPresent(resident -> {
                if (encounter(event.getDamageSource(), villager).counts()) {
                    residents.real().actor(player).ifPresent(actor -> residents.chronicle().witnessed(
                        Incident.by(actor, Topic.SCHLAG, resident.mind().id()), Spots.point(villager.getLocation()),
                        resident.mind(), eyes(villager.getLocation(), SIGHT)));
                }
            });
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead instanceof Villager) {
            residents.of(dead).filter(resident -> resident.mind() != null)
                .ifPresent(resident -> died(resident, event.getDamageSource()));
        } else if (dead instanceof Enemy && dead.getKiller() instanceof Player player
            && residents.real().home(dead.getWorld())
            // Verbrennt der Angeschlagene in der Sonne, war es trotzdem seine Tat. Nur /damage zählt nicht
            && (event.getDamageSource().getCausingEntity() != player || !byCommand(event.getDamageSource(), player))) {
            List<Mind> eyes = eyes(dead.getLocation(), HELP);
            if (!eyes.isEmpty()) {
                residents.real().actor(player).ifPresent(actor -> residents.chronicle().witnessed(
                    Incident.by(actor, Topic.HILFE, eyes.getFirst().id()), Spots.point(dead.getLocation()), eyes.getFirst(),
                    eyes));
            }
        }
    }

    private void died(Resident resident, DamageSource source) {
        Villager villager = resident.villager();
        Mind mind = resident.mind();
        boolean tried = !encounter(source, villager).counts();
        repute.restore(villager);
        var snapshot = villager.createSnapshot();
        residents.bury(resident, snapshot == null ? null : snapshot.getAsString(), tried);
        if (tried) {
            // Beim Ausprobieren getötet: Niemand trauert
            if (lost.isEmpty()) {
                Bukkit.getScheduler().runTaskLater(plugin, this::report, 20);
            }
            lost.add(mind.name());
            return;
        }
        List<Mind> eyes = eyes(villager.getLocation(), SIGHT);
        Incident incident = source.getCausingEntity() instanceof Player player
            ? residents.real().actor(player).map(actor -> Incident.by(actor, Topic.TOETUNG, mind.id())).orElse(null) : null;
        residents.chronicle().witnessed(incident != null ? incident : Incident.of(Topic.TOD, mind.id()),
            Spots.point(villager.getLocation()), null, eyes);
    }

    /** Sagt nach /kill @e nur einmal Bescheid. */
    private void report() {
        if (lost.isEmpty()) {
            return;
        }
        String who = lost.size() == 1 ? lost.getFirst() + " wurde nur beim Ausprobieren getötet und fehlt jetzt."
            : lost.size() + " Bewohner wurden nur beim Ausprobieren getötet und fehlen jetzt.";
        lost.clear();
        Bukkit.broadcast(Component.text(who + " ", NamedTextColor.YELLOW).append(Component.text("[Zurückholen]", NamedTextColor.GREEN)
            .clickEvent(ClickEvent.runCommand("/bewohner holen"))), BewohnerCommand.PERMISSION);
    }

    private Encounter encounter(DamageSource source, Villager villager) {
        Player player = source.getCausingEntity() instanceof Player found ? found : null;
        Cause cause = byCommand(source, player) ? Cause.BEFEHL : player != null ? Cause.HANDELN : Cause.WELT;
        return residents.real().encounter(cause, player, villager.getWorld(),
            residents.of(villager).map(resident -> target(resident.handling())).orElse(Target.VANILLA),
            creatures.inEvent(villager) ? Claim.EREIGNIS : Claim.KEINER,
            cause == Cause.WELT && residents.real().onlyTrying(villager.getLocation()));
    }

    private static Target target(Handling handling) {
        return switch (handling) {
            case BEWOHNER -> Target.BEWOHNER;
            case VANILLA -> Target.VANILLA;
            case FREMD -> Target.FREMD;
        };
    }

    /** Wer es gesehen hat, der Nächste zuerst. */
    private List<Mind> eyes(Location spot, double radius) {
        return residents.living().stream().filter(resident -> {
            Villager villager = resident.villager();
            return villager.getWorld() == spot.getWorld() && !villager.isSleeping()
                && villager.getLocation().distance(spot) <= radius && villager.hasLineOfSight(spot.clone().add(0, 1, 0));
        }).sorted((a, b) -> Double.compare(a.villager().getLocation().distance(spot), b.villager().getLocation().distance(spot)))
            .map(Resident::mind).toList();
    }

    /** Bälle unter Bewohnern und mitten in ihrer Schlacht sind kein Angriff. Vanilla würde in Panik geraten. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onSnowball(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball ball) || !(event.getHitEntity() instanceof Villager villager)) {
            return;
        }
        Resident hit = residents.of(villager).filter(Resident::alive).orElse(null);
        boolean among = ball.getShooter() instanceof Villager;
        if (among || hit != null && ball.getShooter() instanceof Player && SnowballAct.plays(hit)) {
            event.setCancelled(true);
            ball.remove();
            if (hit != null) {
                SnowballAct.hit(hit);
            }
        }
    }
}
