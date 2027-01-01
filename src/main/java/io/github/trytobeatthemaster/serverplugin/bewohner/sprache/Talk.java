package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Bargain;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Stand des Gesprächs, wenn der Spieler etwas gesagt hat.
 *
 * @param question was er gesagt hat
 * @param before   was davor fiel, das Älteste zuerst
 * @param doing    was der Bewohner tat, als er angesprochen wurde: "fegt vor der Tür". null: nichts Besonderes
 * @param about    Bewohner, von dem die Rede ist, sonst null
 * @param allowed  was gerade möglich ist
 * @param bargains offene Geschäfte, höchstens sechs
 * @param requests zusätzlich mögliche Waren, eigens nummeriert
 * @param closed   warum es keine gibt, sonst leer
 * @param stock    Vorratslage in Worten, darf leer sein
 */
public record Talk(String question, List<Line> before, String doing, UUID about, Set<Intent> allowed, List<Bargain> bargains,
                   String closed, String stock, List<Bargain> requests) {

    public Talk(String question, List<Line> before, String doing, UUID about, Set<Intent> allowed, List<Bargain> bargains,
                String closed, String stock) {
        this(question, before, doing, about, allowed, bargains, closed, stock, List.of());
    }

    /** @param visitor vom Spieler, sonst vom Bewohner */
    public record Line(boolean visitor, String text) {
    }
}
