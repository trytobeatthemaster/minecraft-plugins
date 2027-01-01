package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Vornamen, Berufe und Marotten. */
public final class Names {

    private static final List<String> FEMALE = List.of(("Berta Gerda Frieda Hilde Lotte Emma Klara Martha Rosa Ida Elsa "
        + "Greta Johanna Käthe Lina Mathilde Minna Paula Selma Thea Traudel Ursel Wilma Adele Agnes Alma Anni Auguste "
        + "Babette Betty Dora Edda Elfriede Elli Erna Ella Fanny Franzi Friederike Gisela Gretel Hanna Hedwig Helga Henni "
        + "Herta Ilse Inge Irma Jette Josefa Karla Kuni Leni Liesel Lore Luise Magda Mechthild Meta Mina Nele Olga Ottilie "
        + "Pauline Resi Rike Romy Rosalie Ruth Sofie Stine Tilli Trude Vroni Walli Wanda Zenzi Zilla Änne").split(" "));
    private static final List<String> MALE = List.of(("Otto Emil Fritz Karl Hans Georg Alfred Anton August Bruno Eduard "
        + "Egon Erich Ernst Eugen Ferdinand Franz Friedrich Gustav Heiner Heinrich Hermann Hugo Jakob Johann Josef Julius "
        + "Konrad Kurt Leo Leopold Ludwig Max Moritz Oskar Paul Richard Robert Rudi Theo Toni Valentin Walter Wendelin "
        + "Wilhelm Willi Xaver Albert Arno Balthasar Benno Bernhard Carlo Clemens Edgar Erwin Fiete Gottlieb Gregor Hannes "
        + "Hein Henning Hinnerk Ignaz Jasper Jobst Jochen Kaspar Knut Korbinian Lorenz Lukas Magnus Melchior Ole Piet "
        + "Quirin Ruprecht Sepp Veit").split(" "));

    private static final Map<String, List<String>> JOBS = Map.ofEntries(
        Map.entry("farmer", List.of("Bäuerin", "Bauer")), Map.entry("fisherman", List.of("Fischerin", "Fischer")),
        Map.entry("shepherd", List.of("Schäferin", "Schäfer")), Map.entry("fletcher", List.of("Pfeilmacherin", "Pfeilmacher")),
        Map.entry("librarian", List.of("Bibliothekarin", "Bibliothekar")),
        Map.entry("cartographer", List.of("Kartografin", "Kartograf")),
        Map.entry("cleric", List.of("Heilerin", "Heiler")), Map.entry("armorer", List.of("Plattnerin", "Plattner")),
        Map.entry("weaponsmith", List.of("Waffenschmiedin", "Waffenschmied")),
        Map.entry("toolsmith", List.of("Werkzeugschmiedin", "Werkzeugschmied")),
        Map.entry("butcher", List.of("Metzgerin", "Metzger")), Map.entry("leatherworker", List.of("Gerberin", "Gerber")),
        Map.entry("mason", List.of("Maurerin", "Maurer")), Map.entry("nitwit", List.of("Tagträumerin", "Tagträumer")));

    static final List<String> QUIRKS = List.of("zählt alles laut", "friert immer", "redet mit dem Golem",
        "fegt, wenn etwas aufregt", "lobt nur Suppe", "kennt jede Abkürzung", "vergisst Namen", "traut Schneemännern nicht",
        "summt beim Gehen", "weiß immer, wie spät es ist", "sammelt Knöpfe", "hält jede Wolke für ein Zeichen",
        "war angeblich schon überall", "flüstert, wenn es wichtig wird", "sagt das Wetter falsch voraus",
        "hat immer einen Keks dabei");

    /** Marken derselben Marotten fürs Antwortbuch, gleiche Reihenfolge. */
    public static final List<String> QUIRK_TAGS = List.of("zählt", "fröstelt", "golemfreund", "feger", "suppe",
        "abkürzung", "vergesslich", "schneemannscheu", "summt", "uhr", "knöpfe", "wolken", "weitgereist", "flüstert",
        "prophet", "keks");

    private Names() {
    }

    /** Name, den im Dorf noch niemand trägt. */
    public static String pick(UUID id, boolean female, Set<String> taken) {
        List<String> names = female ? FEMALE : MALE;
        int start = Math.floorMod(id.hashCode(), names.size());
        for (int i = 0; i < names.size(); i++) {
            String name = names.get((start + i) % names.size());
            if (!taken.contains(name)) {
                return name;
            }
        }
        return names.get(start);
    }

    /** Diesen Namen vergibt das Dorf selbst. Jeder andere stammt von einem Namensschild, also von einem Spieler. */
    public static boolean ours(String name) {
        return FEMALE.contains(name) || MALE.contains(name);
    }

    static String job(String profession, boolean female, boolean adult) {
        List<String> titles = JOBS.get(profession);
        return !adult ? "Kind" : titles == null ? "" : titles.get(female ? 0 : 1);
    }
}
