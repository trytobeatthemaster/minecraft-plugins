package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Alles, was die Welt der Siedlungen über einen Neustart rettet. Feldnamen nie umbenennen. */
public final class State {

    List<Settlement> places = new ArrayList<>();
    List<Route> routes = new ArrayList<>();
    /** Der eine Ort, der über 20 wachsen darf */
    String chosen = "";
    int lastDay = -1;
    /** Letzter Tag je Faden in der ganzen Welt */
    Map<String, Integer> told = new LinkedHashMap<>();
    int lastSetback = -99;
    int lastNudgedStrand = -99;
    List<String> frames = new ArrayList<>();
    /** Ort, bei dem der Wanderlöffel hängt */
    String spoon = "";
    /** Wer wem noch etwas schuldet, als "wer>wem" */
    List<String> debts = new ArrayList<>();
    Counters counters = new Counters();

    public List<Settlement> places() {
        return List.copyOf(places);
    }

    public void add(Settlement place) {
        places.add(place);
    }

    public List<Route> routes() {
        return List.copyOf(routes);
    }

    /** Wer den Wanderlöffel hat, leer wenn noch niemand. */
    public String spoon() {
        return spoon;
    }

    public Counters counters() {
        return counters;
    }
}
