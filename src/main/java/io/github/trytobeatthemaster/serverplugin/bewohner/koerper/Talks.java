package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.Voice.Spoken;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Gathering;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Bubbles;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Layer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.bukkit.entity.Player;

/** Spielt Unterhaltungen Satz für Satz ab. */
public final class Talks {

    private static final int LINE_TICKS = 60;

    private static final class Talk {
        final List<Spoken> lines;
        List<Player> audience;
        int index = -1;
        long nextAt;

        Talk(List<Spoken> lines) {
            this.lines = lines;
        }

        /** Ein Gruß ist schnell vorbei, die Antwort darauf kommt trotzdem noch. */
        boolean brief(long now) {
            return lines.size() == 2 && index == 0 && now <= nextAt + LINE_TICKS;
        }
    }

    private final Bubbles bubbles;
    private final Function<UUID, Resident> residents;
    private final Map<Gathering, Talk> talks = new HashMap<>();

    public Talks(Bubbles bubbles, Function<UUID, Resident> residents) {
        this.bubbles = bubbles;
        this.residents = residents;
    }

    public void start(Gathering gathering, List<Spoken> lines) {
        if (!lines.isEmpty()) {
            talks.put(gathering, new Talk(lines));
        }
    }

    /** Wer gerade spricht, null wenn niemand. */
    UUID speaker(Gathering gathering) {
        Talk talk = talks.get(gathering);
        return talk == null || talk.index < 0 || talk.index >= talk.lines.size() ? null : talk.lines.get(talk.index).who();
    }

    public void tick(long now) {
        talks.entrySet().removeIf(entry -> entry.getKey().phase() == Gathering.Phase.VORBEI && !entry.getValue().brief(now));
        talks.values().forEach(talk -> next(talk, now));
    }

    private void next(Talk talk, long now) {
        if (now < talk.nextAt || talk.index >= talk.lines.size() || ++talk.index >= talk.lines.size()) {
            return;
        }
        talk.nextAt = now + LINE_TICKS;
        Spoken line = talk.lines.get(talk.index);
        Resident speaker = residents.apply(line.who());
        if (speaker == null || !speaker.alive() || speaker.priority().above(Priority.TREFFEN)) {
            return;
        }
        // War noch niemand da, hört auch zu, wer erst jetzt dazukommt
        if (talk.audience == null || talk.audience.isEmpty()) {
            talk.audience = bubbles.overhearing(speaker.villager());
        }
        bubbles.speak(speaker.villager(), Layer.EVERYDAY, speaker.mind().name(), line.text(), talk.audience);
    }

    public void clear() {
        talks.clear();
    }
}
