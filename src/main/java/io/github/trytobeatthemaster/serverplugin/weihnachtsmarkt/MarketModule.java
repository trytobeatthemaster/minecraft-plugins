package io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt;

import io.github.trytobeatthemaster.serverplugin.Distance;
import io.github.trytobeatthemaster.serverplugin.Items;
import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Builder;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Figure;
import io.github.trytobeatthemaster.serverplugin.gebiet.RegionModule;
import io.github.trytobeatthemaster.serverplugin.geld.Purse;
import java.io.IOException;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Level;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;

/** Befehl /weihnachtsmarkt: Platz markieren, Villager bauen lassen, eröffnen und wieder abbauen. */
public final class MarketModule implements TabExecutor {

    private static final String PERMISSION = "weihnachtsmarkt.bauen";
    private static final int MARK_RANGE = 80;
    private static final int PREVIEW_INTERVAL = 5;
    private static final double AUDIENCE_DISTANCE = 120;
    private static final int TICKS_PER_LAYER = 4;
    private static final int FIREWORK_TICKS = 160;

    /** Was ein Spieler mit dem Bauplan in der Hand gerade anvisiert. */
    private record Preview(Location mark, Site.Check check) {
    }

    private final JavaPlugin plugin;
    private final NamespacedKey markerKey;
    private final MarketPlan plan = new MarketPlan();
    private final Treats treats;
    private final Prices prices = new Prices(Clock.systemDefaultZone());
    private final Counter counter;
    private final Consumer<Player> openAccount;
    private final Map<UUID, Preview> previews = new HashMap<>();
    private final BossBar bar = BossBar.bossBar(Component.empty(), 0, BossBar.Color.RED, BossBar.Overlay.NOTCHED_20);

    private RegionModule regions;
    private Site site;
    private Builder builder;
    private MarketLife life;
    private List<BlockData[]> before;
    private boolean preparing;
    private int layer;
    private int tick;
    private int buildTicks;
    private double startProgress;
    private int fireworksUntil;

