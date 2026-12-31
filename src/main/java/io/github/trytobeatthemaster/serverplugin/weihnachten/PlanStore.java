package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.ToIntFunction;
import org.bukkit.entity.Player;

/** Baupläne für alle, auch ohne Admin-Recht. Was sie kosten, entscheidet der Laden. */
public final class PlanStore {

    /** Heißt wie der echte Markt mit den Verkäufern, den nur Admins aufstellen, ist aber nur eine Kulisse. */
    public static final String MARKET = "weihnachtsmarkt";

    /** width und depth sind die Grundfläche, blocks zählt alles über dem Boden. */
    public record Offer(String id, String title, int width, int depth, int height, int blocks, int goldBlocks) {

        public static Offer of(Design design) {
            // Jede Ausführung ist etwas anders groß, als Muster dient immer dieselbe
            Plan plan = design.plan(new Random(1));
            var blocks = plan.blocks();
            return new Offer(design.id(), design.title(), span(blocks.keySet(), Plan.Pos::x), span(blocks.keySet(), Plan.Pos::z),
                blocks.keySet().stream().mapToInt(Plan.Pos::y).max().orElse(0),
                (int) blocks.entrySet().stream().filter(entry -> entry.getKey().y() > 0 && !entry.getValue().equals(Plan.AIR)).count(),
                (int) blocks.values().stream().filter("gold_block"::equals).count());
        }

        private static int span(Set<Plan.Pos> spots, ToIntFunction<Plan.Pos> axis) {
            var range = spots.stream().mapToInt(axis).summaryStatistics();
            return range.getMax() - range.getMin() + 1;
        }
    }

    private final ChristmasModule module;
    private final BuildingMarker marker;
    /** Alle Pläne zu zeichnen dauert zu lange für den Haupt-Thread. */
    private final CompletableFuture<List<Offer>> offers =
        CompletableFuture.supplyAsync(() -> Designs.ALL.stream().map(Offer::of).toList());

    PlanStore(ChristmasModule module, BuildingMarker marker) {
        this.module = module;
        this.marker = marker;
    }

    /** Alle eingebauten Strukturen, null in den ersten Sekunden nach dem Start. Eigene fehlen, weil Bautrupps sie nicht bauen können. */
    public List<Offer> offers() {
        return offers.getNow(null);
    }

    /** Bezahlte Pläne, die noch niemand verbaut hat. */
    public List<UUID> unused(Player buyer, String id) {
        return module.plans().of(buyer.getUniqueId()).stream()
            .filter(permit -> permit.building().equals(id) && module.isUnused(permit.serial())).map(BoughtPlans.Permit::serial).toList();
    }

    /** Merkt sich den Kauf und gibt den Plan. false: Das ließ sich nicht speichern. */
    public boolean sell(Player buyer, String id) {
        BoughtPlans.Permit permit = module.plans().add(id, buyer.getUniqueId());
        if (permit == null) {
            return false;
        }
        give(buyer, permit.serial());
        return true;
    }

    /** Auch für verlorene Pläne: Gebaut wird je Nummer trotzdem nur einmal. false: Das Inventar ist voll. */
    public boolean give(Player player, UUID serial) {
        return marker.give(player, module.plans().get(serial));
    }

    public boolean carries(Player player, UUID serial) {
        return marker.carries(player, serial);
    }
}
