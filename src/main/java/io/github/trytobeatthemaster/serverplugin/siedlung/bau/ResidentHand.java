package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Hand;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Route;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import java.util.Collection;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Villager;

/** Ein Bewohner, der auf einer Baustelle anpackt. Bewegt wird er wie immer nur über seinen {@link Stagehand}. */
final class ResidentHand implements Hand {

    private static final double THERE = 0.9;
    private static final double HOP = 0.32;

    private final Yard yard;
    private final Stagehand stagehand;
    private final Route route;
    private Location goal;
    private Location facing;
    private Material carried;
    private int seenAt = Bukkit.getCurrentTick();

    ResidentHand(Yard yard, Stagehand stagehand) {
        this.yard = yard;
        this.stagehand = stagehand;
        route = new Route(stagehand);
    }

    Yard yard() {
        return yard;
    }

    /** In jedem Takt, in dem er wirklich arbeitet. Bei Nacht, Gefahr oder im Gespräch bleibt das aus. */
    void step() {
        seenAt = Bukkit.getCurrentTick();
        stagehand.hold(carried);
        if (goal == null) {
            stagehand.stand();
            return;
        }
        if (route.walk(goal, THERE, Stagehand.STROLL) != Stagehand.Walk.RUNNING) {
            // Kommt er nicht hin, wirft er eben von hier
            goal = null;
            stagehand.stand();
        }
    }

    boolean isMissing(int ticks) {
        return Bukkit.getCurrentTick() - seenAt > ticks;
    }

    void letGo() {
        carried = null;
        stagehand.hold(null);
        stagehand.look(null);
    }

    /** Wo er steht oder hinwill. */
    double aimX() {
        return goal == null ? x() : goal.getX() - yard.at(0, 0, 0, 0).getX();
    }

    double aimZ() {
        return goal == null ? z() : goal.getZ() - yard.at(0, 0, 0, 0).getZ();
    }

    private Villager villager() {
        return stagehand.villager();
    }

    @Override
    public double x() {
        return villager().getX() - yard.at(0, 0, 0, 0).getX();
    }

    @Override
    public double z() {
        return villager().getZ() - yard.at(0, 0, 0, 0).getZ();
    }

    /** Den Weg findet er selbst, es zählt nur das Ende. */
    @Override
    public void walk(Collection<Pos> way) {
        Pos last = way.stream().reduce((first, second) -> second).orElse(null);
        goal = last == null ? null : yard.at(last.x(), last.y(), last.z(), 0);
        route.restart();
    }

    @Override
    public boolean isWalking() {
        return goal != null;
    }

    @Override
    public void stroll() {
        // Er geht von selbst, siehe step()
    }

    @Override
    public boolean glide(double toX, double toZ, double speed, double ground) {
        throw new UnsupportedOperationException("Bewohner gehen zu Fuß");
    }

    @Override
    public void lookAt(double toX, double toZ) {
        facing = yard.at(toX, 1.5, toZ, 0);
        stagehand.look(() -> facing);
    }

    @Override
    public void hop() {
        Villager villager = villager();
        if (villager.isOnGround()) {
            villager.setVelocity(villager.getVelocity().setY(HOP));
        }
    }

    @Override
    public Location head() {
        return villager().getEyeLocation();
    }

    @Override
    public void carry(Material item) {
        carried = item;
    }

    @Override
    public LivingEntity body() {
        return villager();
    }

    @Override
    public boolean isGone() {
        return !villager().isValid();
    }
}