    /** playing: Wer gerade in einem Spiel ist, kann nichts kaufen. openAccount: Klick auf die Taler-Kasse. */
    public MarketModule(JavaPlugin plugin, Purse purse, Consumer<Player> openAccount, Predicate<Player> playing) {
        this.plugin = plugin;
        this.openAccount = openAccount;
        markerKey = new NamespacedKey(plugin, "weihnachtsmarkt_bauplan");
        treats = new Treats(plugin);
        counter = new Counter(plugin, purse, playing, treats, prices);
        plugin.getServer().getPluginManager().registerEvents(new MarketListener(this, treats, counter), plugin);
        var command = plugin.getCommand("weihnachtsmarkt");
        command.setExecutor(this);
        command.setTabCompleter(this);
        site = Site.load(plugin);
        if (site != null) {
            resume();
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    public void setRegions(RegionModule regions) {
        this.regions = regions;
    }

    /** Warum hier noch kein Markt stehen darf, null wenn doch. */
    private String landProblem(CommandSender sender, World world, int x, int z) {
        return regions.objection(sender, world, x - MarketPlan.EXTENT, z - MarketPlan.EXTENT, x + MarketPlan.EXTENT, z + MarketPlan.EXTENT);
    }

    /** Nach Neustart oder Absturz dort weitermachen, wo es aufgehört hat. */
    private void resume() {
        switch (site.stage()) {
            case BUILDING -> startBuilding();
            case OPEN -> {
                // Setzt nur, was fehlt, etwa wenn die Welt vor dem Absturz nicht mehr gespeichert wurde
                new Builder(site, plan).finish();
                life = newLife();
            }
            case DISMANTLING -> startDismantling();
        }
    }

    /** Alle Figuren und Anzeigen wegnehmen. Der Markt selbst bleibt stehen. */
    public void disable() {
        hideBar();
        if (builder != null) {
            builder.release().forEach(Figure::remove);
        }
        if (life != null) {
            life.sleep();
        }
    }

    Site site() {
        return site;
    }

    private MarketLife newLife() {
        return new MarketLife(site, plan, treats, prices, counter, openAccount);
    }

    /** Wo der Markt steht, als Satz. Null, wenn es keinen gibt. */
    public String way(Player player) {
        if (site == null || site.stage() == Site.Stage.DISMANTLING) {
            return null;
        }
        if (isAtMarket(player)) {
            return "Du stehst mitten auf dem Weihnachtsmarkt.";
        }
        Location center = site.center();
        String place = " bei " + center.getBlockX() + " " + center.getBlockY() + " " + center.getBlockZ();
        String way = site.world().equals(player.getWorld())
            ? ", " + Distance.text(player.getLocation(), center.getBlockX(), center.getBlockZ())
            : SurvivalWorld.is(site.world()) ? " in der Oberwelt von Survival" : " in einer anderen Welt";
        return (life == null ? "Der Weihnachtsmarkt wird gerade gebaut," : "Der Weihnachtsmarkt steht") + place + way + ".";
    }

    /** Mitte des eröffneten Marktes, sonst null. */
    public Location middle() {
        return life == null ? null : site.at(0, 0, 0, 0);
    }

    /** Steht jemand auf dem eröffneten Markt? Dort bringt Verkaufen mehr. */
    public boolean isAtMarket(Player player) {
        return life != null && site.distance(player.getLocation()) <= MarketPlan.EXTENT + 4;
    }

    MarketLife life() {
        return life;
    }

    boolean isWorker(Entity entity) {
        return builder != null && builder.employs(entity);
    }

    // -------------------------------------------------------------------- Ablauf

    private void tick() {
        tick++;
        if (tick % PREVIEW_INTERVAL == 0) {
            Bukkit.getOnlinePlayers().forEach(this::preview);
        }
        if (builder != null) {
            build();
        } else if (before != null) {
            if (tick % TICKS_PER_LAYER == 0) {
                restoreLayer();
            }
        } else if (life != null) {
            life.tick();
            if (tick < fireworksUntil && tick % 12 == 0) {
                firework();
            }
        }
    }

    private void startBuilding() {
        site.keepLoaded(true);
        builder = new Builder(site, plan);
        buildTicks = 0;
        startProgress = builder.progress();
    }

    private void build() {
        buildTicks++;
        boolean done = builder.tick();
        double progress = builder.progress();
        if (tick % 5 == 0) {
            bar.progress((float) Math.clamp(progress, 0, 1));
            bar.name(Component.text("Weihnachtsmarkt ", NamedTextColor.GOLD, TextDecoration.BOLD)
                .append(Component.text((int) (progress * 100) + " %", NamedTextColor.WHITE))
                .append(Component.text("  ·  " + builder.activity() + remaining(progress), NamedTextColor.GRAY)
                    .decoration(TextDecoration.BOLD, false)));
            showBar();
        }
        if (done) {
            open();
        }
    }

    private String remaining(double progress) {
        double made = progress - startProgress;
        if (buildTicks < 100 || made < 0.02) {
            return "";
        }
        int seconds = (int) Math.ceil(buildTicks / made * (1 - progress) / 20);
        return "  ·  noch ca. " + seconds / 60 + ":" + String.format("%02d", seconds % 60);
    }

    private void showBar() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (site.distance(player.getLocation()) < AUDIENCE_DISTANCE) {
                player.showBossBar(bar);
            } else {
                player.hideBossBar(bar);
            }
        }
    }

    private void hideBar() {
        Bukkit.getOnlinePlayers().forEach(player -> player.hideBossBar(bar));
    }

