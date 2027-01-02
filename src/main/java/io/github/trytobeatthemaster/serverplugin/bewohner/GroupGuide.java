package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.auftrag.Performer;
import io.github.trytobeatthemaster.serverplugin.auftrag.Spot;
import io.github.trytobeatthemaster.serverplugin.bewohner.leitung.Leads;
import io.github.trytobeatthemaster.serverplugin.bewohner.leitung.Outlook;
import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Masks;
import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Muse;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Section;
import io.github.trytobeatthemaster.serverplugin.ki.AiLeader;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/** Spielanschluss der Leitung, nur im Haupt-Thread. */
final class GroupGuide implements Leads.Game, Listener {
    private final BewohnerModule module;
    final Leads leads;
    Muse muse;

    GroupGuide(BewohnerModule module, AiLeader model) {
        this.module = module;
        leads = new Leads(this, model, () -> System.nanoTime() / 1_000_000, module.plugin().getLogger()::info);
        model.onChange(() -> leads.cancel(null));
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        leads.quit(event.getPlayer().getUniqueId());
    }

    @Override
    public Masks masks(UUID player) {
        return muse.masks(null, Bukkit.getPlayer(player));
    }

    @Override
    public Outlook look(UUID player, Masks masks) {
        Location here = Bukkit.getPlayer(player).getLocation();
        World world = here.getWorld();
        Residents residents = module.residents();
        List<Resident> near = residents.living().stream().filter(r -> r.mind().adult() && r.villager().isAdult()
            && r.villager().getWorld() == world && r.villager().getLocation().distanceSquared(here) <= 64 * 64)
            .sorted(Comparator.comparingDouble(r -> r.villager().getLocation().distanceSquared(here))).limit(16).toList();
        Map<String, Spot> places = module.desk().places();
        if (!near.isEmpty()) {
            points(places, here, near.getFirst().villager());
        }
        int site = 0;
        for (Location gate : residents.labour().sites()) {
            if (gate.getWorld() == world) {
                places.put("baustelle_" + ++site, spot(gate));
            }
        }
        String weather = world.isThundering() ? "Gewitter" : !world.hasStorm() ? "klar" : Senses.cold(here) ? "Schnee" : "Regen";
        return Outlook.capture(spot(here), Section.at((int) world.getTime()).title() + ", " + weather, Senses.enemyAt(here),
            near.stream().map(r -> new ResidentPerformer(residents, r).brief()).toList(), places, masks);
    }

    private static void points(Map<String, Spot> places, Location here, Villager scout) {
        for (int i = 0; i < Outlook.DIRECTIONS.size(); i++) {
            double angle = i * Math.PI / 4;
            for (int radius : List.of(24, 16, 8)) {
                Location ground = Stage.ground(here, here.x() + radius * Math.sin(angle), here.z() - radius * Math.cos(angle), 5);
                if (ground != null) {
                    var path = scout.getPathfinder().findPath(ground);
                    if (path != null && path.canReachFinalPoint()) {
                        places.put("punkt_" + Outlook.DIRECTIONS.get(i).toLowerCase(Locale.ROOT) + "_" + radius, spot(ground));
                        break;
                    }
                }
            }
        }
    }

    private static Spot spot(Location at) {
        return new Spot(at.getWorld().getName(), at.x(), at.y(), at.z());
    }

    @Override
    public Performer find(String id) {
        return module.desk().find(id);
    }

    @Override
    public boolean item(String name) {
        Material item = Material.matchMaterial(name);
        return item != null && item.isItem() && !item.isAir();
    }

    @Override
    public void tell(UUID player, String sentence) {
        Player who = Bukkit.getPlayer(player);
        if (who != null) {
            who.sendMessage(Component.text(sentence));
        }
    }
}
