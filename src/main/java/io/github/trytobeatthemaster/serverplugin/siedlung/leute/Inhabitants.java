package io.github.trytobeatthemaster.serverplugin.siedlung.leute;

import io.github.trytobeatthemaster.serverplugin.bewohner.Labour;
import io.github.trytobeatthemaster.serverplugin.bewohner.Residents;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.Works;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Realm;
import io.github.trytobeatthemaster.serverplugin.siedlung.sammeln.Gathering;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Villager;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.VillagerCareerChangeEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;

/** Alles Sichtbare an den Bürgern: ankommen, arbeiten, Berufe. Gilt nur, solange die Bewohner angeschaltet sind. */
public final class Inhabitants implements Listener {

    /** Sammeln und Bringen, für {@code BewohnerModule.setLabour}. */
    public static Labour labour(Gathering gathering) {
        return CarryAct.labour(gathering);
    }

    private final Gathering gathering;

    private final Residents residents;
    private final Works works;
    private final Realm realm;
    private final Arrivals arrivals;
    private final Beds beds;
    private final Map<String, Duties> duties = new HashMap<>();
    /** Orte, wie sie gerade sind */
    private final Map<String, Township> towns;

    public Inhabitants(Residents residents, Works works, Realm realm, Map<String, Township> towns, NamespacedKey boatKey, Logger logger,
                       Gathering gathering) {
        this.gathering = gathering;
        this.residents = residents;
        this.works = works;
        this.realm = realm;
        this.towns = towns;
        arrivals = new Arrivals(residents, works, realm, boatKey, logger);
        beds = new Beds(residents, works);
        residents.setOwnTown((citizen, place) -> towns.values().stream()
            .anyMatch(town -> town.settlement().citizen(citizen).isPresent() && town.owns(place)));
    }

    /**
     * Jede Sekunde.
     *
     * @param depot vor dem Lager, null wenn dort nichts geladen ist
     * @return es hat sich etwas geändert, das auf die Platte gehört
     */
    public boolean tick(Township town, long now, int dayTime, Location depot) {
        boolean changed = arrivals.tick(town, dayTime);
        beds.tick(town);
        duties.computeIfAbsent(town.id(), id -> new Duties(residents, works, realm, gathering)).tick(town, now, dayTime, depot,
            realm.state().lastDay());
        return changed;
    }

    /** Nach jedem Rat und beim Start: Alle nennen sich nach ihrer Aufgabe. */
    public void rename(Township town) {
        town.settlement().citizens().forEach(citizen -> {
            Mind mind = residents.minds().get(citizen.id());
            if (mind != null) {
                Callings.name(citizen, mind);
            }
        });
    }

    /** Wer noch keinen Villager hat, also unterwegs ist. */
    public List<String> travelling(Township town) {
        return town.settlement().citizens().stream().filter(citizen -> !town.page().bodies.containsKey(citizen.id()))
            .map(citizen -> residents.minds().get(citizen.id())).filter(mind -> mind != null).map(Mind::name).toList();
    }

    public void close() {
        arrivals.close();
        residents.setOwnTown((citizen, place) -> false);
    }

    // ------------------------------------------------------------ Ereignisse

    /** Kinder kommen aus der Rechnung, sonst wüchse der Ort an ihr vorbei. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onBreed(EntityBreedEvent event) {
        if (event.getEntity() instanceof Villager && (citizen(event.getMother()) || citizen(event.getFather()))) {
            event.setCancelled(true);
        }
    }

    private boolean citizen(Entity entity) {
        return residents.minds().isCitizen(residents.mark(entity));
    }

    /** Berufe vergibt der Ort. Sonst zöge sich jemand nach der nächsten Werkbank an und behielte das, wenn er eine Aufgabe bekommt. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onCareer(VillagerCareerChangeEvent event) {
        if (event.getReason() == VillagerCareerChangeEvent.ChangeReason.EMPLOYED && citizen(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** Wird ein Bürger zum Zombie, bleibt er dieselbe Person und kann geheilt werden. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onTransform(EntityTransformEvent event) {
        UUID id = residents.mark(event.getEntity());
        if (!residents.minds().isCitizen(id)) {
            return;
        }
        for (Entity entity : event.getTransformedEntities()) {
            if (entity instanceof ZombieVillager zombie) {
                zombie.setRemoveWhenFarAway(false);
                towns.values().stream().filter(town -> town.settlement().citizen(id).isPresent())
                    .forEach(town -> arrivals.turned(town, id));
            }
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        if (event.getEntity() instanceof Villager villager) {
            gathering.release(residents.mark(villager));
        }
        if (event.getEntity() instanceof ZombieVillager && citizen(event.getEntity())) {
            residents.lost(residents.mark(event.getEntity()));
        }
    }

    /** Das Boot der Ankommenden gehört dem Fährmann. */
    @EventHandler(ignoreCancelled = true)
    public void onEnter(VehicleEnterEvent event) {
        if (arrivals.isBoat(event.getVehicle())) {
            event.setCancelled(true);
        }
    }
}
