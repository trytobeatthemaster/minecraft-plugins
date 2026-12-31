package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;

/** Tanzende Schneefontänen, wie Wasserspiele mit wechselnden Mustern. */
final class Fountains extends Effect {

    private static final int JETS = 9;
    private static final int PATTERN_TICKS = 110;
    private static final int PATTERNS = 5;

    private final Location[] jets = new Location[JETS];

    Fountains(Stage stage) {
        super(stage);
    }

    @Override
    protected boolean tick(int tick) {
        if (tick == 0) {
            for (int i = 0; i < JETS; i++) {
                jets[i] = stage.ground((i - (JETS - 1) / 2.0) * 2.6, 14).add(0, 0.2, 0);
            }
        }
        int pattern = tick / PATTERN_TICKS;
        int time = tick % PATTERN_TICKS;
        for (int i = 0; i < JETS; i++) {
            double offset = i - (JETS - 1) / 2.0;
            double power = 0;
            double lean = 0;
            switch (pattern) {
                case 0 -> power = 0.75 + 0.55 * Math.sin(time * 0.14 - i * 0.7); // Welle
                case 1 -> { // Fächer
                    power = 1;
                    lean = offset * 0.09 * Math.sin(time * 0.1);
                }
                case 2 -> power = (time / 11 + i) % 2 == 0 ? 1.2 : 0.2; // im Wechsel
                case 3 -> { // alle zusammen im Gleichschwung
                    power = 1.1;
                    lean = 0.4 * Math.sin(time * 0.115);
                }
                default -> power = Math.min(1.9, 0.3 + time * 0.018) * (1 - Math.abs(offset) * 0.1); // Finale
            }
            jet(jets[i], power, lean, pattern == PATTERNS - 1);
        }
        if (time % 11 == 0) {
            sound(jets[JETS / 2], Sound.BLOCK_POWDER_SNOW_PLACE, 1.5, 0.7 + time / 11 * 0.08);
            sound(jets[JETS / 2], Sound.BLOCK_NOTE_BLOCK_CHIME, 1.5, 0.7 + time / 11 % 5 * 0.2);
        }
        return tick < PATTERNS * PATTERN_TICKS - 1;
    }

    private void jet(Location at, double power, double lean, boolean sparkle) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 7; i++) {
            Particle particle = i == 0 ? (sparkle ? Particle.END_ROD : Particle.CLOUD) : Particle.SNOWFLAKE;
            fling(particle, at, stage.direction(lean + random.nextGaussian() * 0.03,
                power * random.nextDouble(0.85, 1), random.nextGaussian() * 0.03));
        }
    }

    @Override
    void end() {
        for (Location jet : jets) {
            if (jet != null) {
                puff(Particle.CLOUD, jet, 8, 0.3, 0.05);
            }
        }
        super.end();
    }
}
