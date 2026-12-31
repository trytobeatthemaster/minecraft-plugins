package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Bargain;

/**
 * Geprüfte Antwort des Sprachmodells.
 *
 * @param bargain Geschäft, auf das er zu sprechen kommt, sonst null
 */
public record Said(String text, Intent intent, Bargain bargain) {
}
