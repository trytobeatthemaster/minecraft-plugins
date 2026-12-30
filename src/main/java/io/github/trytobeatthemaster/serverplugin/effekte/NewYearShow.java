package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Sound;

/** Countdown aus Drohnen von 10 bis 1, danach das neue Jahr am Himmel mit Feuerwerk. */
final class NewYearShow extends Effect {

    /** Ab dem Start bis Mitternacht, rund 14 Sekunden. */
    static final int COUNTDOWN_TICKS = 285;
    private static final int TICKS_PER_NUMBER = 20;
    private static final int FIRST_NUMBER = 85;

    private final DroneShow drones;
    private final FireworkShow fireworks;
    private boolean dronesFly = true;
    private boolean fireworksBurn = true;

    NewYearShow(Stage stage) {
        super(stage);
        List<DroneShow.Scene> scenes = new ArrayList<>();
        scenes.add(new DroneShow.Scene(Formation.text("10", 1.5), 59, 21));
        for (int number = 9; number >= 1; number--) {
            scenes.add(new DroneShow.Scene(Formation.text(String.valueOf(number), 1.5), 12, 8));
        }
        String year = String.valueOf(Formation.newYear(Formation.today()));
        scenes.add(new DroneShow.Scene(Formation.text(year, 1.3), 20, 230));
        scenes.add(new DroneShow.Scene(Formation.text("FROHES NEUES", 0.9), 50, 200));
        scenes.add(new DroneShow.Scene(Formation.heart(), 50, 125));
        drones = new DroneShow(stage, scenes);
        fireworks = new FireworkShow(stage);
    }

    @Override
    protected boolean tick(int tick) {
        Location middle = stage.at(0, 4, 12);
        if (tick >= FIRST_NUMBER && tick < COUNTDOWN_TICKS && (tick - FIRST_NUMBER) % TICKS_PER_NUMBER == 0) {
            sound(middle, Sound.BLOCK_NOTE_BLOCK_PLING, 4, tick >= COUNTDOWN_TICKS - 3 * TICKS_PER_NUMBER ? 1.6 : 1);
        }
        if (tick == COUNTDOWN_TICKS) {
            sound(middle, Sound.BLOCK_BELL_USE, 4, 0.6);
            sound(middle, Sound.UI_TOAST_CHALLENGE_COMPLETE, 3, 1);
        }
        dronesFly = dronesFly && drones.advance();
        if (tick >= COUNTDOWN_TICKS) {
            fireworksBurn = fireworksBurn && fireworks.advance();
        }
        return dronesFly || fireworksBurn;
    }

    @Override
    void end() {
        drones.end();
        fireworks.end();
        super.end();
    }
}
