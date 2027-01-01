package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Bleibt stehen und schaut, wer mit ihm redet. Mehrere dürfen zugleich. */
final class TalkAct implements Body.Act {

    static final int PATIENCE = 90 * 20;
    static final double REACH = 8;

    private final Resident resident;
    private final Map<UUID, Integer> partners = new LinkedHashMap<>();
    private UUID last;
    private boolean pondering;

    TalkAct(Resident resident) {
        this.resident = resident;
    }

    void with(Player player) {
        partners.put(player.getUniqueId(), Bukkit.getCurrentTick() + PATIENCE);
        last = player.getUniqueId();
    }

    void leave(Player player) {
        partners.remove(player.getUniqueId());
    }

    /** Er denkt nach und schaut dabei in die Luft. */
    void ponder(boolean pondering) {
        this.pondering = pondering;
    }

    boolean empty() {
        return partners.isEmpty();
    }

    boolean includes(Player player) {
        return partners.containsKey(player.getUniqueId());
    }

    @Override
    public Body.Status tick() {
        int now = Bukkit.getCurrentTick();
        partners.entrySet().removeIf(entry -> {
            Player player = Bukkit.getPlayer(entry.getKey());
            return now >= entry.getValue() || player == null || player.isDead() || Kit.distance(resident, player) > REACH;
        });
        if (partners.isEmpty()) {
            return Body.Status.DONE;
        }
        Player player = Bukkit.getPlayer(partners.containsKey(last) ? last : partners.keySet().iterator().next());
        resident.hand().stand();
        resident.hand().pose(pondering ? Pose.HOCH : Pose.NICKEN);
        resident.hand().lookAt(player);
        return Body.Status.RUNNING;
    }
}
