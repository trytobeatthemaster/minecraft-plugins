package io.github.trytobeatthemaster.serverplugin.schneeball;

import java.util.Collection;
import java.util.List;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Spielt die Lieder Tick für Tick ab, dazu Schlittenglocken im Takt. */
final class Jukebox {

    private static final int PAUSE_EIGHTHS = 4;

    private final NamespacedKey mutedKey;
    private List<Songs.Song> playlist = List.of();
    private int song;
    private int note;
    private int ticksToNextNote;
    private int beatTicks;

    Jukebox(Plugin plugin) {
        mutedKey = new NamespacedKey(plugin, "schneeball_musik_aus");
    }

    void play(List<Songs.Song> songs) {
        playlist = songs;
        song = 0;
        note = 0;
        ticksToNextNote = 0;
        beatTicks = 0;
    }

    /** Schaltet die Musik für einen Spieler um. Liefert true, wenn sie jetzt an ist. */
    boolean toggle(Player player) {
        var data = player.getPersistentDataContainer();
        if (data.has(mutedKey)) {
            data.remove(mutedKey);
            return true;
        }
        data.set(mutedKey, PersistentDataType.BYTE, (byte) 1);
        return false;
    }

    void tick(Collection<Player> listeners, boolean fast) {
        if (playlist.isEmpty()) {
            return;
        }
        int ticksPerEighth = fast ? 3 : 4;
        if (beatTicks-- <= 0) {
            beatTicks = ticksPerEighth * 2 - 1;
            sound(listeners, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.15f, 2f);
        }
        if (ticksToNextNote-- > 0) {
            return;
        }
        List<Songs.Note> notes = playlist.get(song).notes();
        if (note >= notes.size()) {
            note = 0;
            song = (song + 1) % playlist.size();
            ticksToNextNote = PAUSE_EIGHTHS * ticksPerEighth - 1;
            return;
        }
        Songs.Note current = notes.get(note++);
        sound(listeners, Sound.BLOCK_NOTE_BLOCK_BELL, 0.45f, current.pitch());
        sound(listeners, Sound.BLOCK_NOTE_BLOCK_HARP, 0.6f, current.pitch());
        ticksToNextNote = current.eighths() * ticksPerEighth - 1;
    }

    private void sound(Collection<Player> listeners, Sound sound, float volume, float pitch) {
        for (Player player : listeners) {
            if (!player.getPersistentDataContainer().has(mutedKey)) {
                player.playSound(player, sound, SoundCategory.RECORDS, volume, pitch);
            }
        }
    }
}
