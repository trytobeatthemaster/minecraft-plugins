package io.github.trytobeatthemaster.serverplugin.koennen;

import java.util.EnumMap;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

final class Session {
    final Progress progress;
    final Practice practice = new Practice();
    private final Map<Talent, Long> until = new EnumMap<>(Talent.class);
    Location last;
    boolean still;
    long combat;
    long turned;
    Block placed;
    BlockData data;
    long placedAt;

    Session(Progress progress) {
        this.progress = progress;
    }

    boolean fighting() {
        return System.currentTimeMillis() < combat;
    }

    boolean ready(Talent talent, int seconds) {
        long now = System.currentTimeMillis();
        if (until.getOrDefault(talent, 0L) > now) {
            return false;
        }
        until.put(talent, now + 1000L * seconds);
        return true;
    }
}
