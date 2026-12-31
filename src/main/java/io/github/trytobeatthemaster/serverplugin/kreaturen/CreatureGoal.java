package io.github.trytobeatthemaster.serverplugin.kreaturen;

import com.destroystokyo.paper.entity.ai.Goal;
import com.destroystokyo.paper.entity.ai.GoalKey;
import com.destroystokyo.paper.entity.ai.GoalType;
import java.util.EnumSet;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Mob;
import org.bukkit.plugin.Plugin;

/** Grundlage eigener Ziele: übernimmt Laufen und Schauen. */
abstract class CreatureGoal<T extends Mob> implements Goal<T> {

    protected final T mob;
    private final GoalKey<T> key;

    CreatureGoal(Plugin plugin, T mob, Class<T> type, String name) {
        this.mob = mob;
        this.key = GoalKey.of(type, new NamespacedKey(plugin, name));
    }

    @Override
    public GoalKey<T> getKey() {
        return key;
    }

    @Override
    public EnumSet<GoalType> getTypes() {
        return EnumSet.of(GoalType.MOVE, GoalType.LOOK);
    }

    @Override
    public boolean shouldStayActive() {
        return shouldActivate();
    }
}