    private void open() {
        List<Figure> crew = builder.release();
        builder = null;
        site.setStage(Site.Stage.OPEN);
        site.keepLoaded(false);
        hideBar();
        life = newLife();
        life.welcome(crew);
        fireworksUntil = tick + FIREWORK_TICKS;
        Location center = site.center();
        Bukkit.broadcast(prefix().append(Component.text("Der Weihnachtsmarkt ist eröffnet! ", NamedTextColor.GREEN))
            .append(Component.text("Er steht bei " + center.getBlockX() + " " + center.getBlockY() + " " + center.getBlockZ()
                + ". Rechtsklick auf die Verkäufer, das Karussell und den Weihnachtsmann.", NamedTextColor.WHITE)));
        for (Player player : site.world().getPlayers()) {
            if (site.distance(player.getLocation()) < AUDIENCE_DISTANCE) {
                player.showTitle(Title.title(Component.text("Weihnachtsmarkt", NamedTextColor.GOLD),
                    Component.text("ist eröffnet!", NamedTextColor.RED)));
                player.playSound(player, Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.BLOCKS, 0.8f, 1);
            }
        }
    }

    private void firework() {
        var random = ThreadLocalRandom.current();
        double angle = random.nextDouble(2 * Math.PI);
        Location spot = site.at(Math.cos(angle) * 21, 9, Math.sin(angle) * 21, 0);
        if (!spot.isChunkLoaded()) {
            return;
        }
        Color[] colors = {Color.RED, Color.LIME, Color.YELLOW, Color.AQUA, Color.WHITE};
        site.world().spawn(spot, Firework.class, rocket -> {
            var meta = rocket.getFireworkMeta();
            meta.setPower(1);
            meta.addEffect(FireworkEffect.builder().with(random.nextBoolean() ? FireworkEffect.Type.STAR : FireworkEffect.Type.BALL_LARGE)
                .withColor(colors[random.nextInt(colors.length)]).withFade(Color.WHITE).withFlicker().withTrail().build());
            rocket.setFireworkMeta(meta);
            rocket.setPersistent(false);
        });
    }

    // -------------------------------------------------------------------- Abbau

