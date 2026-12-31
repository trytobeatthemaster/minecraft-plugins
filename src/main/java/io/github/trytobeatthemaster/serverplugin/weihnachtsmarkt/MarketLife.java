package io.github.trytobeatthemaster.serverplugin.weihnachtsmarkt;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Figure;
import io.github.trytobeatthemaster.serverplugin.geld.Taler;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Display;
import org.bukkit.entity.Donkey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Das Leben auf dem fertigen Markt: Verkäufer, Besucher, Chor, Karussell, Pyramide, Eisläufer und Krippe.
 * Alle Figuren gibt es nur, solange jemand in der Nähe ist, und sie werden nie gespeichert.
 */
final class MarketLife {

    private static final double WAKE_DISTANCE = 80;
    private static final double SLEEP_DISTANCE = 100;
    private static final int VISITORS = 14;
    private static final int HORSES = 6;
    private static final double HORSE_RADIUS = 3.1;
    private static final double CAROUSEL_SPEED = 0.028;
    private static final double PYRAMID_SPEED = 0.02;
    private static final int BLADES = 8;

    /** Fährt auf einer Kreisbahn um einen Mittelpunkt. */
    private record Orbit(Figure figure, Pos center, double radius, double y, double speed, double phase, double bounce) {
    }

    private static final class Visitor {
        final Figure figure;
        int pause;

        Visitor(Figure figure) {
            this.figure = figure;
            this.pause = ThreadLocalRandom.current().nextInt(20, 100);
        }
    }

    private final Site site;
    private final MarketPlan plan;
    private final Treats treats;
    private final Prices prices;
    private final Counter counter;
    private final Consumer<Player> openAccount;
    private final List<Visitor> visitors = new ArrayList<>();
    private final List<Orbit> orbits = new ArrayList<>();
    private final List<Figure> choir = new ArrayList<>();
    private final List<Figure> statues = new ArrayList<>();
    private final List<BlockDisplay> poles = new ArrayList<>();
    private final List<BlockDisplay> blades = new ArrayList<>();
    private final List<Entity> decorations = new ArrayList<>();
    private final Map<UUID, Goods> sellers = new HashMap<>();
    private final Map<UUID, Entity> horses = new HashMap<>();
    private final Map<Goods, TextDisplay> priceTags = new EnumMap<>(Goods.class);
    private final List<TextDisplay> boards = new ArrayList<>();
    private final Set<UUID> cashiers = new HashSet<>();
    private UUID santa;
    private boolean awake;
    private int tick;

    MarketLife(Site site, MarketPlan plan, Treats treats, Prices prices, Counter counter, Consumer<Player> openAccount) {
        this.site = site;
        this.plan = plan;
        this.treats = treats;
        this.prices = prices;
        this.counter = counter;
        this.openAccount = openAccount;
    }

    /** Der Bautrupp hat Feierabend und bummelt los. */
    void welcome(List<Figure> crew) {
        crew.forEach(figure -> visitors.add(new Visitor(figure)));
    }

    void tick() {
        tick++;
        if (tick % 20 == 1) {
            double nearest = site.world().getPlayers().stream().mapToDouble(player -> site.distance(player.getLocation()))
                .min().orElse(Double.POSITIVE_INFINITY);
            boolean lost = visitors.stream().anyMatch(visitor -> visitor.figure.isGone())
                || statues.stream().anyMatch(Figure::isGone) || orbits.stream().anyMatch(orbit -> orbit.figure().isGone());
            if (awake && (nearest > SLEEP_DISTANCE || lost || !site.isLoaded())) {
                sleep();
            } else if (!awake && nearest < WAKE_DISTANCE && site.isLoaded()) {
                wake();
            }
        }
        if (awake) {
            visitors.forEach(this::stroll);
            turn();
            sing();
            if (tick % 4 == 0) {
                snow();
            }
            if (tick % 20 == 0) {
                showPrices();
            }
        }
    }

    // ------------------------------------------------------------ Kommen und Gehen

