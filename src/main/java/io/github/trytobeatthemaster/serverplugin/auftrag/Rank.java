package io.github.trytobeatthemaster.serverplugin.auftrag;

/**
 * Wie wichtig ein Auftrag ist, aufsteigend. URGENT weckt auch Schlafende und geht über Abneigung hinweg. Über allen stehen Schlaf, Handel,
 * Flucht und Gefahr: Die unterbrechen jeden Auftrag, siehe {@link Agenda#tick}.
 */
public enum Rank {
    EVERYDAY, EVENT, URGENT
}
