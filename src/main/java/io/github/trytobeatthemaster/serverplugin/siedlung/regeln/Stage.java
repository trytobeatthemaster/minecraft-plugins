package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/**
 * Eine Ausbaustufe. Jede ändert Aussehen und Funktion.
 *
 * @param noun  wie sie heißt, auch als Vorhaben
 * @param gives Funktion des ganzen Bauwerks ab dieser Stufe
 * @param rank  frühestens ab dieser Stufe des Orts
 */
public record Stage(Noun noun, Cost cost, Gives gives, Rank rank) {
}
