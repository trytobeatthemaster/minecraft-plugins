package io.github.trytobeatthemaster.serverplugin.siedlung.rat;

import io.github.trytobeatthemaster.serverplugin.siedlung.Props;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts.Note;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Bulletin;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Citizen;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Folk;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Plot;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Realm;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;

/** Der Aushang neben der Glocke, als Buch zum Lesen, und die Pflöcke auf den Plätzen, über die der Rat als Nächstes abstimmt. */
public final class NoticeBoard {

    /** So viele Zeichen passen sicher auf eine Seite */
    private static final int PAGE = 190;

    private final Realm realm;
    private final Folk folk;
    private final IntSupplier shown;
    private final Supplier<List<Note>> changes;
    private final Props board;
    private final Props pegs;
    private Entity button;

    /** @param shown der letzte Tag, von dem schon alles in der Welt zu sehen ist */
    public NoticeBoard(Realm realm, Folk folk, IntSupplier shown, NamespacedKey key, Supplier<List<Note>> changes) {
        this.changes = changes;
        this.realm = realm;
        this.folk = folk;
        this.shown = shown;
        board = new Props(key);
        pegs = new Props(key);
    }

    // --------------------------------------------------------------- Anzeige

    /** @param foot Platz des Aushangs, null solange dort nichts geladen ist */
    public void show(Township town, Location foot) {
        if (foot == null) {
            board.clear();
            button = null;
        } else {
            String headline = headline(town);
            board.show(foot + headline, () -> build(town, foot, headline));
        }
        List<Location> spots = Bulletin.agenda(realm, town.id(), folk).stream().flatMap(motion -> motion.pegs().stream())
            .map(peg -> spot(town, peg)).filter(Objects::nonNull).toList();
        if (spots.isEmpty()) {
            pegs.clear();
        } else {
            pegs.show(spots.toString(), () -> spots.forEach(this::peg));
        }
    }

    private void build(Township town, Location foot, String headline) {
        Location corner = foot.clone().subtract(0.5, 0, 0.5);
        props(corner);
        board.text(foot.clone().add(0, 2.15, 0), Component.text("Aushang von " + town.town().name(), NamedTextColor.GOLD)
            .appendNewline().append(Component.text(headline, NamedTextColor.WHITE))
            .appendNewline().append(Component.text("Klick: lesen", NamedTextColor.GRAY)), 0.6);
        button = board.button(foot, 1.3, 2.1);
    }

    private void props(Location corner) {
        board.block(corner.clone().add(-0.05, 0, 0.42), Material.SPRUCE_LOG.createBlockData(), 0.16, 2, 0.16);
        board.block(corner.clone().add(0.89, 0, 0.42), Material.SPRUCE_LOG.createBlockData(), 0.16, 2, 0.16);
        board.block(corner.clone().add(0.05, 0.85, 0.46), Material.STRIPPED_SPRUCE_WOOD.createBlockData(), 0.9, 1, 0.08);
        board.block(corner.clone().add(0.2, 1.05, 0.44), Material.SMOOTH_QUARTZ.createBlockData(), 0.35, 0.5, 0.12);
        board.block(corner.clone().add(0.62, 1.25, 0.44), Material.SMOOTH_QUARTZ.createBlockData(), 0.2, 0.3, 0.12);
    }

    private static Location spot(Township town, Plot plot) {
        return plot.x() == 0 && plot.z() == 0 ? null
            : town.ground(town.town().worldX(plot.x()) + 0.5, town.town().worldZ(plot.z()) + 0.5);
    }

    private void peg(Location foot) {
        pegs.block(foot.clone().subtract(0.08, 0, 0.08), Material.STRIPPED_SPRUCE_LOG.createBlockData(), 0.16, 1.1, 0.16);
        pegs.block(foot.clone().add(0.08, 0.75, -0.03), Material.RED_WOOL.createBlockData(), 0.4, 0.28, 0.05);
        pegs.text(foot.clone().add(0, 1.3, 0), Component.text("Darüber stimmt der Rat ab", NamedTextColor.GRAY), 0.5);
    }

    public boolean isButton(Entity entity) {
        return button != null && button.equals(entity);
    }

    public void clear() {
        board.clear();
        pegs.clear();
        button = null;
    }

    // ------------------------------------------------------------------ Text

    private String headline(Township town) {
        if (!town.settlement().grows()) {
            return "Gerade ist Baupause.";
        }
        return Bulletin.underway(realm, town.id()).stream().findFirst().map(NoticeBoard::progress)
            .orElse("Gerade wird nichts gebaut.");
    }

