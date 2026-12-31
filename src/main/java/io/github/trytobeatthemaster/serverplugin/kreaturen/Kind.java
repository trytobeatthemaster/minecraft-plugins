package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.Arrays;
import org.bukkit.entity.Fox;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Slime;
import org.bukkit.entity.Stray;
import org.bukkit.entity.Vindicator;

/** Eigene Mobs des Servers. */
enum Kind {
    BITING_GIFT("beisspaket", "Beißpaket", Slime.class, false),
    COOKIE_THIEF("keksdieb", "Keksdieb", Fox.class, false),
    FROSTLING("frostling", "Frostling", Stray.class, true),
    SEASONAL("saisonkraft", "Saisonkraft", Pillager.class, true),
    CAPTAIN("griesgram", "Hauptmann Griesgram", Vindicator.class, true);

    private final String id;
    private final String title;
    private final Class<? extends Mob> base;
    private final boolean gang;

    Kind(String id, String title, Class<? extends Mob> base, boolean gang) {
        this.id = id;
        this.title = title;
        this.base = base;
        this.gang = gang;
    }

    String id() {
        return id;
    }

    String title() {
        return title;
    }

    Class<? extends Mob> base() {
        return base;
    }

    /** Gehört zur Frostbande. */
    boolean gang() {
        return gang;
    }

    /** null, wenn es die Kennung nicht gibt. */
    static Kind of(String id) {
        return Arrays.stream(values()).filter(kind -> kind.id.equals(id)).findFirst().orElse(null);
    }
}
