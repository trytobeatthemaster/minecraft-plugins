package io.github.trytobeatthemaster.serverplugin;

import com.sun.management.OperatingSystemMXBean;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.plugin.java.JavaPlugin;

/** Befehl /free: freier Arbeitsspeicher, Auslastung der CPU und wie flüssig der Server läuft. */
final class FreeCommand implements TabExecutor {

    private static final int SAMPLE_TICKS = 60;
    private static final int TICK_MILLIS = 50;
    private static final Path LINUX_MEMORY = Path.of("/proc/meminfo");

    /** cpu und process von 0 bis 1, negativ solange noch nichts gemessen ist. */
    private record Sample(double cpu, double process, long machineFree, long machineTotal) {
    }

    private final Server server;
    private final OperatingSystemMXBean system =
        (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
    private volatile Sample sample;

    FreeCommand(JavaPlugin plugin) {
        server = plugin.getServer();
        sample = measure();
        // Die CPU-Werte gelten immer seit der letzten Abfrage. Ohne festen Takt wären sie ein Mittel über Stunden
        server.getScheduler().runTaskTimerAsynchronously(plugin, () -> sample = measure(), SAMPLE_TICKS, SAMPLE_TICKS);
        var command = plugin.getCommand("free");
        command.setExecutor(this);
        command.setTabCompleter(this);
    }

    private Sample measure() {
        return new Sample(system.getCpuLoad(), system.getProcessCpuLoad(), machineFree(), system.getTotalMemorySize());
    }

    /** Linux zählt den Zwischenspeicher für Dateien nicht als frei, obwohl er jederzeit hergegeben wird. */
    private long machineFree() {
        if (Files.isReadable(LINUX_MEMORY)) {
            try {
                for (String line : Files.readAllLines(LINUX_MEMORY)) {
                    if (line.startsWith("MemAvailable:")) {
                        long available = Long.parseLong(line.replaceAll("\\D", "")) * 1024;
                        return Math.min(available, system.getTotalMemorySize());
                    }
                }
            } catch (IOException | NumberFormatException e) {
                // Dann eben der gröbere Wert von Java
            }
        }
        return system.getFreeMemorySize();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Sample now = sample;
        Runtime runtime = Runtime.getRuntime();
        long max = runtime.maxMemory();
        long used = runtime.totalMemory() - runtime.freeMemory();
        sender.sendMessage(Component.text("⚡ Leistung des Servers", NamedTextColor.GOLD));
        sender.sendMessage(memory("RAM Minecraft", max - used, max));
        sender.sendMessage(memory("RAM Rechner", now.machineFree, now.machineTotal));
        sender.sendMessage(cpu("CPU Minecraft", now.process));
        sender.sendMessage(cpu("CPU gesamt", now.cpu));
        sender.sendMessage(speed());
        int chunks = server.getWorlds().stream().mapToInt(World::getChunkCount).sum();
        int entities = server.getWorlds().stream().mapToInt(World::getEntityCount).sum();
        sender.sendMessage(name("Geladen").append(white(server.getOnlinePlayers().size() + " Spieler, " + chunks
            + " Chunks, " + entities + " Entities")));
        return true;
    }

    private Component speed() {
        double[] tps = server.getTPS();
        double millis = server.getAverageTickTime();
        return name("TPS").append(tps(tps[0])).append(gray(" (1 min), ")).append(tps(tps[1])).append(gray(" (5 min), "))
            .append(tps(tps[2])).append(gray(" (15 min), ein Tick dauert "))
            .append(Component.text(Gauge.number(millis) + " ms", Gauge.load(millis / TICK_MILLIS)))
            .append(gray(" von " + TICK_MILLIS));
    }

    private static Component tps(double tps) {
        // Nach einem Hänger holt der Server auf und liegt kurz über 20
        return Component.text(Gauge.number(Math.min(20, tps)), Gauge.tps(tps));
    }

    private static Component memory(String name, long free, long total) {
        return name(name).append(Gauge.bar(1 - (double) free / total))
            .append(white("  " + Gauge.gigabytes(free) + " frei")).append(gray(" von " + Gauge.gigabytes(total)));
    }

    private static Component cpu(String name, double share) {
        return name(name).append(share < 0 ? gray("wird noch gemessen") : Gauge.bar(share));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }

    private static Component name(String name) {
        return gray(name + ": ");
    }

    private static Component gray(String text) {
        return Component.text(text, NamedTextColor.GRAY);
    }

    private static Component white(String text) {
        return Component.text(text, NamedTextColor.WHITE);
    }
}
