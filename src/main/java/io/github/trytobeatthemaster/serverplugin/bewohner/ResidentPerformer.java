package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.auftrag.Assignment;
import io.github.trytobeatthemaster.serverplugin.auftrag.Crew;
import io.github.trytobeatthemaster.serverplugin.auftrag.Performer;
import io.github.trytobeatthemaster.serverplugin.auftrag.Rank;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.auftrag.Refusal;
import io.github.trytobeatthemaster.serverplugin.auftrag.Report;
import io.github.trytobeatthemaster.serverplugin.auftrag.Sheet;
import io.github.trytobeatthemaster.serverplugin.auftrag.Spot;
import io.github.trytobeatthemaster.serverplugin.auftrag.Target;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Objections;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Portrait;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;

/** Ein Bewohner aus Sicht der Auftraggeber. */
record ResidentPerformer(Residents residents, Resident resident) implements Performer {

    @Override
    public Sheet sheet() {
        return sheet(true);
    }

    @Override
    public Sheet brief() {
        return sheet(false);
    }

    private Sheet sheet(boolean notes) {
        Mind mind = resident.mind();
        Location at = resident.villager().getLocation();
        String title = mind.title();
        String role = title.length() > mind.name().length() ? title.substring(mind.name().length() + 2) : "Dorfbewohner";
        Assignment order = resident.agenda.current();
        return new Sheet(mind.key(), resident.villager().getUniqueId(), Portrait.plain(mind.name()), role,
            mind.mood(residents.clock().time()).title(), doing(order), new Spot(at.getWorld().getName(), at.x(), at.y(), at.z()),
            residents.skills(), notes ? Portrait.of(mind, residents.clock().time(), residents::nameOf, residents::describe) : List.of(),
            resident.villager().isSleeping() || residents.inEvent(resident) || order != null && order.rank() != Rank.EVERYDAY);
    }

    private String doing(Assignment order) {
        Choice choice = resident.will().current();
        String busy = order != null ? "im Auftrag: " + order.purpose() : resident.homeward ? "ist auf dem Rückweg ins Dorf"
            : resident.priority().above(Priority.TREFFEN) ? resident.priority().title()
            : choice != null ? choice.deed().title() : "ist im Dorf unterwegs";
        Reason hold = order != null && residents.frozen(order) ? Reason.WORLD_PAUSED
            : order != null && resident.offDuty ? Reason.ASLEEP : residents.hold(resident);
        return hold == null ? busy : order == null ? hold.text() : hold.text() + ", danach " + busy;
    }

    @Override
    public Refusal say(String text, Target.Being to, Rank rank) {
        return say(text, to, rank, false);
    }

    @Override
    public Refusal rehearse(String text) {
        return say(text, null, Rank.EVENT, true);
    }

    private Refusal say(String text, Target.Being to, Rank rank, boolean probe) {
        if (resident.villager().isSleeping()) {
            return new Refusal(Reason.ASLEEP);
        }
        Player listener = to == null ? null : Bukkit.getPlayer(to.id());
        if (to != null && (listener == null || listener.getWorld() != resident.villager().getWorld())) {
            return new Refusal(Reason.TARGET_GONE);
        }
        return residents.hearing().speak(resident, text, listener, rank, probe) ? null
            : new Refusal(Reason.REFUSES, "hat gerade niemanden in der Nähe, der zuhört");
    }

    @Override
    public Refusal check(Assignment assignment) {
        Refusal objection = objection(assignment);
        return objection != null ? objection : resident.agenda.check(assignment, residents.skills());
    }

    private Refusal objection(Assignment assignment) {
        if (!resident.alive()) {
            return new Refusal(Reason.LOST);
        }
        Villager villager = resident.villager();
        if (residents.inEvent(resident)) {
            return new Refusal(Reason.BUSY, "macht gerade bei einem Ereignis im Dorf mit");
        }
        if (villager.isSleeping() && assignment.rank() != Rank.URGENT) {
            return new Refusal(Reason.ASLEEP, "schläft. Morgens gern, oder nimm jemanden, der wach ist");
        }
        String objection = Objections.to(resident.body.request(assignment), resident.mind(), residents.clock().time(),
            residents::nameOf).orElse(null);
        return objection == null ? null : new Refusal(Reason.REFUSES, objection);
    }

    @Override
    public Refusal accept(Assignment wanted, Crew crew, Consumer<Report> reports) {
        Assignment assignment = wanted.within(Objections.LONGEST);
        Refusal objection = objection(assignment);
        if (objection != null) {
            if (objection.reason() == Reason.REFUSES) {
                resident.villager().shakeHead();
                resident.hand().sound(Sound.ENTITY_VILLAGER_NO, 0.5f, 1);
            }
            return objection;
        }
        Refusal refusal = resident.agenda.accept(assignment, residents.skills(), crew, report -> {
            reports.accept(report);
            if (report.last()) {
                residents.released(resident, report);
            }
        });
        if (refusal == null) {
            resident.homeward = false;
            resident.hand().sound(Sound.ENTITY_VILLAGER_YES, 0.5f, 1);
        }
        return refusal;
    }

    @Override
    public void addressed(UUID player) {
        if (resident.agenda != null) {
            resident.companion = player;
            resident.agenda.addressed();
        }
    }

    @Override
    public void cancel(String assignment, Reason reason) {
        if (resident.agenda != null) {
            resident.agenda.cancel(assignment, reason);
            resident.releaseIdle();
        }
    }
}
