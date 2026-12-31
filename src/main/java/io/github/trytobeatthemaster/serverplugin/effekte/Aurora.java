package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;

/** Polarlicht: drei wogende Vorhänge am Himmel, aus denen einzelne Flocken rieseln. */
final class Aurora extends Effect {

    private static final int DURATION = 900;
    private static final int WIDTH = 45;
    private static final Color GREEN = Color.fromRGB(60, 255, 150);
    private static final Color TEAL = Color.fromRGB(40, 210, 255);
    private static final Color PURPLE = Color.fromRGB(170, 70, 255);

    Aurora(Stage stage) {
        super(stage);
    }

    @Override
    protected boolean tick(int tick) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        // Langsam ein- und ausblenden
        int count = (int) (60 * Math.min(1, Math.min(tick / 80.0, (DURATION - tick) / 80.0)));
        for (int i = 0; i < count; i++) {
            int curtain = i % 3;
            double x = random.nextDouble(-WIDTH, WIDTH);
            double wave = Math.sin(x * 0.11 + tick * 0.02 + curtain * 2) * 6 + Math.sin(x * 0.27 - tick * 0.013) * 2;
            double height = Math.pow(random.nextDouble(), 1.6); // unten am hellsten
            Location at = stage.at(x, 26 + curtain * 3 + height * 13 + Math.sin(x * 0.07 + tick * 0.015) * 3,
                24 + curtain * 9 + wave);
            Color low = curtain == 1 ? TEAL : GREEN;
            colored(Particle.DUST_COLOR_TRANSITION, at, 1, 0.2,
                new Particle.DustTransition(height < 0.5 ? low : PURPLE, height < 0.5 ? TEAL : PURPLE, 4));
        }
        puff(Particle.SNOWFLAKE, stage.at(random.nextDouble(-20, 20), random.nextDouble(6, 16),
            random.nextDouble(0, 30)), 3, 2, 0.01);
        if (tick % 60 == 0) {
            sound(stage.at(0, 8, 10), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.5, 0.5 + random.nextDouble(0.4));
        }
        return tick < DURATION;
    }
}
