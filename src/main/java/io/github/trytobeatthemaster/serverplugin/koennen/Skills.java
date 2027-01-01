package io.github.trytobeatthemaster.serverplugin.koennen;

import java.util.Set;
import java.util.UUID;

/** Was jemand beim Spielen gerade einsetzen kann. Im Haupt-Thread abfragen. */
@FunctionalInterface
public interface Skills {
    Set<Talent> of(UUID player);
}
