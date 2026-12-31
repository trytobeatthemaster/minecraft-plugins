package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deed;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deeds;
import java.util.Map;
import java.util.logging.Logger;

/** Darstellungen nach Kennung. Einfache Handlungen brauchen hier nichts, sie nutzen "zeigen". */
public final class Acts {

    private static final Map<String, ActFactory> ALL = Map.ofEntries(
        Map.entry("zeigen", ShowAct::new),
        Map.entry("treffen", GatherAct::new),
        Map.entry("uebergabe", HandOverAct::new),
        Map.entry("feldgang", FieldAct::new),
        Map.entry("tiere", HerdAct::new),
        Map.entry("golem", MendAct::new),
        Map.entry("fangen", TagAct::new),
        Map.entry("verstecken", HideAct::new),
        Map.entry("nachlaufen", TrailAct::new),
        Map.entry("betteln", BegAct::new),
        Map.entry("warnen", WarnAct::new),
        Map.entry("kind_holen", FetchAct::new),
        Map.entry("schmuecken", DecorateAct::new),
        Map.entry("plaetzchen", TreatsAct::new),
        Map.entry("schneebaelle", SnowballAct::new),
        Map.entry("schneemann", SnowmanAct::new));

    private Acts() {
    }

    public static ActFactory of(Deed deed) {
        return ALL.getOrDefault(deed.act(), ShowAct::new);
    }

    /** Fehler in einer Zeile sollen beim Start auffallen und nicht erst, wenn jemand die Handlung wählt. */
    public static void check(Logger logger) {
        for (Deed deed : Deeds.ALL) {
            if (!ALL.containsKey(deed.act())) {
                logger.warning("Handlung " + deed.id() + " hat keine Darstellung: " + deed.act());
            }
        }
    }
}
