package io.github.trytobeatthemaster.serverplugin.wald;

import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;

/** Eine Försterstelle: Schild an einem Baumstamm. x, y und z sind die Stelle des Schilds. */
final class Post {

    /** Umkreis, in dem ihr Förster nachpflanzt. */
    static final int REACH = 72;

    final String id;
    final String name;
    final Foresters.Origin origin;
    final int x;
    final int y;
    final int z;
    /** Findet sich niemand, kommt ein Förster von auswärts. */
    final boolean invites;
    /** Hochwald, den er ganz betreut, oder null. */
    Forest forest;
    /** null, solange die Stelle frei ist. */
    UUID forester;
    /** Seitdem ist die Stelle frei. */
    long vacantSince;
    /** Hatte schon einmal jemanden. */
    boolean served;
    long lastWork;
    /** So lange war hier alles geladen, nur er nicht da. */
    long missing;
    /** Tag, für den {@link #today} zählt. */
    long day;
    int today;
    int planted;

    Post(String id, String name, Foresters.Origin origin, int x, int y, int z, boolean invites, long now) {
        this.id = id;
        this.name = name;
        this.origin = origin;
        this.x = x;
        this.y = y;
        this.z = z;
        this.invites = invites;
        vacantSince = now;
        lastWork = now;
    }

    boolean covers(Stump stump) {
        return stump.distance(x + 0.5, z + 0.5) <= REACH || forest != null && forest.contains(stump.at().x(), stump.at().z());
    }

    Location at(World world) {
        return new Location(world, x + 0.5, y, z + 0.5);
    }

    void leave(long now) {
        forester = null;
        missing = 0;
        vacantSince = now;
    }

    boolean hasQuota(long now) {
        return day != now / Pace.DAY || today < Pace.MAX_PER_DAY;
    }

    void count(long now) {
        today = day == now / Pace.DAY ? today + 1 : 1;
        day = now / Pace.DAY;
        planted++;
    }
}
