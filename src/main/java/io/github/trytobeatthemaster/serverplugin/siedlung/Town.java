package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Style;

import java.nio.file.Path;

/**
 * Ein Ort in der Welt. Das Regelwerk rechnet von der Glocke aus, die Welt in echten Koordinaten, umgerechnet wird nur hier.
 *
 * @param id     dieselbe Kennung wie im Regelwerk, auch Name des Ordners
 * @param x      Glocke
 * @param folder hier liegt alles, was sich der Ort merkt
 */
public record Town(String id, String name, String world, int x, int z, Style style, Path folder) {

    public Town {
        if (!id.matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("Kennung eines Orts nur aus a-z, 0-9 und _: " + id);
        }
    }

    public int worldX(int fromBell) {
        return x + fromBell;
    }

    public int worldZ(int fromBell) {
        return z + fromBell;
    }

    /** So heißt eine Baustelle in Aufträgen an Bewohner, siehe {@link #building}. */
    public String site(int building) {
        return id + ":" + building;
    }

    /** Nummer des Baus, 0 wenn die Baustelle nicht hierher gehört. */
    public int building(String site) {
        String own = id + ":";
        return site.startsWith(own) && site.substring(own.length()).matches("[0-9]{1,9}")
            ? Integer.parseInt(site.substring(own.length())) : 0;
    }

    /** Unter diesem Namen kennen die Bewohner ihr Dorf und der Dorfhandel seinen Vorrat. */
    public String bell() {
        return x + "," + z;
    }
}