    private void wake() {
        awake = true;
        for (int i = visitors.size(); i < VISITORS; i++) {
            Pos spot = randomSpot();
            visitors.add(new Visitor(Figure.villager(site, spot.x(), 1, spot.z(), 0, i % 4 == 0, 1,
                i % 3 == 0 ? Material.GREEN_WOOL : Material.RED_WOOL)));
        }
        sellers();
        carousel();
        pyramid();
        crib();
        choir();
        skaters();
        santa();
        plan.signs().forEach(this::sign);
        boards();
        showPrices();
    }

    void sleep() {
        awake = false;
        visitors.forEach(visitor -> visitor.figure.remove());
        orbits.forEach(orbit -> orbit.figure().remove());
        choir.forEach(Figure::remove);
        statues.forEach(Figure::remove);
        poles.forEach(Entity::remove);
        blades.forEach(Entity::remove);
        decorations.forEach(Entity::remove);
        visitors.clear();
        orbits.clear();
        choir.clear();
        statues.clear();
        poles.clear();
        blades.clear();
        decorations.clear();
        sellers.clear();
        horses.clear();
        priceTags.clear();
        boards.clear();
        cashiers.clear();
        santa = null;
    }

    private void sellers() {
        for (MarketPlan.Stall stall : plan.stalls()) {
            Figure figure = statue(stall.seller().x(), 1, stall.seller().z(), stall.turns() * 90, false, 1, Material.RED_WOOL);
            sellers.put(figure.body().getUniqueId(), stall.goods());
            // Vorn am Tresen, einen halben Block vor der Mitte seiner Blöcke
            priceTags.put(stall.goods(), front(stall.seller(), 2.56, 1.3, stall.turns(), 0.9f));
        }
    }

    private Figure statue(double x, double y, double z, float yaw, boolean child, double scale, Material hat) {
        Figure figure = Figure.villager(site, x, y, z, yaw, child, scale, hat);
        statues.add(figure);
        return figure;
    }

    private void carousel() {
        Color[] colors = {Color.RED, Color.WHITE, Color.GREEN, Color.fromRGB(0xE0B030), Color.fromRGB(0x3060D0), Color.fromRGB(0xD050A0)};
        Horse.Color[] coats = {Horse.Color.WHITE, Horse.Color.BROWN, Horse.Color.CREAMY, Horse.Color.BLACK, Horse.Color.WHITE, Horse.Color.CHESTNUT};
        for (int i = 0; i < HORSES; i++) {
            int index = i;
            Figure figure = Figure.animal(site, Horse.class, MarketPlan.CAROUSEL.x(), 1, MarketPlan.CAROUSEL.z(), 0, horse -> {
                horse.setAdult();
                horse.setColor(coats[index]);
                horse.setStyle(Horse.Style.NONE);
                ItemStack armor = new ItemStack(Material.LEATHER_HORSE_ARMOR);
                armor.editMeta(LeatherArmorMeta.class, meta -> meta.setColor(colors[index]));
                horse.getInventory().setArmor(armor);
            });
            orbits.add(new Orbit(figure, MarketPlan.CAROUSEL, HORSE_RADIUS, 1.35, CAROUSEL_SPEED,
                2 * Math.PI * i / HORSES, 0.3));
            horses.put(figure.body().getUniqueId(), figure.body());
            if (i % 2 == 0) {
                Figure child = statue(MarketPlan.CAROUSEL.x(), 2, MarketPlan.CAROUSEL.z(), 0, true, 1, Material.RED_WOOL);
                figure.body().addPassenger(child.body());
            }
            poles.add(block(MarketPlan.CAROUSEL, 1, Material.GOLD_BLOCK, new Vector3f(-0.06f, 0, -0.06f),
                new Quaternionf(), new Vector3f(0.12f, 5.98f, 0.12f)));
        }
    }

