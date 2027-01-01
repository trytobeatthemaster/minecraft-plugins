package io.github.trytobeatthemaster.serverplugin.siedlung.rat;

import io.github.trytobeatthemaster.serverplugin.Menu;
import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.RealPlay;
import io.github.trytobeatthemaster.serverplugin.geld.Purse;
import io.github.trytobeatthemaster.serverplugin.geld.Source;
import io.github.trytobeatthemaster.serverplugin.geld.Taler;
import io.github.trytobeatthemaster.serverplugin.siedlung.Grounds;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.Props;
import io.github.trytobeatthemaster.serverplugin.siedlung.Pulse;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.Works;
import io.github.trytobeatthemaster.serverplugin.siedlung.lager.Helpers;
import io.github.trytobeatthemaster.serverplugin.siedlung.lager.Load;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Bulletin;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Hands;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Project;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Wie Spieler einem Ort helfen: Material bringen, das noch fehlt, oder Bündel vom Lager zur Baustelle tragen. Beides ist freiwillig,
 * begrenzt und gilt nur in echtem Spiel. Die Grenzen der Rechnung stehen in {@link Hands}.
 */
public final class Helping {

    private static final double ARRIVED = 2.6;
    /** So lange trägt man ein Bündel, in Sekunden */
    private static final int PATIENCE = 8 * 60;
    private static final double LOST = 200;

    /** Ein Bündel auf dem Weg zur Baustelle. */
    private static final class Bundle {
        final Township town;
        final int building;
        final Location goal;
        int seconds;

        Bundle(Township town, int building, Location goal) {
            this.town = town;
            this.building = building;
            this.goal = goal;
        }
    }

    private final RealPlay real;
    private final Purse purse;
    private final Pulse pulse;
    private final Helpers helpers;
    private final Works works;
    private final Grounds grounds;
    private final NamespacedKey key;
    /** Danach muss der Stand auf die Platte */
    private final Runnable changed;
    private final Map<UUID, Bundle> bundles = new HashMap<>();
    private final Map<UUID, Props> marks = new HashMap<>();

    public Helping(RealPlay real, Purse purse, Pulse pulse, Helpers helpers, Works works, Grounds grounds, NamespacedKey key,
                   Runnable changed) {
        this.real = real;
        this.purse = purse;
        this.pulse = pulse;
        this.helpers = helpers;
        this.works = works;
        this.grounds = grounds;
        this.key = key;
        this.changed = changed;
    }

    private int day() {
        return Math.max(0, pulse.realm().state().lastDay());
    }

    // ---------------------------------------------------------------- Lager

    public void open(Player player, Township town) {
        if (real.actor(player).isEmpty()) {
            player.sendActionBar(Component.text("Helfen geht nur im echten Spiel.", NamedTextColor.GRAY));
            return;
        }
        Menu menu = new Menu(Component.text("Lager von " + town.town().name()), 3);
        List<Bulletin.Need> needs = Bulletin.needs(pulse.realm(), town.id());
        int left = helpers.left(player.getUniqueId(), day());
        int slot = 10;
        for (Bulletin.Need need : needs) {
            Load load = Load.of(need.good()).orElse(null);
            if (load != null) {
                button(menu, slot++, player, town, need, load, left);
            }
        }
        if (needs.isEmpty()) {
            menu.button(10, new ItemStack(Material.BARREL), Component.text("Es wird gerade kein Material gesucht", NamedTextColor.GRAY),
                List.of(gray("Nach dem nächsten Rat fehlt bestimmt wieder etwas.")), false, clicked -> { });
        }
        Goal site = site(town);
        menu.button(16, new ItemStack(Material.BUNDLE), Component.text("Bündel zur Baustelle tragen", NamedTextColor.GOLD), site == null
            ? List.of(gray("Gerade fehlt auf keiner Baustelle etwas."))
            : List.of(gray("Baustelle: " + Bulletin.name(pulse.realm(), town.settlement(), site.number())),
                gray("Am Bündel ist nichts, was du behalten könntest."), rest(player, left)), false, clicked -> {
                    clicked.closeInventory();
                    take(clicked, town);
                });
        menu.open(player);
    }