    private void startDismantling() {
        if (builder != null) {
            builder.release().forEach(Figure::remove);
            builder = null;
        }
        if (life != null) {
            life.sleep();
            life = null;
        }
        hideBar();
        preparing = true;
        site.setStage(Site.Stage.DISMANTLING);
        site.keepLoaded(true);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            List<BlockData[]> loaded = null;
            try {
                loaded = site.readBefore();
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Alter Zustand des Platzes nicht lesbar, der Markt bleibt stehen", e);
            }
            List<BlockData[]> result = loaded;
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    preparing = false;
                    before = result;
                    if (result == null) {
                        site.setStage(Site.Stage.OPEN);
                        site.keepLoaded(false);
                        life = newLife();
                    } else {
                        layer = result.size() - 1;
                    }
                });
            }
        });
    }

    /** Schicht für Schicht von oben nach unten wieder die alte Landschaft. */
    private void restoreLayer() {
        boolean changed = false;
        while (!changed && layer >= 0) {
            BlockData[] cells = before.get(layer);
            boolean aboveMarket = layer > Site.DEPTH + MarketPlan.TOP;
            for (int i = 0; i < cells.length; i++) {
                // Über dem Markt nur Bäume zurücksetzen, dort könnte inzwischen etwas anderes schweben
                if (aboveMarket && cells[i].getMaterial().isAir()) {
                    continue;
                }
                Block block = site.blockBefore(layer, i);
                if (!block.getBlockData().equals(cells[i])) {
                    if (i % 7 == 0) {
                        site.world().spawnParticle(Particle.CLOUD, block.getLocation().add(0.5, 0.5, 0.5), 1, 0.3, 0.3, 0.3, 0.01);
                    }
                    block.setBlockData(cells[i], false);
                    if (cells[i].getMaterial().isSolid()) {
                        Builder.liftPlayers(site, block);
                    }
                    changed = true;
                }
            }
            layer--;
        }
        if (layer < 0) {
            site.keepLoaded(false);
            site.forget();
            site = null;
            before = null;
            Bukkit.broadcast(prefix().append(Component.text("Der Weihnachtsmarkt ist abgebaut, alles sieht aus wie vorher.",
                NamedTextColor.WHITE)));
        }
    }

    // ------------------------------------------------------------------- Bauplan

    boolean isMarker(ItemStack item) {
        return item.getPersistentDataContainer().has(markerKey);
    }

    private void giveMarker(Player player) {
        ItemStack marker = Items.named(new ItemStack(Material.PAPER), "Bauplan: Weihnachtsmarkt",
            "Platz anvisieren, dann Rechtsklick");
        marker.editMeta(meta -> {
            meta.setEnchantmentGlintOverride(true);
            meta.setMaxStackSize(1);
            meta.getPersistentDataContainer().set(markerKey, PersistentDataType.BOOLEAN, true);
        });
        if (player.getInventory().addItem(marker).isEmpty()) {
            tell(player, "Hier ist dein Bauplan. Nimm ihn in die Hand, schau auf den Platz und mach einen Rechtsklick.");
        } else {
            tell(player, "Dein Inventar ist voll.");
        }
    }

    /** Zeigt, wo der Markt hinkäme: grün passt, rot passt nicht. */
    private void preview(Player player) {
        if (!isMarker(player.getInventory().getItemInMainHand()) || !player.hasPermission(PERMISSION)) {
            previews.remove(player.getUniqueId());
            return;
        }
        if (site != null || preparing) {
            player.sendActionBar(Component.text("Es gibt schon einen Weihnachtsmarkt.", NamedTextColor.RED));
            return;
        }
        RayTraceResult hit = player.rayTraceBlocks(MARK_RANGE, FluidCollisionMode.ALWAYS);
        if (hit == null || hit.getHitBlock() == null) {
            previews.remove(player.getUniqueId());
            player.sendActionBar(Component.text("Schau auf den Boden, wo der Markt hin soll.", NamedTextColor.YELLOW));
            return;
        }
        Location mark = hit.getHitBlock().getLocation();
        Preview shown = previews.get(player.getUniqueId());
        if (shown == null || !shown.mark().equals(mark)) {
            Site.Check check = Site.check(mark);
            String land = landProblem(player, mark.getWorld(), mark.getBlockX(), mark.getBlockZ());
            shown = new Preview(mark, land == null ? check : new Site.Check(check.floor(), land));
            previews.put(player.getUniqueId(), shown);
        }
        boolean fits = shown.check().fits();
        player.sendActionBar(fits
            ? Component.text("Rechtsklick: Hier den Weihnachtsmarkt bauen", NamedTextColor.GREEN)
            : Component.text(shown.check().problem(), NamedTextColor.RED));
        outline(player, mark, shown.check().floor(), fits);
    }

    private static void outline(Player player, Location mark, int floor, boolean fits) {
        var dust = new Particle.DustOptions(fits ? Color.LIME : Color.RED, 2);
        double y = (fits ? floor : mark.getY()) + 1.3;
        double x = mark.getX() + 0.5;
        double z = mark.getZ() + 0.5;
        double reach = MarketPlan.EXTENT + 0.5;
        for (double side = -reach; side <= reach; side += 1.75) {
            dot(player, x + side, y, z - reach, dust);
            dot(player, x + side, y, z + reach, dust);
            dot(player, x - reach, y, z + side, dust);
            dot(player, x + reach, y, z + side, dust);
        }
        // Der große Baum als Anhaltspunkt für die Mitte
        for (double height = 0; height < 20; height += 1.5) {
            double radius = 5 * (1 - height / 20);
            for (int i = 0; i < 4; i++) {
                double angle = height * 0.9 + i * Math.PI / 2;
                dot(player, x + Math.cos(angle) * radius, y + height, z + Math.sin(angle) * radius, dust);
            }
        }
    }

    private static void dot(Player player, double x, double y, double z, Particle.DustOptions dust) {
        player.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, dust, true);
    }

    void placeMarker(Player player) {
        if (!player.hasPermission(PERMISSION)) {
            tell(player, "Nur Admins können den Weihnachtsmarkt bauen lassen.");
            return;
        }
        RayTraceResult hit = player.rayTraceBlocks(MARK_RANGE, FluidCollisionMode.ALWAYS);
        if (hit == null || hit.getHitBlock() == null) {
            tell(player, "Schau auf den Boden, wo der Markt hin soll.");
        } else if (start(player, hit.getHitBlock().getLocation())) {
            player.getInventory().setItemInMainHand(null);
        }
    }

    private boolean start(CommandSender sender, Location mark) {
        if (preparing || site != null) {
            tell(sender, "Es gibt schon einen Weihnachtsmarkt. Abbauen geht mit /weihnachtsmarkt abbauen");
            return false;
        }
        if (Site.hasRecord(plugin)) {
            tell(sender, "Die Aufzeichnung des letzten Marktes ist nicht lesbar, bitte erst das Server-Log prüfen.");
            return false;
        }
        String land = landProblem(sender, mark.getWorld(), mark.getBlockX(), mark.getBlockZ());
        if (land != null) {
            tell(sender, land + ".");
            return false;
        }
        Site.Check check = Site.check(mark);
        if (!check.fits()) {
            tell(sender, check.problem() + ".");
            return false;
        }
        preparing = true;
        Site.create(plugin, mark, check.floor(), created -> {
            preparing = false;
            if (created == null) {
                tell(sender, "Der Platz ließ sich nicht sichern, deshalb wird nicht gebaut.");
                return;
            }
            site = created;
            startBuilding();
            regions.built(sender, mark.getWorld(), mark.getBlockX(), mark.getBlockZ(), 1);
            Bukkit.broadcast(prefix().append(Component.text("Die Villager bauen einen Weihnachtsmarkt bei "
                + mark.getBlockX() + " " + (check.floor() + 1) + " " + mark.getBlockZ() + ". Komm zuschauen!", NamedTextColor.WHITE)));
        });
        return true;
    }

    // ------------------------------------------------------------------- Befehl

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            String way = sender instanceof Player player ? way(player) : null;
            tell(sender, way == null ? "Es steht noch kein Weihnachtsmarkt. Admins können hier einen bauen lassen." : way);
            return true;
        }
        String action = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "" -> {
                if (sender instanceof Player player && way(player) != null) {
                    tell(sender, way(player));
                } else if (sender instanceof Player player) {
                    giveMarker(player);
                } else {
                    tell(sender, "Den Bauplan gibt es nur im Spiel. Sonst: /weihnachtsmarkt hier <x> <y> <z>");
                }
            }
            case "hier" -> {
                Location mark = markFrom(sender, args);
                if (mark == null) {
                    return false;
                }
                start(sender, mark);
            }
            case "sofort" -> {
                if (builder == null) {
                    tell(sender, "Gerade wird nicht gebaut.");
                } else {
                    builder.finish();
                }
            }
            case "abbauen" -> {
                if (site == null) {
                    tell(sender, "Es gibt gerade keinen Weihnachtsmarkt.");
                } else if (preparing || before != null) {
                    tell(sender, "Der Markt wird schon abgebaut.");
                } else {
                    startDismantling();
                    tell(sender, "Der Markt wird abgebaut.");
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static Location markFrom(CommandSender sender, String[] args) {
        if (args.length == 4) {
            try {
                return new Location(sender instanceof Player player ? player.getWorld() : SurvivalWorld.world(),
                    Integer.parseInt(args[1]), Integer.parseInt(args[2]), Integer.parseInt(args[3]));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return args.length == 1 && sender instanceof Player player ? player.getLocation() : null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length == 1 && sender.hasPermission(PERMISSION)
            ? List.of("hier", "sofort", "abbauen").stream()
                .filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT))).toList()
            : List.of();
    }

    private static Component prefix() {
        return Component.text("🎄 ", NamedTextColor.GREEN);
    }

    private static void tell(CommandSender receiver, String text) {
        receiver.sendMessage(prefix().append(Component.text(text, NamedTextColor.WHITE)));
    }
}