    private void pyramid() {
        double[] radii = {2.6, 1.75, 0.95};
        double[] scales = {0.8, 0.65, 0.35};
        int[] heights = {2, 6, 10};
        int[] counts = {5, 4, 4};
        Material[] hats = {Material.RED_WOOL, Material.GREEN_WOOL, Material.GOLD_BLOCK};
        for (int tier = 0; tier < 3; tier++) {
            for (int i = 0; i < counts[tier]; i++) {
                Figure figure = Figure.villager(site, MarketPlan.PYRAMID.x(), heights[tier], MarketPlan.PYRAMID.z(), 0,
                    false, scales[tier], hats[tier]);
                orbits.add(new Orbit(figure, MarketPlan.PYRAMID, radii[tier], heights[tier],
                    tier % 2 == 0 ? PYRAMID_SPEED : -PYRAMID_SPEED, 2 * Math.PI * i / counts[tier], 0));
            }
        }
        for (int i = 0; i < BLADES; i++) {
            blades.add(block(MarketPlan.PYRAMID, 14.45, Material.SPRUCE_PLANKS, new Vector3f(-0.55f, 0.2f, 0.5f),
                new Quaternionf().rotateZ(-0.45f), new Vector3f(1.15f, 0.07f, 3.8f)));
        }
    }