    private void button(Menu menu, int slot, Player player, Township town, Bulletin.Need need, Load load, int left) {
        List<Component> lore = new ArrayList<>();
        lore.add(gray("Baustelle: " + Bulletin.gathering(pulse.realm(), town.id())));
        lore.add(gray("Gebraucht: " + need.cost() + " Lasten, davon gebracht: " + need.brought()));
        lore.add(gray("Im Lager: " + need.stored()));
        lore.add(Component.text(need.missing() > 0 ? "Es fehlen noch " + need.missing() : need.open() > 0
            ? "Reicht aus dem Lager, schont aber den Vorrat" : "Davon ist genug da", need.missing() > 0 ? NamedTextColor.YELLOW
            : NamedTextColor.GRAY));
        lore.add(gray("Eine Last sind " + load.text() + ", du hast " + count(player, load)));
        lore.add(rest(player, left));
        lore.add(gray("Links: eine Last. Rechts: so viele wie möglich"));
        menu.button(slot, new ItemStack(load.icon()), Component.text(need.good().title() + " bringen", NamedTextColor.GOLD), lore,
            need.missing() > 0, clicked -> bring(clicked, town, load, 1), clicked -> bring(clicked, town, load, Load.PER_DAY));
    }

    /** @param pay so viel zahlt die Quelle diesem Spieler heute noch, ihre Grenze gilt je echtem Tag und nicht je Dorftag */
    static String rest(int left, long pay) {
        if (left < 1) {
            return "Für heute hast du genug geholfen. Danke!";
        }
        String loads = "Heute noch " + left + " von " + Load.PER_DAY + " Lasten, ";
        return loads + (pay < 1 ? "das hilft dem Ort, bringt heute aber keine Taler mehr"
            : pay < (long) left * Load.REWARD ? "dafür gibt es noch " + Taler.format(pay) : "je " + Taler.format(Load.REWARD));
    }

    private Component rest(Player player, int left) {
        return gray(rest(left, purse.leftToday(player, Source.HELP)));
    }

    private static Component gray(String text) {
        return Component.text(text, NamedTextColor.GRAY);
    }

    /** Nur gewöhnliche Gegenstände, nie Benanntes, Gekauftes oder Fundstücke. */
    private static boolean fits(ItemStack item, Load load) {
        return item != null && load.materials().contains(item.getType()) && !item.hasItemMeta();
    }

