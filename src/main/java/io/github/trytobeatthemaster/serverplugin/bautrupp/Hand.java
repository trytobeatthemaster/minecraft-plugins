package io.github.trytobeatthemaster.serverplugin.bautrupp;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;

import java.util.Collection;

/** Wer auf einer Baustelle anpackt: eine {@link Figure} des Bautrupps oder ein echter Bewohner. Koordinaten wie in {@link Ground}. */
public interface Hand {

    double x();

    double z();

    /** Schickt sie über das fertige Wegenetz. */
    void walk(Collection<Pos> route);

    boolean isWalking();

    /** Ein Schritt auf dem Wegenetz. */
    void stroll();

    /** Geht geradewegs auf einen Punkt zu, auch über noch unebenes Gelände. Liefert true bei Ankunft. */
    boolean glide(double toX, double toZ, double speed, double ground);

    void lookAt(double toX, double toZ);

    /** Kleiner Hüpfer, etwa beim Anpacken. */
    void hop();

    /** Von hier fliegen die Blöcke los. */
    Location head();

    /** Zeigt, was sie als Nächstes verbaut, null für leere Hände. */
    void carry(Material item);

    LivingEntity body();

    /** Tot, entladen oder abgerufen. */
    boolean isGone();
}
