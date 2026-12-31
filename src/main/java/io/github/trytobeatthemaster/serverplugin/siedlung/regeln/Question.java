package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.List;
import java.util.Map;

/**
 * Eine offene Frage. Die Antwort nach Regeln steht schon fest.
 *
 * @param standard gilt, wenn nichts kommt
 * @param until    letzter Dorftag, an dem eine Antwort noch zählt
 * @param facts    nur diese Namen und Zahlen dürfen in einem Text stehen
 */
public record Question(String id, String place, List<Option> options, String standard, long until,
                       Map<String, String> facts) {

    boolean allows(String option) {
        return options.stream().anyMatch(known -> known.id().equals(option));
    }
}
