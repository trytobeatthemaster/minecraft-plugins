package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.Arrays;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

/** Bücher in den Kisten. Jedes ist für sich verständlich, zusammen erzählen sie die Geschichte. */
enum Writing {
    DUTY_ROSTER("Dienstplan der Frostbande", "Hauptmann Griesgram",
        "Montag: Geschenke beschlagnahmen. Dienstag: Geschenke zählen. Mittwoch: herausfinden, wer beim Zählen genascht hat.",
        "Neu: Wer beim Überfall die Dorfglocke hört, macht sich bereit. Die Leute dort wehren sich neuerdings.",
        "Bezahlt wird in Keksen. Fragen zum Lohn bitte an den König. Fragen an den König bitte an niemanden."),
    MISSING_LIST("Vermisstenliste, Blatt 12", "Oberwichtel Tilda",
        "Vermisst: alle Geschenke des Jahres. Ein Rentier, hört auf Acht. Meine Pause.",
        "Zeugen sahen Illager mit Schleifen am Gürtel. Sie nennen sich Frostbande und arbeiten für König Klirr.",
        "Wer etwas findet, bringt es bitte zurück. Wer Kekse findet, darf sie behalten. Ich zähle nicht nach. Doch, tue ich."),
    COMPLAINT("Beschwerde eines Königs", "Klirr der Frostige",
        "Jahr 1: Socken. Wie nett. Jahr 2: Socken. Jahr 50: Socken, kariert. Jahr 299: Ich habe einen Turm dafür bauen lassen.",
        "Jahr 300: Wieder ein weiches Päckchen. Ich habe es nicht einmal geöffnet. Es reicht!",
        "Hiermit beschlagnahme ich Weihnachten, bis mir jemand etwas schenkt, das ich brauche. Nein, ich sage nicht, was."),
    REPORT("Gutachten zum Baumstern", "Wichtel Pim",
        "Befund: Am Stern fehlen fünf kleine Splitter. Er leuchtet noch, aber er zittert.",
        "Ursache: Eisiger Wind von oben, begleitet von lautem Schimpfen über Fußbekleidung.",
        "Die Splitter flogen weit. Einer soll bei Tieren liegen, einer unter Glas, einer auf Eis, einer im Bauch und einer im Teig."),
    RECIPE("Lebkuchen nach Omas Art", "Backstube, 3. Auflage",
        "Mehl, Honig, Zimt. Zwei Stunden ruhen lassen. Den Teig, nicht den Bäcker.",
        "Randnotiz: Schon wieder fehlt ein Keks. Die Spuren sind klein und haben vier Pfoten. Süßbeeren auslegen?",
        "Randnotiz: Etwas Glitzerndes ist in den Teig gefallen. Nicht essen! Liegt jetzt in der Kiste."),
    LOGBOOK("Fahrtenbuch des Schlittens", "Der Weihnachtsmann",
        "Gestartet mit acht Rentieren. Notgelandet mit sieben. Ich habe zweimal gezählt.",
        "Nummer Acht hat sich beim Horn der Frostbande erschreckt. Sein Glöckchen lag noch im Schnee.",
        "Es ist scheu und mag goldene Karotten. Wer rennt, sieht es nur von hinten."),
    PROTOCOL("Beschlagnahmeprotokoll", "Schriftführer der Bande",
        "Eingang: 312 Geschenke. Davon weich: 40. Sofort aussortiert, der König will keine Socken sehen.",
        "Paket 17 hat geknurrt. Paket 18 hat Paket 17 gefressen. Wir gehen dort jetzt nur noch schleichend vorbei.",
        "24 Geschenke fehlen im Lager. In der Liste steht nur ein Buchstabe: K. Der König war es nicht. Er unterschreibt größer."),
    REMINDER("Dritte Mahnung", "K.",
        "Majestät, ich treibe seit Jahren Eure Schulden ein. Bezahlt habt Ihr mich in Socken. Ich habe Hufe.",
        "Ich nehme mir daher meinen Lohn selbst. Vorerst 24 Stück. Der Rest folgt, falls Ihr weich werdet.",
        "Mit frostigem Gruß, K. PS: Ich habe eine Liste. Es stehen nicht nur Könige darauf."),
    MARKET_TALK("Marktgerede, frisch notiert", "Balduin Beutel",
        "Der Punsch wird teurer. Die Frostbande kauft alles auf, was heiß ist. Für einen Frostkönig seltsam, oder?",
        "Nachts hört man eine Lok, aber keiner kennt den Fahrplan. Es heißt, sie fuhr einmal bis zu Klirrs Festung.",
        "Wer mir etwas abkauft, erfährt mehr. Das ist keine Erpressung, das ist Einzelhandel."),
    RENTAL_BOOK("Verleihbuch der Eisbahn", "Der Verleihwichtel",
        "Ein Paar, Größe 46, an einen großen Herrn mit Krone. Fährt gut. Kommt jeden Winter, immer allein.",
        "Er hat blaue Finger und behauptet, ihm sei nicht kalt. Dann hat er sich am Kakao die Hände gewärmt.",
        "Dieses Jahr kam er nicht. Seine Schlittschuhe stehen noch hier. In den Fundsachen liegt alles, nur keine Handschuhe.");

    private final String title;
    private final String author;
    private final String[] pages;

    Writing(String title, String author, String... pages) {
        this.title = title;
        this.author = author;
        this.pages = pages;
    }

    ItemStack item() {
        ItemStack item = new ItemStack(Material.WRITTEN_BOOK);
        item.editMeta(BookMeta.class, meta -> {
            meta.title(Component.text(title));
            meta.author(Component.text(author));
            meta.pages(Arrays.stream(pages).<Component>map(Component::text).toList());
        });
        return item;
    }
}
