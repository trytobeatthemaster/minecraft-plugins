package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;

/** Beginnt die Darstellung einer Handlung. */
public interface ActFactory {
    Body.Act begin(Resident resident, Choice choice, Scene scene);
}
