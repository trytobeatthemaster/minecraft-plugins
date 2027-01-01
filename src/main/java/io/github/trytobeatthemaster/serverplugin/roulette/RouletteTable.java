package io.github.trytobeatthemaster.serverplugin.roulette;

import io.github.trytobeatthemaster.serverplugin.Items;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Builder;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Figure;
import io.github.trytobeatthemaster.serverplugin.geld.Purse;
import io.github.trytobeatthemaster.serverplugin.geld.Taler;
import io.github.trytobeatthemaster.serverplugin.roulette.Place.Cell;
import io.github.trytobeatthemaster.serverplugin.roulette.TableStore.Saved;
import io.github.trytobeatthemaster.serverplugin.roulette.TableStore.Stage;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Bet;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Felt;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Felt.Spot;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Ledger;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Ledger.Result;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Ledger.Stake;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Spin;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Wheel;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Ein Tisch vom Aufstellen bis zum Abbauen und die Runde, die gerade an ihm läuft. */
final class RouletteTable {

    /** Wo jemand auf den Tisch zeigt. spot ist null, wenn es der Kessel ist. */
    record Aim(Spot spot) {
        boolean isWheel() {
            return spot == null;
        }
    }

    private enum Phase { RUHE, SETZEN, DREHEN, ERGEBNIS }

    private record Pile(Stake stake) {
    }

    /** Eine gelöste Platte beim Abbauen. born: dismantleTick, in dem sie losging. */
    private record Shard(BlockDisplay display, int born) {
    }

    static final String GAME = "Roulette";
    static final long[] CHIPS = {1, 5, 10, 25, 100};
    private static final int BETTING_TICKS = 25 * 20;
    private static final int HURRY_TICKS = 3 * 20;
    private static final int RESULT_TICKS = 6 * 20;
    private static final double NEAR = 48;
    /** Wer mitfiebert, auch ohne zu setzen */
    private static final double AUDIENCE = 14;
    private static final double REACH = 6;
    private static final int HISTORY = 10;
    /** Ab diesem Vielfachen wird gefeiert */
    private static final int BIG_WIN = 8;
    private static final Material[] COLORS = {Material.LIGHT_BLUE_CONCRETE, Material.MAGENTA_CONCRETE, Material.YELLOW_CONCRETE,
        Material.ORANGE_CONCRETE, Material.LIME_CONCRETE, Material.PURPLE_CONCRETE, Material.CYAN_CONCRETE, Material.PINK_CONCRETE};
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RouletteModule module;
    private final World world;
    private final Place place;
    private final UUID owner;
    private final Map<Cell, String> before;
    private final Map<UUID, Long> leftover = new LinkedHashMap<>();
    private final Deque<Integer> numbers = new ArrayDeque<>();
    private final List<Block> blocks;

    private Stage stage;
    private Builder builder;
    private Furniture furniture;
    private int tick;
    /** Bis dahin wächst der Tisch noch */
    private int readyAt;

    private final Ledger ledger = new Ledger();
    private final Map<Stake, Spot> spots = new HashMap<>();
    private final List<UUID> colors = new ArrayList<>();
    private final Set<UUID> ready = new HashSet<>();
    private final Map<UUID, Map<Spot, Long>> lastBets = new HashMap<>();
    private Phase phase = Phase.RUHE;
    private int timer;
    private int number;
    private double yaw;
    private int spinTick;

    private final Deque<Block> falling = new ArrayDeque<>();
    private final List<Shard> shards = new ArrayList<>();
    private int dismantleTick;
    private UUID receiver;
    private boolean gone;

    RouletteTable(RouletteModule module, World world, Saved saved) {
        this.module = module;
        this.world = world;
        place = saved.place();
        owner = saved.owner();
        before = new LinkedHashMap<>(saved.before());
        leftover.putAll(saved.owed());
        numbers.addAll(saved.numbers());
        // Ein angefangener Aufbau wird beim ersten Besuch einfach fertig gestellt
        stage = saved.stage() == Stage.ABBAU ? Stage.ABBAU : Stage.OFFEN;
        blocks = place.cells().stream().map(cell -> world.getBlockAt(cell.x(), cell.y(), cell.z())).toList();
    }

