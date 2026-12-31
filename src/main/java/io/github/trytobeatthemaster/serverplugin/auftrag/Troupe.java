package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.List;

/** Alle Figuren eines Pakets. */
public interface Troupe {

    /** Nur wer gerade geladen ist und Aufträge annehmen kann. */
    List<Performer> performers();
}
