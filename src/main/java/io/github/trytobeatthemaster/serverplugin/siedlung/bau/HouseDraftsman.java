package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Backup;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Commission;
import io.github.trytobeatthemaster.serverplugin.hausbau.Den;
import io.github.trytobeatthemaster.serverplugin.hausbau.Extension;
import io.github.trytobeatthemaster.serverplugin.hausbau.House;
import io.github.trytobeatthemaster.serverplugin.hausbau.Purpose;
import io.github.trytobeatthemaster.serverplugin.hausbau.Site;
import io.github.trytobeatthemaster.serverplugin.hausbau.Street;
import io.github.trytobeatthemaster.serverplugin.hausbau.Style;
import io.github.trytobeatthemaster.serverplugin.hausbau.Terrain;
import io.github.trytobeatthemaster.serverplugin.siedlung.Draftsman;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Work;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Zeichnet alles, was wie ein Haus aussieht, mit dem Hausgenerator. Der kennt fünf Ausbaustufen, von denen auf kleinen Plätzen kaum
 * eine etwas ändert. Hier werden daraus die Stufen des Regelwerks, und jede sieht man.
 */
public final class HouseDraftsman implements Draftsman {

    private static final long NEXT_DRAFT = 0x9e3779b97f4a7c15L;
    /** So viele Entwürfe werden beim ersten Mal verglichen. */
    private static final int DRAFTS = 12;
    /** Ein Haus, das wachsen kann, ist mehr wert als eines, das sich gut von den Nachbarn abhebt. */
    private static final double GROWTH = 12;

    /** Darunter ist kein Dach. */
    private static final int EAVES = 4;

    private final Catalog catalog;

    public HouseDraftsman(Catalog catalog) {
        this.catalog = catalog;
    }

    /**
     * Wie ein Haus auf einer Stufe des Regelwerks aussieht.
     *
     * @param stage   Stufe des Hausgenerators
     * @param festive geschmückt und neu gedeckt
     * @param stone   die Schauseite in Stein
     */
    record Variant(int stage, boolean festive, boolean stone) {
    }

    @Override
    public boolean draws(String work) {
        return purpose(work, "").isPresent();
    }

    private Optional<Purpose> purpose(String work, String look) {
        Optional<Purpose> wished = Purpose.byId(look);
        return catalog.find(work).flatMap(found -> Purpose.byId(found.portrait().look())).map(usual -> wished.orElse(usual));
    }

    @Override
    public Optional<BuildPlan> draw(Order order, Backup before) {
        return draw(order, Terrain.site(before, new Tract(order.parcel()))).map(Drawn::drawing);
    }

    Optional<Drawn> draw(Order order, Site site) {
        Commission first = commission(order, site, order.seed()).orElse(null);
        House house = first == null ? null : House.plan(first).orElse(null);
        if (house == null) {
            return Optional.empty();
        }
        Work work = catalog.find(order.work()).orElseThrow();
        List<Variant> ladder = ladder(house, work);
        Variant variant = ladder.get(Math.clamp(order.stage(), 1, ladder.size()) - 1);
        House built = House.plan(first.at(variant.stage).festive(variant.festive)).orElseThrow();
        Drawing drawing = Drawing.of(built.plan());
        if (variant.stone) {
            String wall = built.front().wall();
            String stone = stone(wall);
            Set<Pos> garden = built.gardenColumns();
            drawing = drawing.changed((pos, state) -> state.equals(wall) && !isGarden(garden, pos) ? stone : state, Map.of(), "", 0);
        }
        if (variant.festive) {
            drawing = retiled(drawing, built);
        }
        if (order.ruin()) {
            drawing = Ruin.of(drawing, order.seed());
        }
        return Optional.of(order.ruin() ? new Drawn(drawing, Furnishing.NONE, built.front())
            : new Drawn(drawing, furnishing(built), built.front(), built.den().orElse(null), built.gardenColumns()));
    }

    /** Was über dem Garten hängt, gehört zum Haus. */
    static boolean isGarden(Collection<Pos> columns, Pos pos) {
        return pos.y() < EAVES && columns.contains(Rework.column(pos));
    }

    boolean wantsDen(Order order, Site site) {
        Commission plain = commission(order, site, order.seed()).orElse(null);
        // Passt keiner hinein, bleibt das Glück für ein anderes Haus übrig
        return plain != null && Den.fallsTo(plain) && House.plan(plain.den(true).at(Commission.STAGES)).flatMap(House::den).isPresent();
    }

