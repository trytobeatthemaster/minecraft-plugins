package io.github.trytobeatthemaster.serverplugin.hausbau;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Häuser, die schon irgendwo stehen, müssen nach jeder Änderung am Generator Block für Block wieder herauskommen. Sonst
 * erkennt sie niemand mehr und sie lassen sich nicht weiter ausbauen. Die Prüfsummen in {@code hausbau/bekannt.txt} stammen
 * aus ca1fa04, dem Stand vor den Hinterzimmern.
 *
 * <p>Schlägt der Test fehl, ist fast immer die Änderung falsch: Neues kommt als Angabe in {@link Commission}, die alten
 * Aufträgen fehlt. Was der Generator jetzt liefert, liegt danach in build/hausbau-bekannt.txt.
 */
class KnownHousesTest {

    private static final int RANDOM_LOTS = 260;

    @Test
    void housesAlreadyBuiltStayTheSame() throws IOException {
        List<String> known;
        try (InputStream stream = KnownHousesTest.class.getResourceAsStream("/hausbau/bekannt.txt")) {
            known = new String(stream.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
        List<String> now = houses().stream().parallel().map(order -> name(order) + " " + House.plan(order).map(KnownHousesTest::sum).orElse("kein Platz")).toList();
        if (!known.equals(now)) {
            Files.write(Path.of("build", "hausbau-bekannt.txt"), now);
        }
        assertEquals(known.size(), now.size());
        for (int i = 0; i < now.size(); i++) {
            assertEquals(known.get(i), now.get(i), "Auftrag " + i);
        }
    }

    /** Zufällige Grundstücke, auch schräge und am Hang, und jeder Zweck in jedem Stil auf drei Stufen. */
    private static List<Commission> houses() {
        List<Commission> orders = new ArrayList<>();
        for (long seed = 0; seed < RANDOM_LOTS; seed++) {
            orders.add(HouseTest.commission(seed));
        }
        for (Style style : Style.values()) {
            for (Purpose purpose : Purpose.values()) {
                int wealth = 1 + (style.ordinal() + purpose.ordinal()) % 5;
                for (int stage = 1; stage <= Commission.STAGES; stage += 2) {
                    orders.add(new Commission(HouseTest.standard(purpose, wealth), purpose, style, wealth, stage, 1000 + purpose.ordinal()));
                }
            }
        }
        return orders;
    }

    private static String name(Commission order) {
        return order.style().id() + " " + order.purpose().id() + " " + order.wealth() + " " + order.stage() + " " + order.seed();
    }

    /** Alle Blöcke in Baureihenfolge und alle Stellen, an die sich Bewohner halten. */
    private static String sum(House house) {
        StringBuilder text = new StringBuilder();
        house.steps().forEach(step -> append(text.append(step.phase()).append(step.part()), step.pos()).append(step.block()).append('\n'));
        for (List<Pos> spots : List.of(house.beds(), house.workplaces(), house.stores(), house.doors())) {
            spots.forEach(pos -> append(text, pos));
            text.append('\n');
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.toString().getBytes(StandardCharsets.UTF_8));
            return house.steps().size() + " " + HexFormat.of().formatHex(hash, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static StringBuilder append(StringBuilder text, Pos pos) {
        return text.append(' ').append(pos.x()).append(' ').append(pos.y()).append(' ').append(pos.z()).append(' ');
    }
}
