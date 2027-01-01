package io.github.trytobeatthemaster.serverplugin.siedlung.leute;

import io.github.trytobeatthemaster.serverplugin.auftrag.Assignment;
import io.github.trytobeatthemaster.serverplugin.auftrag.Crew;
import io.github.trytobeatthemaster.serverplugin.auftrag.Performer;
import io.github.trytobeatthemaster.serverplugin.auftrag.Rank;
import io.github.trytobeatthemaster.serverplugin.auftrag.Refusal;
import io.github.trytobeatthemaster.serverplugin.auftrag.Report;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;
import io.github.trytobeatthemaster.serverplugin.auftrag.Spot;
import io.github.trytobeatthemaster.serverplugin.auftrag.Step;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.Residents;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Section;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.Works;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Bulletin;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Citizen;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Realm;
import io.github.trytobeatthemaster.serverplugin.siedlung.sammeln.Gathering;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.Location;

/**
 * Was Bürger tagsüber für ihren Ort tun, als Aufträge vom niedrigsten Rang. Schlaf, Gefahr, Gespräche und Ereignisse gehen vor, und
 * zwischen zwei Aufträgen haben alle Zeit für sich. Erteilt wird nur, was jemand sehen kann.
 */
final class Duties {

    private static final String CLIENT = "siedlung";
    private static final int CHORE_SECONDS = 9 * 60;
    private static final int BUILD_SECONDS = 25 * 60;
    /** Pause nach einem Gang für den Ort, in Ticks, und bis zu so viel länger */
    private static final int PAUSE = 100 * 20;
    /** Wer noch weit weg ist, wird bald wieder gefragt */
    private static final int CALL_AGAIN = 15 * 20;
    private static final int PAUSE_MORE = 160 * 20;
    /** So viele holen gemeinsam nach, was liegen geblieben ist */
    private static final int MATES = 2;
    private static final int CREW_PAUSE = 25 * 20;
    /** Wer nicht hinfand, versucht es erst einmal nicht wieder */
    private static final int AFTER_FAILURE = 5 * 60 * 20;

    private final Residents residents;
    private final Works works;
    private final Realm realm;
    private final Gathering gathering;
    /** Dann darf er wieder gefragt werden */
    private final Map<UUID, Long> free = new HashMap<>();
    private final Map<UUID, String> running = new HashMap<>();
    /** Wer gerade auf welcher Baustelle ist */
    private final Map<UUID, Integer> helping = new HashMap<>();
    private int turn;
    private int lastId;

    Duties(Residents residents, Works works, Realm realm, Gathering gathering) {
        this.gathering = gathering;
        this.residents = residents;
        this.works = works;
        this.realm = realm;
    }

    /**
     * Jede Sekunde ein Bürger je Ort.
     *
     * @param now     Server-Ticks
     * @param dayTime Tageszeit
     * @param depot   vor dem Lager, null wenn es noch keins gibt
     */
    void tick(Township town, long now, int dayTime, Location depot, int day) {
        List<Citizen> citizens = List.copyOf(town.settlement().citizens());
        if (citizens.isEmpty() || !Section.workTime(dayTime)) {
            return;
        }
        Citizen citizen = citizens.get(Math.floorMod(turn++, citizens.size()));
        UUID id = citizen.id();
        Resident resident = residents.of(id).filter(Resident::alive).orElse(null);
        if (resident == null || !resident.near() && !gathering.calls(town) || !resident.mind().adult() || running.containsKey(id)
            || now < free.getOrDefault(id, 0L) || Bulletin.sick(citizen, day)) {
            return;
        }
        Performer performer = residents.performer(resident);
        if (performer.sheet().busy()) {
            return;
        }
        int today = town.page().site;
        boolean crew = today > 0 && town.page().crew.contains(id);
        int site = crew ? today : !resident.near() ? 0 : leftover(works.sites(town.town()), today, helping.values());
        boolean builds = site > 0;
        List<Step> steps = builds ? build(town, resident, site) : chore(town, resident, citizen, depot, now, day);
        if (steps.isEmpty()) {
            // Er hat gerade nichts zu tun, was man sehen könnte, zum Beispiel weil sein Arbeitsplatz noch nicht steht
            free.put(id, now + (resident.near() ? PAUSE : CALL_AGAIN));
            return;
        }
        if (builds) {
            helping.put(id, site);
        }
        order(performer, id, builds, steps, now);
    }