    /** Neue Ziegel. Unter dem Dach bleibt alles, wie es ist. */
    private static Drawing retiled(Drawing drawing, House house) {
        List<String> old = List.of(house.front().roof().split("\\+"));
        String tiles = old.contains("deepslate_tile") ? "dark_oak" : "deepslate_tile";
        return drawing.changed((pos, state) -> {
            if (pos.y() < EAVES) {
                return state;
            }
            for (String roof : old) {
                if (state.startsWith(roof + "_stairs") || state.startsWith(roof + "_slab")) {
                    return tiles + state.substring(roof.length());
                }
            }
            return state;
        }, Map.of(), "", 0);
    }

    private static Furnishing furnishing(House house) {
        return new Furnishing(house.doors().getFirst(), house.beds(), house.workplaces(), house.stores());
    }

    private static String stone(String wall) {
        return wall.contains("stone") || wall.contains("andesite") || wall.contains("diorite") ? "bricks" : "stone_bricks";
    }

    private Optional<Commission> commission(Order order, Site site, long seed) {
        return purpose(order.work(), order.look()).map(purpose -> {
            // Rathaus und Wirtshaus dürfen stattlicher sein als ein Fischerhaus
            boolean grand = purpose == Purpose.RATHAUS || purpose == Purpose.GASTHAUS || purpose == Purpose.KAPELLE;
            int wealth = (grand ? 2 : 1) + (int) Math.floorMod(seed >>> 20, 3L);
            Style style = order.town().style();
            return new Commission(site, purpose, style, wealth, 1, seed).garden(order.parcel().garden()).den(order.den());
        });
    }

    /**
     * Sucht beim ersten Mal unter mehreren Entwürfen den aus, der wachsen kann und den Nachbarn nicht gleicht. Der gewählte Seed gehört
     * danach in jeden Auftrag für diesen Bau.
     *
     * @param neighbours das nächste zuerst, schon auf die Höhe dieses Bauplatzes umgerechnet
     */
    long choose(Order order, Site site, List<Street.Front> neighbours) {
        int stages = catalog.find(order.work()).orElseThrow().stages().size();
        long best = order.seed();
        double most = -1;
        for (int draft = 0; draft < DRAFTS; draft++) {
            long seed = order.seed() + draft * NEXT_DRAFT;
            House house = commission(order, site, seed).flatMap(House::plan).orElse(null);
            if (house != null) {
                double score = GROWTH * Math.min(stages, chain(house).size()) + Street.score(house.front(), neighbours);
                if (score > most) {
                    most = score;
                    best = seed;
                }
            }
        }
        return best;
    }

    /** Stufen des Generators, in denen sich auf diesem Platz wirklich etwas ändert. */
    private static List<Integer> chain(House first) {
        List<Integer> stages = new ArrayList<>(List.of(first.order().stage()));
        for (Optional<Extension> next = first.next(); next.isPresent(); next = next.get().after().next()) {
            stages.add(next.get().after().order().stage());
        }
        return stages;
    }

    /** Eine Stufe je Stufe des Regelwerks. Reicht der Platz nicht zum Wachsen, kommen ein neues Dach mit Schmuck und eine steinerne Schauseite dazu. */
    static List<Variant> ladder(House first, Work work) {
        List<Integer> chain = chain(first);
        int stages = work.stages().size();
        // Ein Wohnhaus bekommt zuletzt seinen Steingiebel, dafür hat es früher mehr Betten
        boolean gable = work.id().equals("haus") && stages > 1;
        int growing = gable ? stages - 1 : stages;
        List<Variant> ladder = new ArrayList<>();
        for (int stage = 0; stage < growing; stage++) {
            if (chain.size() >= growing) {
                int at = gable ? chain.size() - growing + stage
                    : growing == 1 ? chain.size() - 1 : (int) Math.round(stage * (chain.size() - 1) / (growing - 1.0));
                ladder.add(new Variant(chain.get(at), false, false));
            } else if (stage < chain.size()) {
                ladder.add(new Variant(chain.get(stage), false, false));
            } else {
                Variant last = ladder.getLast();
                ladder.add(new Variant(last.stage, true, last.festive));
            }
        }
        if (gable) {
            Variant last = ladder.getLast();
            ladder.add(new Variant(last.stage, last.festive, true));
        }
        return ladder;
    }
}
