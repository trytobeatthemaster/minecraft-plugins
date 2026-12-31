package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.UUID;

/**
 * Vorhaben: etwas, das er sich gemerkt hat und noch tun will.
 *
 * @param deed  Kennung der Handlung
 * @param with  mit wem oder für wen, null wenn egal
 * @param since Dorfzeit
 * @param until Dorfzeit, danach ist es hinfällig
 */
public record Errand(String deed, UUID with, long since, long until, String why) {

    /** Steigt von 0,4 bis 1 zur Frist hin. */
    double urgency(long now) {
        return Math.clamp(0.4 + 0.6 * (now - since) / Math.max(1, until - since), 0, 1);
    }
}
