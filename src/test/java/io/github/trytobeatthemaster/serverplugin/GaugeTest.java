package io.github.trytobeatthemaster.serverplugin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.Test;

class GaugeTest {

    @Test
    void barKeepsItsWidthAndCapsOddReadings() {
        assertEquals("|".repeat(20) + " 0 %", plain(Gauge.bar(-0.1)));
        assertEquals("|".repeat(20) + " 50 %", plain(Gauge.bar(0.5)));
        assertEquals("|".repeat(20) + " 100 %", plain(Gauge.bar(1.2)));
    }

    @Test
    void colorsWarnInTime() {
        assertEquals(NamedTextColor.GREEN, Gauge.load(0.5));
        assertEquals(NamedTextColor.YELLOW, Gauge.load(0.8));
        assertEquals(NamedTextColor.RED, Gauge.load(0.95));
        assertEquals(NamedTextColor.GREEN, Gauge.tps(20));
        assertEquals(NamedTextColor.YELLOW, Gauge.tps(16));
        assertEquals(NamedTextColor.RED, Gauge.tps(9));
    }

    @Test
    void writesGigabytesTheGermanWay() {
        assertEquals("1,5 GB", Gauge.gigabytes(1536L << 20));
    }

    private static String plain(Component component) {
        StringBuilder text = new StringBuilder(component instanceof TextComponent own ? own.content() : "");
        component.children().forEach(child -> text.append(plain(child)));
        return text.toString();
    }
}
