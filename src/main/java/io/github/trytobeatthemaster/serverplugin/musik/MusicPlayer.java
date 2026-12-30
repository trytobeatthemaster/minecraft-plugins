package io.github.trytobeatthemaster.serverplugin.musik;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Spielt jedem Spieler durchgehend seine gewählte Weihnachtsmusik, überall auf dem Server. */
public final class MusicPlayer {

    static final String MIX = "mix";
    static final String OFF = "aus";
    private static final int PAUSE_TICKS = 40;

    /** Abspielstand eines Spielers. */
    private static final class Deck {
        List<Songs.Song> playlist = List.of();
        Songs.Song interlude;
        int song;
        int note;
        int wait = PAUSE_TICKS;
        int beat;
        boolean fast;
    }

    private final NamespacedKey choiceKey;
    private final Map<UUID, Deck> decks = new HashMap<>();
    private Predicate<Player> inGame = player -> false;

    public MusicPlayer(Plugin plugin) {
        choiceKey = new NamespacedKey(plugin, "musik");
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    /** Im Spiel läuft immer Musik, auch bei "aus". Danach gilt wieder die eigene Auswahl. */
    public void setInGame(Predicate<Player> inGame) {
        this.inGame = inGame;
    }

    boolean isInGame(Player player) {
        return inGame.test(player);
    }

    String choice(Player player) {
        return player.getPersistentDataContainer().getOrDefault(choiceKey, PersistentDataType.STRING, MIX);
    }

    void choose(Player player, String choice) {
        player.getPersistentDataContainer().set(choiceKey, PersistentDataType.STRING, choice);
        Deck deck = new Deck();
        Deck old = decks.put(player.getUniqueId(), deck);
        deck.fast = old != null && old.fast;
        deck.wait = 5;
        load(deck, choice);
    }

    void forget(Player player) {
        decks.remove(player.getUniqueId());
    }

    /** Doppelt aufregend: Im Finale läuft die Musik schneller. */
    public void setFast(Player player, boolean fast) {
        deck(player).fast = fast;
    }

    /** Spielt ein Lied einmal dazwischen, danach geht die eigene Auswahl weiter. */
    public void interlude(Player player, Songs.Song song) {
        Deck deck = deck(player);
        deck.interlude = song;
        deck.note = 0;
        deck.wait = 0;
    }

    private Deck deck(Player player) {
        return decks.computeIfAbsent(player.getUniqueId(), id -> {
            Deck deck = new Deck();
            load(deck, choice(player));
            return deck;
        });
    }

    private static void load(Deck deck, String choice) {
        deck.playlist = switch (choice) {
            case OFF -> List.of();
            case MIX -> Songs.ALL;
            default -> {
                List<Songs.Song> single = Songs.ALL.stream().filter(song -> song.id().equals(choice)).toList();
                yield single.isEmpty() ? Songs.ALL : single;
            }
        };
    }

    private void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Deck deck = deck(player);
            if (!deck.playlist.isEmpty()) {
                play(player, deck, deck.playlist);
            } else if (inGame.test(player)) {
                play(player, deck, Songs.ALL);
            }
        }
    }

    private static void play(Player player, Deck deck, List<Songs.Song> playlist) {
        if (deck.wait-- > 0) {
            return;
        }
        Songs.Song song = deck.interlude != null ? deck.interlude : playlist.get(deck.song);
        if (deck.note >= song.notes().size()) {
            if (deck.interlude != null) {
                deck.interlude = null;
            } else {
                deck.song = (deck.song + 1) % playlist.size();
            }
            deck.note = 0;
            deck.wait = PAUSE_TICKS;
            return;
        }
        int ticksPerUnit = Math.max(2, song.ticksPerUnit() - (deck.fast ? 1 : 0));
        Songs.Note note = song.notes().get(deck.note++);
        sound(player, Sound.BLOCK_NOTE_BLOCK_BELL, 0.35f, note.pitch());
        sound(player, Sound.BLOCK_NOTE_BLOCK_HARP, 0.5f, note.pitch());
        if (deck.beat++ % 2 == 0) {
            sound(player, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.12f, 2f); // Schlittenglocken
        }
        deck.wait = note.units() * ticksPerUnit - 1;
    }

    private static void sound(Player player, Sound sound, float volume, float pitch) {
        player.playSound(player, sound, SoundCategory.RECORDS, volume, pitch);
    }
}
