package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.Voice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import org.bukkit.Location;
import org.bukkit.entity.Mob;

/** Was Handlungen außer dem Bewohner selbst brauchen. */
public record Scene(Voice voice, Talks talks, Function<UUID, Resident> residents, Ornaments ornaments, Company company) {

    /** Die anderen im Dorf. */
    public interface Company {

        /** Spannt einen anderen Bewohner ein. false, wenn der gerade etwas Wichtigeres tut. */
        boolean take(Resident resident, Priority priority, Body.Act act, Consumer<Reason> ended);

        /** Wer in der Nähe Zeit hat. */
        List<Resident> idle(Resident around, double radius);

        /** Ein Kind, das hier allein in Gefahr ist und um das er sich kümmern würde. null, wenn es keins gibt. */
        Resident childInDanger(Resident adult);

        /** Wirft einen harmlosen Schneeball. */
        void lob(Resident resident, Location target);

        /** Hat vor diesem Gegner noch niemand gewarnt? Fragt man, gilt er als gemeldet. */
        boolean firstToSee(Mob foe);
    }
}
