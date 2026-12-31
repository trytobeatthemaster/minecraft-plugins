package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;

/** Trägt Plätzchen von Nachbar zu Nachbar. Jeder kostet sofort. */
final class TreatsAct implements Body.Act {

    private static final int GUESTS = 3;
    private static final double REACH = 20;
    private static final int TASTE_TICKS = 60;

    private final Resident resident;
    private final Choice choice;
    private final Scene scene;
    private final Stagehand hand;
    private final List<Resident> guests;
    private Tasting tasting;
    private int served;

    TreatsAct(Resident resident, Choice choice, Scene scene) {
        this.resident = resident;
        this.choice = choice;
        this.scene = scene;
        hand = resident.hand();
        Location here = resident.villager().getLocation();
        guests = new ArrayList<>(scene.company().idle(resident, REACH).stream()
            .sorted(Comparator.comparingDouble(other -> other.villager().getLocation().distanceSquared(here)))
            .limit(GUESTS).toList());
    }

    @Override
    public Body.Status tick() {
        hand.hold(Material.COOKIE);
        if (tasting != null) {
            if (tasting.running()) {
                return Body.Status.RUNNING;
            }
            tasting = null;
            guests.removeFirst();
        }
        if (guests.isEmpty()) {
            return served > 0 ? Body.Status.DONE : Body.Status.failed(Reason.TARGET_GONE);
        }
        Resident guest = guests.getFirst();
        if (!guest.villager().isValid() || guest.villager().getWorld() != resident.villager().getWorld()) {
            guests.removeFirst();
            return Body.Status.RUNNING;
        }
        hand.lookAt(guest.villager());
        Body.Status way = hand.approach(guest.villager().getLocation(), 2.2, Stagehand.STROLL);
        if (way == null) {
            Tasting next = new Tasting(guest);
            if (scene.company().take(guest, Priority.TREFFEN, next, reason -> next.over = true)) {
                tasting = next;
                if (served++ == 0) {
                    scene.voice().line(resident.mind(), choice.deed()).ifPresent(line -> hand.say(resident.mind().name(), line));
                }
            } else {
                guests.removeFirst();
            }
        } else if (way.finished()) {
            guests.removeFirst();
        }
        return Body.Status.RUNNING;
    }

    /** Was der Beschenkte tut. */
    private final class Tasting implements Body.Act {

        private final Resident guest;
        private final int since = Bukkit.getCurrentTick();
        private boolean bitten;
        private boolean over;

        Tasting(Resident guest) {
            this.guest = guest;
        }

        boolean running() {
            return !over;
        }

        @Override
        public Body.Status tick() {
            int age = Bukkit.getCurrentTick() - since;
            guest.hand().stand();
            guest.hand().lookAt(resident.villager());
            if (age > TASTE_TICKS / 3) {
                guest.hand().hold(Material.COOKIE);
                guest.hand().pose(Pose.NICKEN);
                if (!bitten) {
                    bitten = true;
                    guest.hand().sound(Sound.ENTITY_GENERIC_EAT, 0.4f, 1);
                    guest.hand().particles(Particle.ITEM, 5);
                    guest.hand().particles(Particle.HEART, 2, guest.villager().getEyeLocation().add(0, 0.5, 0));
                }
            }
            return age >= TASTE_TICKS ? Body.Status.DONE : Body.Status.RUNNING;
        }
    }
}