    private static String progress(Bulletin.Building site) {
        return upper(site.what()) + (site.collecting() ? ": Material wird gesammelt"
            : ": " + Math.round(site.share() * 100) + " Prozent fertig");
    }

    static String upper(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    /** Alles vom Aushang, je Abschnitt eine Überschrift und ein paar Sätze. */
    public List<Section> sections(Township town) {
        List<Section> sections = new ArrayList<>();
        List<String> building = new ArrayList<>();
        if (!town.settlement().grows()) {
            building.add("Gerade ist Baupause, der Alltag geht weiter.");
        }
        for (Bulletin.Building site : Bulletin.underway(realm, town.id())) {
            building.add(progress(site) + "." + (site.why().isEmpty() ? "" : " " + site.why()));
        }
        sections.add(new Section("Was gebaut wird", building.isEmpty() ? List.of("Gerade nichts. Der Rat überlegt noch.") : building));
        List<String> missing = Bulletin.needs(realm, town.id()).stream().filter(need -> need.missing() > 0)
            .map(need -> (need.missing() == 1 ? "eine Last " : need.missing() + " Lasten ") + need.good().title()).toList();
        if (!missing.isEmpty()) {
            sections.add(new Section("Was noch fehlt", List.of("Baustelle: " + Bulletin.gathering(realm, town.id()) + ": "
                + String.join(", ", missing) + ". Bringen kannst du es am Lager.")));
        }
        List<String> motions = Bulletin.agenda(realm, town.id(), folk).stream()
            .map(motion -> (motion.speaker().isEmpty() ? "Der Ort" : motion.speaker()) + " möchte " + motion.what() + "."
                + (motion.why().isEmpty() ? "" : " " + motion.why())).toList();
        if (!motions.isEmpty()) {
            sections.add(new Section("Nächster Rat", motions));
        }
        List<String> latestChanges = changes.get().reversed().stream().limit(3).map(Note::line).toList();
        if (!latestChanges.isEmpty()) {
            sections.add(new Section("Was wir anders planen", latestChanges));
        }
        if (!town.page().posters.isEmpty()) {
            sections.add(new Section("Letzter Rat", List.of(town.page().posters.getFirst())));
        }
        List<String> latest = Bulletin.latest(town.settlement(), shown.getAsInt());
        if (!latest.isEmpty()) {
            sections.add(new Section("Aus der Chronik", latest));
        }
        String people = town.settlement().citizens().stream().map(Citizen::id).map(folk::mind).filter(Objects::nonNull)
            .map(mind -> mind.title() + (town.page().bodies.containsKey(mind.id()) ? "" : " (noch unterwegs)"))
            .collect(Collectors.joining("\n"));
        sections.add(new Section("Wer hier wohnt", List.of(people)));
        return sections;
    }

    public record Section(String title, List<String> lines) {
    }

    public Book book(Township town) {
        List<Component> pages = new ArrayList<>();
        pages.add(Component.text(town.town().name(), NamedTextColor.DARK_BLUE, TextDecoration.BOLD).appendNewline()
            .append(Component.text(upper(town.settlement().rank().title()) + " mit " + town.settlement().heads() + " Leuten und "
                + town.settlement().buildings().stream().filter(building -> building.x() != 0 || building.z() != 0).count() + " Bauten",
                NamedTextColor.BLACK)).appendNewline().appendNewline()
            .append(Component.text(headline(town), NamedTextColor.BLACK)));
        for (Section section : sections(town)) {
            for (String part : split(String.join("\n\n", section.lines()), PAGE)) {
                pages.add(Component.text(section.title(), NamedTextColor.DARK_GREEN, TextDecoration.BOLD).appendNewline()
                    .append(Component.text(part, NamedTextColor.BLACK).decoration(TextDecoration.BOLD, false)));
            }
        }
        return Book.book(Component.text("Aushang"), Component.text(town.town().name()), pages);
    }

    /** Teilt lange Texte an Wortgrenzen auf mehrere Seiten. */
    static List<String> split(String text, int most) {
        List<String> parts = new ArrayList<>();
        String rest = text.strip();
        while (rest.length() > most) {
            int end = Math.max(rest.lastIndexOf('\n', most), rest.lastIndexOf(' ', most));
            end = end < most / 2 ? most : end;
            parts.add(rest.substring(0, end).strip());
            rest = rest.substring(end).strip();
        }
        if (!rest.isEmpty()) {
            parts.add(rest);
        }
        return parts;
    }
}