    /** Stellt einen neuen Tisch auf. Der Platz muss geprüft sein. start: freie Stelle daneben. */
    static RouletteTable build(RouletteModule module, World world, Place place, UUID owner, Cell start) {
        Map<Cell, String> before = new LinkedHashMap<>();
        for (Cell cell : place.cells()) {
            for (int up = 0; up < RouletteModule.CLEARANCE; up++) {
                Block block = world.getBlockAt(cell.x(), cell.y() + up, cell.z());
                if (!block.getType().isAir()) {
                    before.put(new Cell(cell.x(), cell.y() + up, cell.z()), block.getBlockData().getAsString());
                }
            }
        }
        RouletteTable table = new RouletteTable(module, world, new Saved(world.getUID(), place, owner, Stage.OFFEN, before, Map.of(), List.of()));
        // Von oben nach unten, damit hohes Gras nichts fallen lässt
        before.keySet().stream().sorted((a, b) -> b.y() - a.y())
            .forEach(cell -> world.getBlockAt(cell.x(), cell.y(), cell.z()).setType(Material.AIR, false));
        table.stage = Stage.AUFBAU;
        Assembly assembly = new Assembly(world, place, start);
        table.builder = new Builder(assembly, assembly);
        table.sound(Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.5f);
        return table;
    }

    Saved saved() {
        Map<UUID, Long> owed = new LinkedHashMap<>(leftover);
        if (phase == Phase.SETZEN || phase == Phase.DREHEN) {
            ledger.owed().forEach((id, amount) -> owed.merge(id, amount, Long::sum));
        }
        return new Saved(world.getUID(), place, owner, stage, before, owed, List.copyOf(numbers));
    }

    // ------------------------------------------------------------------ Abfragen

    List<Block> blocks() {
        return blocks;
    }

    UUID owner() {
        return owner;
    }

    World world() {
        return world;
    }

    Location middle() {
        var point = place.point(Felt.LENGTH / 2.0, Felt.WIDTH / 2.0, 0);
        return new Location(world, point.x, point.y, point.z);
    }

    boolean isGone() {
        return gone;
    }

    boolean isOpen() {
        return stage == Stage.OFFEN && furniture != null && tick >= readyAt;
    }

    boolean employs(Entity entity) {
        return builder != null && builder.employs(entity);
    }

    List<Integer> numbers() {
        return List.copyOf(numbers);
    }

