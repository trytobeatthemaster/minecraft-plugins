package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import io.github.trytobeatthemaster.serverplugin.auftrag.Rank;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Was ein Auftrag von jemandem verlangt, so weit man es vorher absehen kann.
 *
 * @param distance am weitesten entferntes Ziel, gemessen von zu Hause
 * @param peril    was am Ziel gefährlich ist, etwa "Lava" oder "ein Zombie", null wenn nichts
 * @param deadly   dort käme niemand heil an, egal wie mutig
 * @param health   Anteil seines Lebens
 * @param company  Spieler, mit denen er gehen oder für die er etwas tun soll
 */
public record Request(Rank rank, Set<Skill> skills, double distance, String peril, boolean deadly, boolean night,
                      double health, List<UUID> company) {
}
