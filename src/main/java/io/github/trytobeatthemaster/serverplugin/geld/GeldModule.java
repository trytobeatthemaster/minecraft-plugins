package io.github.trytobeatthemaster.serverplugin.geld;

import io.github.trytobeatthemaster.serverplugin.welten.Maps;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Weihnachtstaler: Konten, Befehl /taler und was beim Betreten des Servers dazu zu sagen ist. */
public final class GeldModule implements TabExecutor, Listener {

    private static final String ADMIN_PERMISSION = "geld.verwalten";

    private static final int GREETING_TICKS = 60;

    private final Predicate<Player> playing;
    private final BankFile file;
    private final Bank bank;
    private final Purse purse;
    private final PurseMenu menu;
    private final SellMenu sales;
    /** Stand beim Abmelden, damit man erfährt, was in der Zwischenzeit ankam. */
    private final NamespacedKey leftWithKey;

    /** playing: Wer gerade in einem Spiel ist, bekommt kein Menü. */
    public GeldModule(JavaPlugin plugin, Predicate<Player> playing) {
        this.playing = playing;
        file = new BankFile(plugin.getDataFolder().toPath().resolve("taler.tsv"), Clock.systemDefaultZone(), plugin.getLogger());
        bank = file.bank();
        purse = new Purse(bank, file::isReadOnly);
        menu = new PurseMenu(purse, playing);
        sales = new SellMenu(plugin, purse, playing, menu::open);
        menu.onSell(sales::open);
        leftWithKey = Maps.key(plugin, "taler_beim_abmelden");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        var command = plugin.getCommand("taler");
        command.setExecutor(this);
        command.setTabCompleter(this);
        Bukkit.getOnlinePlayers().forEach(this::arrive); // nach einem Plugin-Reload
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::greet), GREETING_TICKS, GREETING_TICKS);
    }

    public Purse purse() {
        return purse;
    }

    public PurseMenu menu() {
        return menu;
    }

    /** at: Steht jemand auf dem Weihnachtsmarkt? Dort bringt Verkaufen mehr. way: wo er ist, null wenn es keinen gibt. */
    public void setMarket(Predicate<Player> at, Function<Player, String> way) {
        sales.setMarket(at, way);
        menu.setWayToMarket(way);
    }

    /** Als letztes Modul aufrufen, damit Auszahlungen beim Abbruch eines Spiels noch ankommen. */
    public void disable() {
        // Beim Herunterfahren gibt es für Plugins kein PlayerQuitEvent mehr
        Bukkit.getOnlinePlayers().forEach(this::leave);
        file.close();
    }

    // --------------------------------------------------------- Kommen und Gehen

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        arrive(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        leave(event.getPlayer());
        purse.forget(event.getPlayer());
    }

    private void arrive(Player player) {
        if (purse.isClosed()) {
            player.sendMessage(Purse.CLOSED);
            return;
        }
        if (bank.register(player.getUniqueId(), player.getName())) {
            player.sendMessage(Purse.info("Hier zahlt man mit Weihnachtstalern. Du hast " + Taler.format(Bank.START)
                + " zum Start. Mehr bekommst du, wenn du Rohstoffe verkaufst oder Weihnachtsbauten entdeckst. ").append(Purse.link("[Konto öffnen]", "/taler")));
        }
        var data = player.getPersistentDataContainer();
        long received = purse.balance(player) - data.getOrDefault(leftWithKey, PersistentDataType.LONG, Long.MAX_VALUE);
        data.remove(leftWithKey);
        if (received > 0) {
            player.sendMessage(Purse.info("Während du weg warst, kamen " + Taler.format(received) + " an. ")
                .append(Purse.link("[Verlauf]", "/taler verlauf")));
        }
    }

    /** Läuft regelmäßig, damit der Gruß auch kommt, wenn jemand über Mitternacht spielt oder erst später richtig da ist. */
    private void greet(Player player) {
        if (!playing.test(player) && !Purse.isResting(player) && purse.leftToday(player, Source.DAILY) > 0) {
            long paid = purse.earn(player, Source.DAILY, Source.DAILY.perDay(), Source.DAILY.title());
            Purse.tell(player, "Schön, dass du da bist! Dein Tagesgruß: " + Taler.format(paid) + ".");
        }
    }

    private void leave(Player player) {
        if (purse.isClosed()) {
            return;
        }
        player.getPersistentDataContainer().set(leftWithKey, PersistentDataType.LONG, purse.balance(player));
    }

    // ------------------------------------------------------------------- Befehl

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (purse.isClosed()) {
            sender.sendMessage(Purse.CLOSED);
            return true;
        }
        String action = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (action.equals("geben") || action.equals("setzen")) {
            return manage(sender, action.equals("geben"), args);
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Das geht nur im Spiel. Hier gehen /taler geben und /taler setzen."));
            return true;
        }
        switch (action) {
            case "" -> menu.open(player);
            case "verkaufen" -> sales.open(player);
            case "verlauf" -> menu.sendHistory(player);
            case "senden" -> {
                return send(player, args);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private boolean send(Player player, String[] args) {
        if (args.length != 3) {
            return false;
        }
        UUID to = find(args[1]);
        OptionalLong amount = Taler.parse(args[2]);
        if (to == null) {
            Purse.tell(player, args[1] + " war noch nie hier.");
        } else if (to.equals(player.getUniqueId())) {
            Purse.tell(player, "Dir selbst brauchst du nichts zu schicken.");
        } else if (amount.isEmpty() || amount.getAsLong() == 0) {
            Purse.tell(player, "Der Betrag muss eine ganze Zahl ab 1 sein.");
        } else {
            purse.send(player, to, name(to), amount.getAsLong());
        }
        return true;
    }

    private boolean manage(CommandSender sender, boolean give, String[] args) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            sender.sendMessage(Purse.info("Das dürfen nur Admins."));
            return true;
        }
        if (args.length != 3) {
            return false;
        }
        UUID id = find(args[1]);
        OptionalLong amount = Taler.parse(args[2]);
        if (id == null || amount.isEmpty()) {
            sender.sendMessage(Purse.info(id == null ? args[1] + " war noch nie hier."
                : "Der Betrag muss eine ganze Zahl von 0 bis " + Taler.number(Taler.MAX) + " sein."));
            return true;
        }
        Player player = Bukkit.getPlayer(id);
        if (!give) {
            bank.set(id, amount.getAsLong(), "Neu gesetzt von " + sender.getName());
        } else if (player != null) {
            purse.refund(player, amount.getAsLong(), "Von " + sender.getName());
        } else {
            bank.deposit(id, amount.getAsLong(), "Von " + sender.getName());
        }
        sender.sendMessage(Purse.info(name(id) + " hat jetzt " + Taler.format(bank.balance(id)) + "."));
        return true;
    }

    /** Findet Spieler unter ihrem Nickname und unter ihrem echten Namen, auch wenn sie offline sind. */
    private UUID find(String name) {
        return Bukkit.getOnlinePlayers().stream().filter(player -> player.getName().equalsIgnoreCase(name))
            .<UUID>map(Player::getUniqueId).findFirst().or(() -> bank.find(name)).orElse(null);
    }

    private String name(UUID id) {
        Player player = Bukkit.getPlayer(id);
        return player != null ? player.getName() : bank.owners().get(id);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        boolean admin = sender.hasPermission(ADMIN_PERMISSION);
        String action = args[0].toLowerCase(Locale.ROOT);
        boolean manages = admin && (action.equals("geben") || action.equals("setzen"));
        Stream<String> options = switch (args.length) {
            case 1 -> admin ? Stream.of("verkaufen", "senden", "verlauf", "geben", "setzen")
                : Stream.of("verkaufen", "senden", "verlauf");
            case 2 -> manages ? Stream.concat(Bukkit.getOnlinePlayers().stream().map(Player::getName),
                    bank.owners().values().stream()).distinct()
                : action.equals("senden") && sender instanceof Player player ? menu.receivers(player).values().stream()
                : Stream.empty();
            case 3 -> manages || action.equals("senden") ? Stream.of("10", "50", "100") : Stream.empty();
            default -> Stream.empty();
        };
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(option -> option.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }
}