    private boolean isLoaded() {
        return blocks.stream().allMatch(block -> world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4));
    }

    private List<Player> around(double distance) {
        Location middle = middle();
        return world.getPlayers().stream().filter(player -> player.getLocation().distanceSquared(middle) < distance * distance).toList();
    }

    /** Wohin auf dem Tisch jemand schaut. */
    Optional<Aim> aim(Player player) {
        Location eye = player.getEyeLocation();
        Vector look = eye.getDirection();
        double down = eye.getY() - (place.y() + 1.05);
        if (!eye.getWorld().equals(world) || down <= 0 || look.getY() > -0.01) {
            return Optional.empty();
        }
        double far = down / -look.getY();
        if (far > REACH) {
            return Optional.empty();
        }
        double x = eye.getX() + look.getX() * far;
        double z = eye.getZ() + look.getZ() * far;
        double u = place.u(x, z);
        double v = place.v(x, z);
        return Felt.isWheel(u, v) ? Optional.of(new Aim(null)) : Felt.at(u, v).map(Aim::new);
    }

    // -------------------------------------------------------------------- Ablauf

    void tick() {
        tick++;
        boolean check = tick % 20 == 1;
        if (check || stage != Stage.OFFEN) {
            boolean watched = isLoaded() && !around(NEAR).isEmpty();
            if (!watched) {
                sleep();
                return;
            }
            wake();
        }
        if (gone || furniture == null && stage == Stage.OFFEN) {
            return;
        }
        if (furniture != null) {
            furniture.tick();
        }
        switch (stage) {
            case AUFBAU -> build();
            case OFFEN -> play();
            case ABBAU -> dismantle();
        }
    }

    /** Niemand schaut zu: Alles, was gerade läuft, sofort zu Ende bringen. */
    private void sleep() {
        if (stage == Stage.AUFBAU) {
            finishBuilding();
        } else if (stage == Stage.ABBAU && dismantleTick > 0) {
            finishDismantling();
            return;
        }
        if (phase == Phase.SETZEN) {
            number = RANDOM.nextInt(37);
        }
        if (phase == Phase.SETZEN || phase == Phase.DREHEN) {
            settle();
        }
        clearRound();
        if (furniture != null) {
            furniture.remove();
            furniture = null;
        }
    }

    private void wake() {
        if (stage == Stage.ABBAU && dismantleTick == 0) {
            // Vor dem Neustart nicht mehr fertig geworden
            finishDismantling();
        } else if (stage == Stage.OFFEN && (furniture == null || !furniture.isStanding())) {
            repair();
            furnish(false);
        }
    }

    private void repair() {
        BlockData slab = Bukkit.createBlockData(Assembly.SLAB);
        blocks.stream().filter(block -> block.getType() != slab.getMaterial()).forEach(block -> block.setBlockData(slab, false));
    }

    private void furnish(boolean unfold) {
        if (furniture != null) {
            furniture.remove();
        }
        furniture = new Furniture(module.plugin(), world, place, module.marker(), unfold);
        furniture.turnWheel(yaw);
        updateSign();
        ledger.players().forEach(player -> ledger.of(player).forEach(this::showStack));
    }

    // ------------------------------------------------------------------- Aufbauen

    private void build() {
        if (tick % 4 == 0) {
            double share = tick * 0.02 % 1;
            outline(share, Color.fromRGB(0xFFC83D));
            outline(share + 0.5, Color.fromRGB(0x2FBF5B));
        }
        if (builder.tick()) {
            releaseCrew(true);
            stage = Stage.OFFEN;
            furnish(true);
            readyAt = tick + Furniture.unfoldTicks();
            module.changed();
        }
    }

    /** Ein Funke, der um den Tisch läuft. */
    private void outline(double share, Color color) {
        double way = share % 1 * 2 * (Felt.LENGTH + Felt.WIDTH);
        double u = way < 12 ? way : way < 16 ? 12 : way < 28 ? 28 - way : 0;
        double v = way < 12 ? 0 : way < 16 ? way - 12 : way < 28 ? 4 : 32 - way;
        var point = place.point(u, v, 0.1);
        world.spawnParticle(Particle.DUST, point.x, point.y, point.z, 6, 0.15, 0.1, 0.15, 0, new Particle.DustOptions(color, 1.4f));
    }

    private void releaseCrew(boolean show) {
        for (Figure figure : builder.release()) {
            if (show) {
                world.spawnParticle(Particle.CLOUD, figure.head(), 12, 0.3, 0.6, 0.3, 0.02);
            }
            figure.remove();
        }
        builder = null;
    }

    private void finishBuilding() {
        builder.finish();
        releaseCrew(false);
        stage = Stage.OFFEN;
        module.changed();
    }

    private void opening() {
        int left = readyAt - tick;
        if (left > 0) {
            if (left % 4 == 0) {
                sound(Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 2 - left / 45f);
            }
            yaw += left * 0.6;
            if (tick % 2 == 0) {
                furniture.turnWheel(yaw);
            }
        } else if (left == 0) {
            Location hub = furniture.hub().add(0, 0.6, 0);
            world.spawnParticle(Particle.FIREWORK, hub, 60, 0.3, 0.2, 0.3, 0.12);
            world.spawnParticle(Particle.END_ROD, middle().add(0, 0.5, 0), 50, 4, 0.3, 1.5, 0.03);
            sound(Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
            sound(Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.8f, 1);
            around(AUDIENCE).forEach(player -> RouletteModule.tell(player, "Der Tisch ist eröffnet! Ziel auf ein Feld: Rechtsklick setzt, "
                + "Linksklick nimmt zurück, [F] wechselt den Chip. Schleichen + Rechtsklick öffnet das Menü."));
        }
    }

    // -------------------------------------------------------------------- Spielen

    private void play() {
        opening();
        if (tick % 2 == 0) {
            hover();
        }
        switch (phase) {
            case RUHE -> {
            }
            case SETZEN -> betting();
            case DREHEN -> spin();
            case ERGEBNIS -> {
                if (--timer <= 0) {
                    clearRound();
                    updateSign();
                }
            }
        }
    }

    /** Zeigt jedem, worauf er zielt und was es bringt. */
    private void hover() {
        Set<UUID> present = new HashSet<>();
        for (Player player : around(AUDIENCE)) {
            if (player.getGameMode() == GameMode.SPECTATOR || module.isBusy(player)) {
                continue;
            }
            present.add(player.getUniqueId());
            Aim aim = phase == Phase.DREHEN || phase == Phase.ERGEBNIS || !isOpen() ? null : aim(player).orElse(null);
            furniture.highlight(player, aim == null ? null : aim.spot);
            if (aim != null && tick % 4 == 0 && module.mayShowBar(player)) {
                player.sendActionBar(aim.isWheel() ? wheelHint(player) : spotHint(player, aim.spot.bet()));
            }
        }
        furniture.keepHighlights(present);
    }

    private Component wheelHint(Player player) {
        return ledger.total(player.getUniqueId()) == 0 ? RouletteModule.gray("Rechtsklick öffnet das Menü")
            : ready.contains(player.getUniqueId()) ? RouletteModule.gray("Du bist fertig, gleich rollt die Kugel")
            : Component.text("Rechtsklick: fertig gesetzt, Kugel los", NamedTextColor.YELLOW);
    }

    private Component spotHint(Player player, Bet bet) {
        long mine = ledger.on(player.getUniqueId(), bet);
        boolean real = module.playsForReal(player);
        return bar(bet).append(RouletteModule.gray("  zahlt " + bet.factor() + ":1  ·  [F] Chip "))
            .append(Component.text(module.chip(player), NamedTextColor.YELLOW))
            .append(mine == 0 ? Component.empty() : RouletteModule.gray("  ·  dein Einsatz ").append(Component.text(mine, NamedTextColor.GREEN)))
            .append(RouletteModule.gray("  ·  " + (real ? Taler.format(module.purse().balance(player)) : "Spielgeld")));
    }

    private static Component bar(Bet bet) {
        return bet.numbers().size() == 1 ? number(bet.numbers().getFirst()) : Component.text(bet.title(), NamedTextColor.GOLD, TextDecoration.BOLD);
    }

    static Component number(int number) {
        TextColor color = switch (Wheel.color(number)) {
            case ROT -> NamedTextColor.RED;
            case SCHWARZ -> NamedTextColor.GRAY;
            case NULL -> NamedTextColor.GREEN;
        };
        return Component.text(Wheel.describe(number), color, TextDecoration.BOLD);
    }

    /** Warum gerade keine Einsätze gehen, sonst null. */
    private String closed() {
        return !isOpen() ? "Der Tisch ist noch nicht so weit" : phase == Phase.DREHEN ? "Nichts geht mehr, die Kugel rollt"
            : phase == Phase.ERGEBNIS ? "Gleich beginnt die nächste Runde" : null;
    }

    void bet(Player player, Spot spot) {
        if (bet(player, spot, module.chip(player))) {
            updateSign();
        }
    }

    private boolean bet(Player player, Spot spot, long amount) {
        String problem = closed();
        if (problem == null) {
            problem = ledger.objection(player.getUniqueId(), spot.bet(), amount);
        }
        if (problem != null) {
            player.sendActionBar(Component.text(problem + ".", NamedTextColor.YELLOW));
            module.holdBar(player);
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.5f, 0.8f);
            return false;
        }
        boolean real = module.playsForReal(player);
        if (real && !module.purse().stake(player, amount, GAME)) {
            return false;
        }
        Stake stake = new Stake(player.getUniqueId(), spot.bet(), real);
        ledger.place(stake, amount);
        spots.put(stake, spot);
        ready.remove(player.getUniqueId());
        if (phase == Phase.RUHE) {
            phase = Phase.SETZEN;
            timer = BETTING_TICKS;
            sound(Sound.BLOCK_BELL_USE, 0.5f, 1.6f);
        }
        showStack(stake, ledger.of(player.getUniqueId()).get(stake));
        world.playSound(furniture.location(spot.u(), spot.v(), 0), Sound.BLOCK_CHAIN_PLACE, SoundCategory.PLAYERS, 0.6f, 1.6f);
        module.changed();
        return true;
    }

    private void showStack(Stake stake, long amount) {
        if (!colors.contains(stake.player())) {
            colors.add(stake.player());
        }
        int color = colors.indexOf(stake.player());
        furniture.stack(new Pile(stake), spots.get(stake), color, COLORS[color % COLORS.length], amount);
    }

    /** Nimmt alles von einem Feld zurück, mit spot null von allen. */
    void takeBack(Player player, Spot spot) {
        if (phase != Phase.SETZEN) {
            return;
        }
        for (Stake stake : List.copyOf(ledger.of(player.getUniqueId()).keySet())) {
            if (spot == null || stake.bet().equals(spot.bet())) {
                long amount = ledger.take(stake);
                if (stake.real()) {
                    module.purse().payOut(stake.player(), amount, GAME);
                }
                furniture.clear(new Pile(stake));
                spots.remove(stake);
                player.playSound(player, Sound.BLOCK_CHAIN_BREAK, SoundCategory.PLAYERS, 0.6f, 1.5f);
                module.changed();
            }
        }
        if (ledger.isEmpty()) {
            clearRound();
        }
        updateSign();
    }

    /** Dasselbe wie in der letzten Runde. */
    void repeat(Player player) {
        Map<Spot, Long> last = lastBets.get(player.getUniqueId());
        if (last == null) {
            RouletteModule.tell(player, "Du hast hier noch nicht gespielt.");
            return;
        }
        for (Map.Entry<Spot, Long> bet : last.entrySet()) {
            if (!bet(player, bet.getKey(), bet.getValue())) {
                break;
            }
        }
        updateSign();
    }

    boolean hasBets(Player player) {
        return phase == Phase.SETZEN && ledger.total(player.getUniqueId()) > 0;
    }

    long staked(Player player) {
        return ledger.total(player.getUniqueId());
    }

    /** Sind alle fertig, die gesetzt haben, wartet niemand mehr. */
    void ready(Player player) {
        if (!hasBets(player) || !ready.add(player.getUniqueId())) {
            return;
        }
        sound(Sound.BLOCK_NOTE_BLOCK_PLING, 0.5f, 1.4f);
        if (ledger.players().stream().allMatch(id -> ready.contains(id) || Bukkit.getPlayer(id) == null)) {
            timer = Math.min(timer, HURRY_TICKS);
        }
        updateSign();
    }

    private void betting() {
        timer--;
        if (timer % 20 == 0) {
            updateSign();
            if (timer > 0 && timer <= 100) {
                sound(Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, timer <= 40 ? 1.6f : 1.2f);
            }
        }
        if (timer > 0) {
            return;
        }
        number = RANDOM.nextInt(37);
        phase = Phase.DREHEN;
        spinTick = 0;
        sound(Sound.BLOCK_BELL_USE, 0.8f, 1);
        sound(Sound.ITEM_TRIDENT_RIPTIDE_1, 0.3f, 1.8f);
        updateSign();
    }

    private void spin() {
        spinTick++;
        double share = Math.min(1, spinTick / (double) Spin.TICKS);
        yaw += spinTick <= Spin.TICKS ? 3.2 - 2.4 * share : 0;
        boolean even = spinTick % 2 == 0;
        if (even) {
            furniture.turnWheel(yaw);
        }
        double angle = Math.toRadians(yaw) + Wheel.angle(number) + Spin.angle(share);
        Location ball = furniture.ballAt(angle, Spin.radius(share), Spin.height(share));
        furniture.moveBall(ball, 2);
        rattle(share, ball);
        if (spinTick >= Spin.TICKS + 12) {
            phase = Phase.ERGEBNIS;
            timer = RESULT_TICKS;
            settle();
            updateSign();
        }
    }

    /** Die Kugel klackert an den Rauten vorbei und am Ende über die Stege. */
    private void rattle(double share, Location ball) {
        if (share >= 1) {
            if (spinTick == Spin.TICKS) {
                world.playSound(ball, Sound.BLOCK_AMETHYST_BLOCK_HIT, SoundCategory.PLAYERS, 1, 1.4f);
            }
            return;
        }
        double last = Spin.angle(Math.max(0, (spinTick - 1) / (double) Spin.TICKS));
        double step = share > 0.74 ? 2 * Math.PI / 37 * 2 : Math.PI / 4;
        if (Math.floor(last / step) != Math.floor(Spin.angle(share) / step)) {
            world.playSound(ball, Sound.BLOCK_NOTE_BLOCK_HAT, SoundCategory.PLAYERS, 0.45f, (float) (2 - share));
        }
        if (spinTick % 2 == 0 && share < 0.74) {
            world.spawnParticle(Particle.SNOWFLAKE, ball, 1, 0, 0, 0, 0);
        }
    }

    /** Zahlt aus. Die Anzeigen dürfen dabei fehlen. */
    private void settle() {
        List<Result> results = ledger.settle(number);
        for (Result result : results) {
            if (result.real() && result.returned() > 0) {
                module.purse().payOut(result.player(), result.returned(), GAME);
            }
        }
        numbers.addFirst(number);
        if (numbers.size() > HISTORY) {
            numbers.removeLast();
        }
        for (UUID player : ledger.players()) {
            Map<Spot, Long> bets = new LinkedHashMap<>();
            ledger.of(player).forEach((stake, amount) -> bets.merge(spots.get(stake), amount, Long::sum));
            lastBets.put(player, bets);
        }
        if (furniture != null) {
            show(results);
        }
        results.forEach(this::tell);
        // Ab jetzt schuldet der Tisch niemandem mehr etwas
        ledger.clear();
        phase = Phase.ERGEBNIS;
        module.changed();
    }

    private void tell(Result result) {
        Player player = Bukkit.getPlayer(result.player());
        if (player == null) {
            return;
        }
        String unit = result.real() ? "" : " Spielgeld";
        Component text = number(number).append(Component.text(result.net() > 0 ? ": Du gewinnst " + amount(result.net(), result.real())
            : result.net() == 0 ? ": Du bekommst deinen Einsatz zurück" : result.returned() > 0
                ? ": Du bekommst " + result.returned() + " von " + result.staked() + unit + " zurück"
                : ": Leider verloren, " + amount(result.staked(), result.real()) + " gehen an die Bank", NamedTextColor.WHITE))
            .append(Component.text(".", NamedTextColor.WHITE));
        player.sendMessage(RouletteModule.sign().append(text));
        if (result.net() > 0) {
            player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.7f, 1.4f);
            if (result.net() >= BIG_WIN * result.staked()) {
                player.showTitle(Title.title(number(number), Component.text("+" + amount(result.net(), result.real()), NamedTextColor.GOLD),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(600))));
            }
        }
    }

    private static String amount(long amount, boolean real) {
        return real ? Taler.format(amount) : amount + " Spielgeld";
    }

    private void show(List<Result> results) {
        furniture.mark(number, RESULT_TICKS);
        spots.forEach((stake, spot) -> {
            Player player = Bukkit.getPlayer(stake.player());
            boolean flies = stake.bet().wins(number) && player != null && player.getWorld().equals(world)
                && player.getLocation().distanceSquared(middle()) < NEAR * NEAR;
            furniture.sweep(new Pile(stake), flies ? player.getLocation().add(0, 1, 0) : null);
            if (stake.bet().wins(number)) {
                world.spawnParticle(Particle.HAPPY_VILLAGER, furniture.location(spot.u(), spot.v(), 0.3), 8, 0.2, 0.1, 0.2, 0);
            }
        });
        Location hub = furniture.hub().add(0, 0.5, 0);
        world.spawnParticle(Particle.END_ROD, hub, 15, 0.3, 0.1, 0.3, 0.05);
        if (results.stream().anyMatch(result -> result.net() >= BIG_WIN * result.staked())) {
            world.spawnParticle(Particle.TOTEM_OF_UNDYING, hub, 120, 0.3, 0.3, 0.3, 0.5);
            world.spawnParticle(Particle.FIREWORK, hub, 80, 0.2, 0.2, 0.2, 0.2);
            sound(Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.8f, 1);
            sound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.2f);
        } else if (results.stream().noneMatch(result -> result.net() > 0)) {
            sound(Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.4f, 0.8f);
        }
    }

    private void clearRound() {
        if (furniture != null) {
            spots.keySet().forEach(stake -> furniture.clear(new Pile(stake)));
            furniture.takeBall();
        }
        ledger.clear();
        spots.clear();
        ready.clear();
        colors.clear();
        phase = Phase.RUHE;
    }

    private void updateSign() {
        if (furniture == null || stage != Stage.OFFEN) {
            return;
        }
        Component state = switch (phase) {
            case RUHE -> Component.text("Bitte setzen", NamedTextColor.WHITE);
            case SETZEN -> Component.text("Einsätze: noch " + Math.ceilDiv(Math.max(timer, 0), 20) + " s", timer <= 100 ? NamedTextColor.RED : NamedTextColor.YELLOW)
                .append(RouletteModule.gray("  (" + ready.size() + "/" + ledger.players().size() + " fertig)"));
            case DREHEN -> Component.text("Nichts geht mehr", NamedTextColor.RED);
            case ERGEBNIS -> number(number);
        };
        Component text = Component.text("ROULETTE", NamedTextColor.GOLD, TextDecoration.BOLD).appendNewline().append(state);
        if (!numbers.isEmpty()) {
            text = text.appendNewline().append(history(6));
        }
        furniture.sign(text);
    }

    /** Die letzten Zahlen in ihrer Farbe, neueste zuerst. */
    Component history(int most) {
        Component line = Component.empty();
        for (int past : numbers.stream().limit(most).toList()) {
            line = line.append(Component.text(past + " ", number(past).color()));
        }
        return line;
    }

    // -------------------------------------------------------------------- Abbauen

    /** Warum man jetzt nicht abbauen kann, sonst null. */
    String keepReason() {
        return stage == Stage.ABBAU ? "Der Tisch wird schon abgebaut" : !isOpen() ? "Der Tisch wird gerade erst aufgebaut"
            : phase == Phase.DREHEN || phase == Phase.ERGEBNIS ? "Warte noch, bis die Runde zu Ende ist"
            : leftover.isEmpty() ? null : "Die Bank hat zu, und hier liegen noch Einsätze von vorhin";
    }

    /** Alle bekommen ihren Einsatz zurück, dann klappt der Tisch ein. receiver bekommt ihn wieder ins Inventar. */
    void startDismantling(UUID receiver) {
        this.receiver = receiver;
        refundAll();
        clearRound();
        stage = Stage.ABBAU;
        dismantleTick = 1;
        furniture.keepHighlights(Set.of());
        furniture.fold();
        // Von den Enden zur Mitte
        blocks.stream().sorted((a, b) -> Double.compare(distance(b), distance(a))).forEach(falling::add);
        sound(Sound.BLOCK_BEACON_DEACTIVATE, 1, 1.3f);
        module.changed();
    }

    private double distance(Block block) {
        return block.getLocation().add(0.5, 1, 0.5).distanceSquared(middle());
    }

    private void dismantle() {
        dismantleTick++;
        int folded = Furniture.unfoldTicks() + 12;
        if (dismantleTick < folded) {
            yaw += dismantleTick * 0.5;
            if (dismantleTick % 2 == 0) {
                furniture.turnWheel(yaw);
                double angle = dismantleTick * 0.35;
                for (int arm = 0; arm < 3; arm++) {
                    double turned = angle + arm * 2 * Math.PI / 3;
                    world.spawnParticle(Particle.END_ROD, furniture.ballAt(turned, 1.7 - dismantleTick * 0.02, dismantleTick * 0.035), 1, 0, 0, 0, 0);
                }
            }
            if (dismantleTick % 4 == 0) {
                sound(Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 2 - dismantleTick / 45f);
            }
            return;
        }
        if (dismantleTick == folded) {
            furniture.remove();
            world.spawnParticle(Particle.FIREWORK, furniture.hub().add(0, 2.2, 0), 50, 0.1, 0.1, 0.1, 0.15);
            sound(Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.7f, 1.4f);
        }
        for (int i = 0; i < 2 && !falling.isEmpty(); i++) {
            burst(falling.poll());
        }
        if (falling.isEmpty() && shards.stream().allMatch(shard -> dismantleTick - shard.born > 17)) {
            Location middle = middle();
            world.spawnParticle(Particle.CLOUD, middle, 60, 3, 0.3, 1.2, 0.03);
            world.spawnParticle(Particle.END_ROD, middle, 40, 0.3, 0.3, 0.3, 0.12);
            sound(Sound.ENTITY_ITEM_PICKUP, 1, 0.8f);
            finishDismantling();
        } else {
            // Erst muss der Client die Anzeige kennen, sonst bewegt sich nichts
            shards.stream().filter(shard -> dismantleTick - shard.born == 2).forEach(shard -> whirl(shard.display));
        }
    }

    /** Eine Platte löst sich, steigt auf und verschwindet. Darunter kommt zurück, was vorher da war. */
    private void burst(Block block) {
        BlockData slab = block.getBlockData();
        restore(block);
        Location center = block.getLocation().add(0.5, 0.5, 0.5);
        shards.add(new Shard(world.spawn(center, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.getPersistentDataContainer().set(module.marker(), PersistentDataType.BOOLEAN, true);
            display.setBlock(slab);
            display.setTransformation(new Transformation(new Vector3f(-0.5f), new Quaternionf(), new Vector3f(1), new Quaternionf()));
        }), dismantleTick));
        world.spawnParticle(Particle.BLOCK, center.add(0, 0.3, 0), 10, 0.3, 0.1, 0.3, slab);
        if (dismantleTick % 2 == 0) {
            world.playSound(center, Sound.BLOCK_WOOD_BREAK, SoundCategory.BLOCKS, 0.6f, 1 + (48 - falling.size()) / 60f);
        }
    }

    private static void whirl(BlockDisplay shard) {
        shard.setInterpolationDelay(0);
        shard.setInterpolationDuration(12);
        shard.setTransformation(new Transformation(new Vector3f(0, 1.6f, 0), new Quaternionf().rotateY(2.5f).rotateX(1.2f), new Vector3f(0.02f),
            new Quaternionf()));
    }

    private void restore(Block block) {
        for (int up = 0; up < RouletteModule.CLEARANCE; up++) {
            Block at = block.getRelative(0, up, 0);
            String old = before.get(new Cell(at.getX(), at.getY(), at.getZ()));
            // Was inzwischen jemand darüber gebaut hat, bleibt
            if (up == 0 || old != null && at.getType().isAir()) {
                at.setBlockData(old == null ? Material.AIR.createBlockData() : Bukkit.createBlockData(old), false);
            }
        }
    }

    private void finishDismantling() {
        Material slab = Bukkit.createBlockData(Assembly.SLAB).getMaterial();
        blocks.stream().filter(block -> block.getType() == slab).forEach(this::restore);
        falling.clear();
        shards.forEach(shard -> shard.display.remove());
        shards.clear();
        if (furniture != null) {
            furniture.remove();
            furniture = null;
        }
        Player player = receiver == null ? null : Bukkit.getPlayer(receiver);
        if (player != null && !player.isDead()) {
            RouletteModule.tell(player, Items.give(player, module.item()) ? "Der Tisch ist wieder in deinem Inventar."
                : "Der Tisch liegt vor dir, dein Inventar ist voll.");
        }
        gone = true;
        module.changed();
    }

    // --------------------------------------------------------------------- Ende

    /** Zahlt zurück, was von einem Absturz übrig ist. */
    void refundLeftover() {
        if (!leftover.isEmpty() && !module.purse().isClosed()) {
            leftover.forEach((id, amount) -> module.purse().payOut(id, amount, GAME));
            leftover.clear();
            module.changed();
        }
    }

    private void refundAll() {
        ledger.owed().forEach((id, amount) -> module.purse().payOut(id, amount, GAME));
        for (UUID id : ledger.players()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                RouletteModule.tell(player, "Die Runde fällt aus, du hast deinen Einsatz zurück.");
            }
        }
    }

    /** Beim Abschalten. Ist die Zahl schon gezogen, gilt sie. */
    void close() {
        if (stage == Stage.ABBAU && dismantleTick > 0) {
            finishDismantling();
            return;
        }
        if (stage == Stage.AUFBAU) {
            finishBuilding();
        }
        if (phase == Phase.DREHEN) {
            settle();
        } else if (phase == Phase.SETZEN) {
            refundAll();
        }
        clearRound();
        if (furniture != null) {
            furniture.remove();
            furniture = null;
        }
    }

    private void sound(Sound sound, float volume, float pitch) {
        world.playSound(middle(), sound, SoundCategory.PLAYERS, volume, pitch);
    }
}