    private BlockDisplay block(Pos center, double y, Material material, Vector3f offset, Quaternionf tilt, Vector3f size) {
        return site.world().spawn(site.at(center.x(), y, center.z(), 0), BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(material.createBlockData());
            display.setTeleportDuration(2);
            display.setBrightness(new Display.Brightness(13, 15));
            display.setTransformation(new Transformation(offset, tilt, size, new Quaternionf()));
        });
    }

    private void crib() {
        Pos c = MarketPlan.CRIB;
        statue(c.x() - 1, 1, c.z() - 1, -20, false, 1, null);
        statue(c.x() + 1, 1, c.z() - 1, 20, false, 1, null);
        statue(c.x(), 2.07, c.z(), 0, true, 0.6, null);
        statue(c.x() + 3, 1, c.z(), 60, false, 1, null);
        statues.add(Figure.animal(site, Donkey.class, c.x() - 2.6, 1, c.z() - 0.6, -50, Donkey::setAdult));
        statues.add(Figure.animal(site, Cow.class, c.x() + 2, 1, c.z() - 2, 20, Cow::setAdult));
        statues.add(Figure.animal(site, Sheep.class, c.x() - 2, 1, c.z() + 2, 160, Sheep::setAdult));
        statues.add(Figure.animal(site, Sheep.class, c.x() + 2, 1, c.z() + 2, 200, Sheep::setBaby));
    }

    /** Die Bühne steht im Osten, der Chor schaut nach Westen, der Dirigent zum Chor. */
    private void choir() {
        float west = 90;
        for (int i = -2; i <= 2; i++) {
            choir.add(Figure.villager(site, 22, 3, i * 1.3, west, false, 1, Material.RED_WOOL));
        }
        for (int i = -1; i <= 2; i++) {
            choir.add(Figure.villager(site, 20.8, 2, i * 1.3 - 0.65, west, true, 1, Material.GREEN_WOOL));
        }
        choir.add(Figure.villager(site, 19, 2, 0, -west, false, 1, Material.BLACK_WOOL));
    }

    private void skaters() {
        double[] radii = {3.3, 2.6, 3.3, 2.1};
        double[] speeds = {0.045, -0.05, 0.045, 0.06};
        for (int i = 0; i < radii.length; i++) {
            Figure figure = Figure.villager(site, MarketPlan.RINK.x(), 1, MarketPlan.RINK.z(), 0, i % 2 == 0, 1,
                i % 2 == 0 ? Material.RED_WOOL : Material.LIGHT_BLUE_WOOL);
            orbits.add(new Orbit(figure, MarketPlan.RINK, radii[i], 1, speeds[i], i * 1.6, 0));
        }
    }

    private void santa() {
        Figure figure = statue(-19, 1, 0, -90, false, 1.2, Material.RED_WOOL);
        santa = figure.body().getUniqueId();
        statue(-18.6, 1, 2.2, -90, true, 1, Material.GREEN_WOOL);
        text(site.at(-19, 4.15, 0, 0), Display.Billboard.CENTER, 0.9f,
            Component.text("Rechtsklick: Geschenk abholen", NamedTextColor.YELLOW));
    }

    private void boards() {
        for (MarketPlan.Board board : plan.boards()) {
            boards.add(front(board.foot(), 0.56, 2.15, board.turns(), 0.65f));
            Pos spot = board.cashier();
            Figure cashier = statue(spot.x(), 1.07, spot.z(), board.turns() * 90, false, 1, Material.GOLD_BLOCK);
            cashiers.add(cashier.body().getUniqueId());
            text(site.at(spot.x(), 3.7, spot.z(), 0), Display.Billboard.CENTER, 0.8f,
                Component.text("Rechtsklick: Konto und Verkauf", NamedTextColor.YELLOW));
        }
    }

    /** Noch leeres Schild vor einer Fläche, distance Blöcke vor der Stelle in Blickrichtung. */
    private TextDisplay front(Pos spot, double distance, double y, int turns, float scale) {
        Pos ahead = Blueprint.turn(0, 0, 1, turns);
        return text(site.at(spot.x() + ahead.x() * distance, y, spot.z() + ahead.z() * distance, turns * 90),
            Display.Billboard.FIXED, scale, Component.empty());
    }

    private void showPrices() {
        priceTags.forEach((goods, tag) -> {
            Prices.Quote quote = prices.quote(goods);
            Component text = Component.text(Taler.format(quote.total()), NamedTextColor.GOLD, TextDecoration.BOLD);
            if (goods.deposit() > 0) {
                text = text.append(plain(" + " + goods.deposit() + " Pfand", NamedTextColor.WHITE));
            }
            if (quote.rent() > 0) {
                text = text.appendNewline().append(plain("Heute mit Standmiete", NamedTextColor.RED));
            } else if (quote.crowd() > 0) {
                text = text.appendNewline().append(plain("Großer Andrang", NamedTextColor.RED));
            }
            show(tag, text);
        });
        Component news = Component.text("Heute besonders überteuert", NamedTextColor.RED, TextDecoration.BOLD).appendNewline()
            .append(plain(prices.special().stallName(), NamedTextColor.GOLD)).appendNewline()
            .append(plain(Sayings.rent(prices.today()), NamedTextColor.GRAY)).appendNewline()
            .append(plain("Leere Becher bringen an jeder Bude Pfand.", NamedTextColor.WHITE)).appendNewline()
            .append(plain("Feilschen: schleichen und klicken.", NamedTextColor.WHITE));
        boards.forEach(board -> show(board, news));
    }

    /** Nur Änderungen schicken. */
    private static void show(TextDisplay display, Component text) {
        if (!text.equals(display.text())) {
            display.text(text);
        }
    }

    private static Component plain(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.BOLD, false);
    }

    private void sign(MarketPlan.Sign sign) {
        text(site.at(sign.x() - 0.5, sign.y(), sign.z() - 0.5, sign.turns() * 90), Display.Billboard.FIXED, sign.scale(),
            Component.text(sign.text(), NamedTextColor.GOLD, TextDecoration.BOLD));
    }

    private TextDisplay text(org.bukkit.Location spot, Display.Billboard billboard, float scale, Component text) {
        TextDisplay spawned = site.world().spawn(spot, TextDisplay.class, display -> {
            display.setPersistent(false);
            display.setBillboard(billboard);
            display.text(text);
            display.setShadowed(true);
            display.setBackgroundColor(Color.fromARGB(150, 40, 12, 8));
            display.setBrightness(new Display.Brightness(15, 15));
            display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                new Vector3f(scale, scale, scale), new Quaternionf()));
        });
        decorations.add(spawned);
        return spawned;
    }

    // ------------------------------------------------------------------ Bewegung

    private void stroll(Visitor visitor) {
        Figure figure = visitor.figure;
        var random = ThreadLocalRandom.current();
        if (figure.isWalking() || visitor.pause > 0) {
            figure.stroll();
            if (!figure.isWalking() && visitor.pause-- % 40 == 39 && random.nextInt(3) == 0) {
                figure.hop();
            }
            return;
        }
        Pos goal;
        if (random.nextInt(3) > 0) {
            MarketPlan.Stall stall = plan.stalls().get(random.nextInt(plan.stalls().size()));
            Pos front = Blueprint.turn(random.nextInt(-2, 3), 0, random.nextInt(4, 6), stall.turns());
            goal = plan.routes().nearest(stall.seller().x() + front.x(), stall.seller().z() + front.z());
        } else {
            goal = randomSpot();
        }
        figure.walk(plan.routes().path(plan.routes().nearest(figure.x(), figure.z()), goal));
        visitor.pause = random.nextInt(80, 260);
    }

    private Pos randomSpot() {
        List<Pos> spots = plan.routes().spots();
        return spots.get(ThreadLocalRandom.current().nextInt(spots.size()));
    }

    private void turn() {
        for (Orbit orbit : orbits) {
            double angle = orbit.phase() + tick * orbit.speed();
            double lift = orbit.bounce() * Math.sin(tick * 0.1 + orbit.phase() * 3);
            double direction = Math.signum(orbit.speed());
            orbit.figure().place(orbit.center().x() + Math.cos(angle) * orbit.radius(), orbit.y() + lift,
                orbit.center().z() + Math.sin(angle) * orbit.radius(),
                Figure.yaw(-Math.sin(angle) * direction, Math.cos(angle) * direction));
        }
        for (int i = 0; i < poles.size(); i++) {
            double angle = 2 * Math.PI * i / HORSES + tick * CAROUSEL_SPEED;
            poles.get(i).teleport(site.at(MarketPlan.CAROUSEL.x() + Math.cos(angle) * HORSE_RADIUS, 1,
                MarketPlan.CAROUSEL.z() + Math.sin(angle) * HORSE_RADIUS, 0));
        }
        for (int i = 0; i < blades.size(); i++) {
            float yaw = (float) Math.toDegrees(2 * Math.PI * i / BLADES + tick * PYRAMID_SPEED);
            blades.get(i).setRotation(yaw, 0);
        }
    }

    private void sing() {
        if (tick % 8 != 0 || choir.isEmpty()) {
            return;
        }
        Figure singer = choir.get(ThreadLocalRandom.current().nextInt(choir.size()));
        singer.hop();
        site.world().spawnParticle(Particle.NOTE, singer.head().add(0, 1, 0), 0,
            ThreadLocalRandom.current().nextInt(25) / 24.0, 0, 0, 1);
        choir.forEach(Figure::stroll);
    }

    /** Leise rieselt der Schnee, nur für die, die gerade auf dem Markt sind. */
    private void snow() {
        for (Player player : site.world().getPlayers()) {
            if (site.covers(player.getLocation())) {
                player.spawnParticle(Particle.SNOWFLAKE, player.getLocation().add(0, 7, 0), 14, 9, 3, 9, 0.01);
            }
        }
    }

    // --------------------------------------------------------------- Ansprechen

    boolean owns(Entity entity) {
        return sellers.containsKey(entity.getUniqueId()) || horses.containsKey(entity.getUniqueId())
            || entity.getUniqueId().equals(santa)
            || visitors.stream().anyMatch(visitor -> visitor.figure.body().equals(entity))
            || statues.stream().anyMatch(figure -> figure.body().equals(entity))
            || choir.stream().anyMatch(figure -> figure.body().equals(entity))
            || orbits.stream().anyMatch(orbit -> orbit.figure().body().equals(entity));
    }

    boolean isHorse(Entity entity) {
        return horses.containsKey(entity.getUniqueId());
    }

    void talk(Player player, Entity entity) {
        Goods goods = sellers.get(entity.getUniqueId());
        if (goods != null) {
            counter.click(player, goods);
        } else if (cashiers.contains(entity.getUniqueId())) {
            openAccount.accept(player);
        } else if (entity.getUniqueId().equals(santa)) {
            treats.giveGift(player);
        } else if (isHorse(entity) || entity.getVehicle() != null && isHorse(entity.getVehicle())) {
            ride(player, isHorse(entity) ? entity : entity.getVehicle());
        } else {
            player.sendActionBar(Component.text("Frohe Weihnachten!", NamedTextColor.GOLD));
        }
    }

    private void ride(Player player, Entity horse) {
        if (!horse.getPassengers().isEmpty()) {
            player.sendActionBar(Component.text("Hier sitzt schon jemand, nimm ein freies Pferd.", NamedTextColor.YELLOW));
        } else {
            horse.addPassenger(player);
            player.sendActionBar(Component.text("Gute Fahrt! Mit Schleichen steigst du ab.", NamedTextColor.GREEN));
        }
    }
}