    /**
     * Was in der Welt noch fehlt, obwohl es längst fertig sein müsste, etwa weil lange niemand da war. Solange ein Spieler daneben steht,
     * entsteht es nur aus Händen, also packt an, wer Zeit hat.
     *
     * @param today daran baut heute die Mannschaft, 0 an nichts. Aushelfen muss dort nur einer, und nur wenn von ihr keiner da ist
     * @param taken Baustellen, zu denen schon jemand unterwegs ist, je Helfer eine
     * @return Nummer des Baus, 0 wenn nichts liegen geblieben ist
     */
    static int leftover(List<Works.Site> sites, int today, Collection<Integer> taken) {
        return sites.stream().filter(site -> site.state() == Works.State.BAUT
            && Collections.frequency(taken, site.building()) < (site.building() == today ? 1 : MATES)).mapToInt(Works.Site::building).findFirst().orElse(0);
    }

    private void order(Performer performer, UUID id, boolean builds, List<Step> steps, long now) {
        String order = CLIENT + ++lastId;
        running.put(id, order);
        long pause = builds ? CREW_PAUSE : PAUSE + (long) (PAUSE_MORE * Dice.roll(id, "pause", now));
        Refusal refusal = performer.accept(new Assignment(order, CLIENT, builds ? "hilft auf der Baustelle" : "arbeitet für den Ort",
            Rank.EVERYDAY, "", false, builds ? BUILD_SECONDS : CHORE_SECONDS, steps), new Crew(), report -> {
                if (report.last() && running.remove(id, order)) {
                    gathering.release(id);
                    helping.remove(id);
                    free.put(id, Bukkit.getCurrentTick() + (report.kind() == Report.Kind.DONE ? pause : AFTER_FAILURE));
                }
            });
        if (refusal != null) {
            gathering.release(id);
            running.remove(id, order);
            helping.remove(id);
            free.put(id, now + pause);
        }
    }

    private List<Step> build(Township town, Resident resident, int site) {
        boolean hands = residents.performer(resident).sheet().skills().contains(Skill.BUILD);
        Location place = place(town, site);
        // Wege kennt die Rechnung nicht, wer wirklich baut, findet trotzdem hin
        return place == null && !hands ? List.of()
            : Chore.building(town.town().site(site), place == null ? null : spot(place), hands, BUILD_SECONDS);
    }

    private List<Step> chore(Township town, Resident resident, Citizen citizen, Location depot, long now, int day) {
        if (depot == null) {
            return List.of();
        }
        Integer workplace = Bulletin.workplace(citizen);
        Chore chore;
        Location fallback = null;
        if (!resident.near()) {
            chore = Chore.of(Dice.roll(citizen.id(), "ware", now) < 0.5 ? "holz" : "stein");
        } else if (citizen.job() == null || workplace == null) {
            // Nicht alle ohne feste Aufgabe holen dasselbe
            List<String> goods = Stream.concat(Stream.of("holz", "stein"), Bulletin.needs(realm, town.id()).stream()
                .filter(need -> need.missing() > 0).map(need -> need.good().name().toLowerCase(Locale.ROOT))).distinct()
                .filter(good -> Chore.of(good) != null).toList();
            chore = Chore.of(goods.get((int) (goods.size() * Dice.roll(citizen.id(), "ware", now))));
        } else {
            chore = Chore.of(citizen.job());
            fallback = works.rooms(town.town(), workplace).flatMap(rooms -> rooms.workplaces().stream().findFirst())
                .or(() -> Optional.ofNullable(place(town, workplace))).orElse(null);
            if (fallback == null && !chore.gathers()) {
                return List.of();
            }
        }
        if (chore == null) {
            return List.of();
        }
        Location place = gathering.choose(town, resident, chore.good(), fallback, now, day);
        return place == null ? List.of() : chore.steps(spot(place), spot(depot));
    }

    private Location place(Township town, int building) {
        return realm.goals(town.id()).stream().filter(goal -> goal.number() == building).findFirst().map(town::at).orElse(null);
    }

    static Spot spot(Location place) {
        return new Spot(place.getWorld().getName(), place.getX(), place.getY(), place.getZ());
    }

    /** Arbeitet gerade für den Ort. */
    boolean works(UUID citizen) {
        return running.containsKey(citizen);
    }
}
