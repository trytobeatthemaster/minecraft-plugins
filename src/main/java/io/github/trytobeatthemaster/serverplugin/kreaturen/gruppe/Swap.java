package io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Wer beim Wichteln von wem beschenkt wird. */
public final class Swap {

    private Swap() {
    }

    /** Beschenkter zu Schenkendem. Ab zwei Leuten bekommt niemand sein eigenes Geschenk zurück. */
    public static <P> Map<P, P> draw(List<P> players, Random random) {
        List<P> circle = new ArrayList<>(players);
        Collections.shuffle(circle, random);
        Map<P, P> givers = new HashMap<>();
        for (int i = 0; i < circle.size(); i++) {
            givers.put(circle.get(i), circle.get((i + 1) % circle.size()));
        }
        return givers;
    }
}
