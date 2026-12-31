package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import java.util.List;

/**
 * Alles, was ein Bewohner für eine Antwort weiß. Hier noch mit echten Namen, {@link Prompt} ersetzt sie.
 *
 * @param title    "Berta, Bäuerin"
 * @param nature   "gesellig, etwas ängstlich"
 * @param quirk    Marotte
 * @param mood     Laune, dazu was ihm fehlt
 * @param place    "Abend, es schneit"
 * @param standing wie er zum Besucher steht
 * @param visible  was man dem Besucher ansieht: "hält iron_axe"
 * @param memories an den Besucher
 * @param news     aus dem Dorf
 * @param knows    was er sonst noch weiß
 * @param about    was er von dem hält, nach dem gefragt wird, sonst leer
 */
record Moment(String title, String nature, String quirk, String mood, String place, Standing standing, List<String> visible,
              List<String> memories, List<String> news, List<String> knows, String about, Talk talk) {
}