    private static int count(Player player, Load load) {
        int count = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            count += fits(item, load) ? item.getAmount() : 0;
        }
        return count;
    }

    private static void remove(Player player, Load load, int amount) {
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length && amount > 0; i++) {
            if (fits(contents[i], load)) {
                int taken = Math.min(amount, contents[i].getAmount());
                contents[i].setAmount(contents[i].getAmount() - taken);
                amount -= taken;
            }
        }
        player.getInventory().setStorageContents(contents);
    }

    private void bring(Player player, Township town, Load load, int most) {
        Actor actor = real.actor(player).orElse(null);
        if (actor == null) {
            player.closeInventory();
            return;
        }
        int left = helpers.left(player.getUniqueId(), day());
        int loads = Math.min(Math.min(most, left), count(player, load) / load.items());
        if (loads < 1) {
            player.sendActionBar(Component.text(left < 1 ? "Für heute hast du genug geholfen, morgen gern wieder."
                : "Dafür brauchst du " + load.text() + ".", NamedTextColor.YELLOW));
            return;
        }
        int taken = new Hands(pulse.realm(), day()).donate(town.id(), actor, load.good(), loads);
        if (taken < 1) {
            player.sendActionBar(Component.text("Davon wird gerade nichts mehr gebraucht.", NamedTextColor.YELLOW));
            open(player, town);
            return;
        }
        remove(player, load, taken * load.items());
        reward(player, town, taken);
        player.playSound(player.getLocation(), Sound.BLOCK_BARREL_CLOSE, SoundCategory.BLOCKS, 0.6f, 1);
        open(player, town);
    }

    private void reward(Player player, Township town, int loads) {
        helpers.add(player.getUniqueId(), day(), loads);
        purse.earn(player, Source.HELP, (long) loads * Load.REWARD, "Mithilfe in " + town.town().name());
        // Erst der Stand des Orts, dann das Inventar: Geht dazwischen der Strom aus, hat der Ort zu viel, aber nie der Spieler
        changed.run();
        player.saveData();
    }

    // --------------------------------------------------------------- Bündel

    /** Der Bau, an dem gerade gearbeitet wird und wo noch etwas zu tun ist, sonst null. */
    private Goal site(Township town) {
        Project project = town.settlement().project();
        if (project == null || project.phase() != Project.Phase.BAU || project.left() < 2 || !town.settlement().grows()) {
            return null;
        }
        boolean blocked = works.sites(town.town()).stream()
            .anyMatch(site -> site.building() == project.number() && site.state() == Works.State.RUHT);
        return blocked ? null : pulse.realm().goals(town.id()).stream().filter(goal -> goal.number() == project.number())
            .filter(goal -> goal.x() != 0 || goal.z() != 0).findFirst().orElse(null);
    }

    public boolean hasSite(Township town) {
        return site(town) != null;
    }

    private void take(Player player, Township town) {
        Goal site = site(town);
        Location goal = site == null ? null : front(town, site);
        if (real.actor(player).isEmpty() || helpers.left(player.getUniqueId(), day()) < 1) {
            player.sendActionBar(Component.text("Für heute hast du genug geholfen, morgen gern wieder.", NamedTextColor.YELLOW));
        } else if (goal == null) {
            player.sendActionBar(Component.text("Gerade gibt es nichts zu tragen.", NamedTextColor.YELLOW));
        } else {
            drop(player.getUniqueId());
            bundles.put(player.getUniqueId(), new Bundle(town, site.number(), goal));
            Props mark = new Props(key);
            marks.put(player.getUniqueId(), mark);
            player.playSound(player.getLocation(), Sound.ITEM_BUNDLE_INSERT, SoundCategory.PLAYERS, 0.8f, 0.8f);
        }
    }

    /** Auf der Straße vor dem Bauplatz. */
    private Location front(Township town, Goal site) {
        Parcel parcel = grounds.parcel(town.town(), site).orElse(null);
        if (parcel == null) {
            return town.at(site);
        }
        double x = parcel.x() + 0.5 + parcel.street().dx * (parcel.width() / 2 + 2);
        double z = parcel.z() + 0.5 + parcel.street().dz * (parcel.depth() / 2 + 2);
        Location spot = town.ground(x, z);
        return spot == null ? town.at(site) : spot;
    }

    /** Jede Sekunde: Wer sein Bündel an der Baustelle hat, legt es ab. */
    public void tick() {
        for (Map.Entry<UUID, Bundle> entry : List.copyOf(bundles.entrySet())) {
            Player player = Bukkit.getPlayer(entry.getKey());
            Bundle bundle = entry.getValue();
            Actor actor = player == null ? null : real.actor(player).orElse(null);
            if (actor == null || player.isDead() || ++bundle.seconds > PATIENCE
                || player.getLocation().distance(bundle.goal) > LOST) {
                drop(entry.getKey());
                if (player != null) {
                    player.sendActionBar(Component.text("Das Bündel liegt wieder im Lager.", NamedTextColor.GRAY));
                }
                continue;
            }
            if (player.getLocation().distance(bundle.goal) > ARRIVED) {
                String name = Bulletin.name(pulse.realm(), bundle.town.settlement(), bundle.building);
                marks.get(entry.getKey()).show("ziel", () -> {
                    marks.get(entry.getKey()).block(bundle.goal.clone().subtract(0.35, 0, 0.35),
                        Material.STRIPPED_SPRUCE_LOG.createBlockData(), 0.7, 0.25, 0.7);
                    marks.get(entry.getKey()).text(bundle.goal.clone().add(0, 0.9, 0),
                        Component.text("Bündel hier ablegen", NamedTextColor.GOLD), 0.8);
                });
                player.sendActionBar(Component.text("Bündel: " + name + ", noch "
                    + Math.round(player.getLocation().distance(bundle.goal)) + " Blöcke", NamedTextColor.GOLD));
                continue;
            }
            deliver(player, actor, bundle);
        }
    }

    private void deliver(Player player, Actor actor, Bundle bundle) {
        drop(player.getUniqueId());
        Project project = bundle.town.settlement().project();
        int done = project == null || project.number() != bundle.building || helpers.left(player.getUniqueId(), day()) < 1 ? 0
            : new Hands(pulse.realm(), day()).build(bundle.town.id(), actor, 1);
        if (done < 1) {
            player.sendActionBar(Component.text("Hier ist inzwischen alles da. Danke trotzdem!", NamedTextColor.GRAY));
            return;
        }
        pulse.helped(bundle.town.id());
        reward(player, bundle.town, done);
        player.playSound(player.getLocation(), Sound.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 0.8f, 0.9f);
    }

    private void drop(UUID player) {
        bundles.remove(player);
        Props mark = marks.remove(player);
        if (mark != null) {
            mark.clear();
        }
    }

    public void close() {
        List.copyOf(bundles.keySet()).forEach(this::drop);
    }
}
