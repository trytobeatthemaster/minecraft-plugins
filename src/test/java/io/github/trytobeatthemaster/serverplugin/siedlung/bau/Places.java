package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.hausbau.Site;
import io.github.trytobeatthemaster.serverplugin.hausbau.Style;
import io.github.trytobeatthemaster.serverplugin.siedlung.Draftsman.Order;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.Town;
import java.nio.file.Path;
import java.util.List;
import java.util.function.IntBinaryOperator;

/** Erfundene Orte und Bauplätze. */
final class Places {

    private Places() {
    }

    static Town town(Style style) {
        return new Town("probe", "Probe", "world", 0, 0, style, Path.of("nirgends"));
    }

    static Parcel parcel(int along, int away, Side street) {
        boolean turned = street == Side.EAST || street == Side.WEST;
        return new Parcel(1, 0, 0, turned ? away : along, turned ? along : away, street, 64, List.of());
    }

    static Order order(String work, int stage, boolean ruin, Parcel parcel, long seed) {
        return new Order(town(Style.RAUREIFHAFEN), work, stage, ruin, parcel, seed);
    }

    /**
     * @param height unter -1 ist Wasser
     */
    static Site site(Parcel parcel, IntBinaryOperator height) {
        Tract tract = new Tract(parcel);
        return new Site(tract.extent(), parcel.street(), new Site.Survey() {
            @Override
            public boolean owns(int x, int z) {
                return tract.owns(x, z);
            }

            @Override
            public int height(int x, int z) {
                return height.applyAsInt(x, z);
            }

            @Override
            public boolean water(int x, int z) {
                return height.applyAsInt(x, z) < -1;
            }
        });
    }

    static Site flat(Parcel parcel) {
        return site(parcel, (x, z) -> 0);
    }

    /** Vorn Land, dahinter Wasser, so wie am Hafen. */
    static Site shore(Parcel parcel, int land) {
        Side street = parcel.street();
        return site(parcel, (x, z) -> {
            int toStreet = x * street.dx + z * street.dz;
            int edge = (street.dx == 0 ? parcel.depth() : parcel.width()) / 2;
            return toStreet > edge - land ? 0 : -5;
        });
    }
}
