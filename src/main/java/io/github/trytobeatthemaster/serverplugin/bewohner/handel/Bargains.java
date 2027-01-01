package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import java.util.List;
import java.util.Optional;
import org.bukkit.entity.Player;

/**
 * Handeln im Gespräch. Was es gibt und was es kostet, steht hier fest, bevor jemand darüber redet. Abgeschlossen wird nur mit
 * {@link #close}, und das nur aus einem Knopf heraus. Nur im Haupt-Thread.
 */
public interface Bargains {

    /** Worauf er etwas sagt. Die Sätze stehen im Antwortbuch, {ware} ist, worum es gerade geht. */
    enum Occasion {
        ANGEBOT("handel"), BESORGT("handel.besorgt"), NICHTS_DA("handel.nichts"), GENUG_HEUTE("handel.genug"), VERFEINDET("handel.feind"),
        KREATIV("handel.kreativ"), GEKAUFT("gehandelt.kauf"), ABGEGEBEN("gehandelt.abgabe"), GETAUSCHT("gehandelt.tausch"),
        NICHT_HIER("handel.anderes"), NEUER_PREIS("handel.neu"), WEG("handel.weg"), INVENTAR_VOLL("handel.voll"), ZU_ARM("handel.arm"), ZU_WENIG("handel.fehlt"),
        TAGESGRENZE("handel.grenze"), BANK_ZU("handel.bank"), GIBT_NACH("handel.nachgeben"), BLEIBT_HART("handel.hart");

        private final String topic;

        Occasion(String topic) {
            this.topic = topic;
        }

        public String topic() {
            return topic;
        }

        /** Es kam ein Geschäft zustande. */
        public boolean deal() {
            return this == GEKAUFT || this == ABGEGEBEN || this == GETAUSCHT;
        }
    }

    /**
     * @param ware null, wenn es um nichts Bestimmtes geht
     * @param when wann es weitergeht: "in etwa 12 Minuten". null, wenn nichts dagegen spricht
     */
    record Answer(Occasion occasion, String ware, String when) {
        Answer(Occasion occasion, String ware) {
            this(occasion, ware, null);
        }

        public Answer(Occasion occasion) {
            this(occasion, null, null);
        }
    }

    /** Kinder handeln nicht. */
    boolean trades(Resident who);

    /** Was er sagt, wenn man handeln möchte. */
    Answer opening(Resident who, Player player);

    /** Alle Geschäfte, die er diesem Spieler jetzt anbietet. Leer im Kreativmodus und wenn heute nichts mehr geht. */
    List<Bargain> open(Resident who, Player player);

    /** In der Kiste sieht man auch Ausverkauftes und die Tagesgrenze. */
    List<Bargain> display(Resident who, Player player);

    /** Was er zusätzlich besorgen könnte, mit heutigem Preis. */
    List<Bargain> requests(Resident who, Player player);

    /** Nur wenn die Ware noch zu diesem Preis zu besorgen ist. */
    Optional<Answer> fetch(Resident who, Player player, String id);

    /** Vorratslage des Dorfs in Worten: "Holz knapp, Nahrung reichlich". */
    String stock(Resident who);

    /** Kontostand und was heute noch geht, in einer Zeile. */
    String note(Resident who, Player player);

    /** Was er sagt, wenn es ein Geschäft so nicht mehr gibt. null: Es gilt noch. */
    Answer gone(Resident who, Player player, String id);

    /** Schließt ab, wenn es dieses Geschäft genau so noch gibt. Sonst ändert sich nichts. */
    Answer close(Resident who, Player player, String id);

    /** Nach einem besseren Preis fragen lohnt sich: heute noch nicht versucht, und es ginge billiger. */
    boolean mayHaggle(Resident who, Player player);

    /** Er würde heute nachgeben. Nur dann darf das Sprachmodell ihn nachgeben lassen. */
    boolean canYield(Resident who, Player player);

    /** Der eine Versuch heute. Danach bleibt der Preis. */
    Answer haggle(Resident who, Player player);
}
