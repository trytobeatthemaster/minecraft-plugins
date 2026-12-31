package io.github.trytobeatthemaster.serverplugin.nick;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import io.github.trytobeatthemaster.serverplugin.Menu;
import io.papermc.paper.persistence.PersistentDataContainerView;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Befehle /nick und /skin. Beides bleibt gespeichert, bis man es zurücksetzt. */
public final class NickModule implements TabExecutor, Listener {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final String TEXTURES = "textures";
    private static final long APPLY_DELAY_TICKS = 5;

    private record FestiveSkin(String id, String title, ProfileProperty texture) {
    }

    private final JavaPlugin plugin;
    private final Predicate<Player> locked;
    private final NamespacedKey nickKey;
    private final NamespacedKey skinKey;
    private final NamespacedKey signatureKey;
    private final List<FestiveSkin> festiveSkins;
    /** Echte Profile aller Spieler, die online sind. */
    private final Map<UUID, PlayerProfile> originals = new HashMap<>();
    /** Nicks von Spielern, die nicht da sind. Der Server liest sie sonst jedes Mal von der Platte. */
    private final Map<UUID, Optional<String>> absentNicks = new HashMap<>();

    /** locked: Wer gerade nicht wechseln darf, etwa mitten im Minispiel. */
    public NickModule(JavaPlugin plugin, Predicate<Player> locked) {
        this.plugin = plugin;
        this.locked = locked;
        nickKey = new NamespacedKey(plugin, "nick");
        skinKey = new NamespacedKey(plugin, "skin");
        signatureKey = new NamespacedKey(plugin, "skin_signatur");
        festiveSkins = loadFestiveSkins();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        for (String name : List.of("nick", "skin")) {
            var command = plugin.getCommand(name);
            command.setExecutor(this);
            command.setTabCompleter(this);
        }
        Bukkit.getOnlinePlayers().forEach(this::remember); // nach einem Plugin-Reload
    }

    /** Vor dem Entladen zeigt jeder wieder sein echtes Profil, die Auswahl bleibt gespeichert. */
    public void disable() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            restoreOriginal(player);
        }
        originals.clear();
    }

    // ---------------------------------------------------------- Profil setzen

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        remember(event.getPlayer());
    }

    /** Der Server führt Spieler unter dem echten Namen, deshalb vor dem Abmelden zurücktauschen. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        restoreOriginal(player);
        originals.remove(player.getUniqueId());
        absentNicks.put(player.getUniqueId(), nickIn(player.getPersistentDataContainer()));
    }

    /** Alle Namen, unter denen man ihn kennt: Nick und, wenn er da ist, sein Konto. */
    public List<String> names(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) {
            return absentNicks.computeIfAbsent(id, absent -> nickIn(Bukkit.getOfflinePlayer(absent).getPersistentDataContainer()))
                .stream().toList();
        }
        return Stream.concat(nickIn(player.getPersistentDataContainer()).stream(),
            Optional.ofNullable(originals.get(id)).map(PlayerProfile::getName).stream()).toList();
    }

    private Optional<String> nickIn(PersistentDataContainerView data) {
        return Optional.ofNullable(data.get(nickKey, PersistentDataType.STRING));
    }

    private void remember(Player player) {
        originals.put(player.getUniqueId(), player.getPlayerProfile());
        if (isDisguised(player)) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    apply(player);
                }
            }, APPLY_DELAY_TICKS);
        }
    }

    private boolean isDisguised(Player player) {
        var data = player.getPersistentDataContainer();
        return data.has(nickKey) || data.has(skinKey);
    }

    private void restoreOriginal(Player player) {
        PlayerProfile original = originals.get(player.getUniqueId());
        if (original != null && isDisguised(player)) {
            player.setPlayerProfile(original.clone());
            player.displayName(null);
            player.playerListName(null);
        }
    }

    private void apply(Player player) {
        PlayerProfile original = originals.get(player.getUniqueId());
        var data = player.getPersistentDataContainer();
        String nick = data.get(nickKey, PersistentDataType.STRING);
        PlayerProfile profile = Bukkit.createProfileExact(player.getUniqueId(), nick == null ? original.getName() : nick);
        profile.setProperties(original.getProperties());
        String skin = data.get(skinKey, PersistentDataType.STRING);
        if (skin != null) {
            profile.setProperty(new ProfileProperty(TEXTURES, skin, data.get(signatureKey, PersistentDataType.STRING)));
        }
        player.setPlayerProfile(profile);
        Component shown = nick == null ? null : Component.text(nick);
        player.displayName(shown);
        player.playerListName(shown);
    }

    // ------------------------------------------------------------------ Nick

    private void setNick(Player player, String nick) {
        if (nick.equalsIgnoreCase("reset")) {
            player.getPersistentDataContainer().remove(nickKey);
            apply(player);
            tell(player, "Du heißt wieder " + player.getName() + ".");
            return;
        }
        if (!NAME.matcher(nick).matches()) {
            tell(player, "Erlaubt sind 3 bis 16 Zeichen: Buchstaben, Zahlen und Unterstrich.");
            return;
        }
        if (isTaken(player, nick)) {
            tell(player, "So heißt schon jemand anderes auf dem Server.");
            return;
        }
        player.getPersistentDataContainer().set(nickKey, PersistentDataType.STRING, nick);
        apply(player);
        tell(player, "Du heißt jetzt " + nick + ". Zurück mit /nick reset");
    }

    private boolean isTaken(Player self, String nick) {
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.equals(self) && (other.getName().equalsIgnoreCase(nick)
                || nick.equalsIgnoreCase(originals.get(other.getUniqueId()).getName()))) {
                return true;
            }
        }
        var known = Bukkit.getOfflinePlayerIfCached(nick);
        return known != null && !known.getUniqueId().equals(self.getUniqueId());
    }

    // ------------------------------------------------------------------ Skin

    private void setSkin(Player player, ProfileProperty texture, String title) {
        var data = player.getPersistentDataContainer();
        data.set(skinKey, PersistentDataType.STRING, texture.getValue());
        if (texture.getSignature() == null) {
            data.remove(signatureKey);
        } else {
            data.set(signatureKey, PersistentDataType.STRING, texture.getSignature());
        }
        apply(player);
        tell(player, "Neuer Skin: " + title + ". Zurück mit /skin reset");
    }

    private void resetSkin(Player player) {
        player.getPersistentDataContainer().remove(skinKey);
        player.getPersistentDataContainer().remove(signatureKey);
        apply(player);
        tell(player, "Du trägst wieder deinen eigenen Skin.");
    }

    /** Holt den Skin eines beliebigen Minecraft-Accounts von Mojang, ohne den Server anzuhalten. */
    private void copySkin(Player player, String account) {
        if (!NAME.matcher(account).matches()) {
            tell(player, "Das ist kein gültiger Minecraft-Name.");
            return;
        }
        tell(player, "Hole den Skin von " + account + " ...");
        Bukkit.createProfile(account).update().whenComplete((profile, error) -> {
            if (!plugin.isEnabled()) {
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) {
                    return;
                }
                ProfileProperty texture = error != null || profile == null ? null : textureOf(profile);
                if (texture == null) {
                    tell(player, "Keinen Skin für " + account + " gefunden.");
                } else if (locked.test(player)) {
                    tellLocked(player);
                } else {
                    setSkin(player, texture, account);
                }
            });
        });
    }

    private static ProfileProperty textureOf(PlayerProfile profile) {
        return profile.getProperties().stream()
            .filter(property -> property.getName().equals(TEXTURES)).findFirst().orElse(null);
    }

    // ----------------------------------------------------------- Weihnachtsskins

    private List<FestiveSkin> loadFestiveSkins() {
        List<FestiveSkin> skins = new ArrayList<>();
        try (InputStream file = plugin.getResource("weihnachtsskins.yml")) {
            if (file == null) {
                return skins;
            }
            var yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(file, StandardCharsets.UTF_8));
            for (String id : yaml.getKeys(false)) {
                String value = yaml.getString(id + ".value", "");
                String signature = yaml.getString(id + ".signature", "");
                if (!value.isEmpty() && !signature.isEmpty()) {
                    skins.add(new FestiveSkin(id, yaml.getString(id + ".title", id),
                        new ProfileProperty(TEXTURES, value, signature)));
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Weihnachtsskins nicht lesbar", e);
        }
        return skins;
    }

    /** Textur eines Weihnachtsskins, null wenn es ihn nicht gibt. */
    public ProfileProperty festiveTexture(String id) {
        return festiveSkins.stream().filter(skin -> skin.id().equals(id)).map(FestiveSkin::texture).findFirst().orElse(null);
    }

    private void openMenu(Player player) {
        if (festiveSkins.isEmpty()) {
            tell(player, "Die Weihnachtsskins fehlen noch. Nutze /skin <Minecraft-Name>.");
            return;
        }
        String current = player.getPersistentDataContainer().get(skinKey, PersistentDataType.STRING);
        Menu menu = new Menu(Component.text("Weihnachtsskins", NamedTextColor.DARK_RED), 3);
        int slot = 10;
        for (FestiveSkin skin : festiveSkins) {
            boolean active = skin.texture().getValue().equals(current);
            menu.button(slot, head(skin), Component.text(skin.title(), active ? NamedTextColor.GREEN : NamedTextColor.GOLD),
                List.of(Component.text(active ? "Trägst du gerade" : "Klicken zum Anziehen", NamedTextColor.GRAY)), active,
                clicker -> {
                    clicker.closeInventory();
                    if (locked.test(clicker)) {
                        tellLocked(clicker);
                    } else {
                        setSkin(clicker, skin.texture(), skin.title());
                    }
                });
            slot += 2;
        }
        menu.button(22, new ItemStack(Material.BARRIER), Component.text("Eigener Skin", NamedTextColor.RED),
            List.of(Component.text("Zurück zum Original", NamedTextColor.GRAY)), false, clicker -> {
                clicker.closeInventory();
                if (locked.test(clicker)) {
                    tellLocked(clicker);
                } else {
                    resetSkin(clicker);
                }
            });
        menu.open(player);
    }

    private static ItemStack head(FestiveSkin skin) {
        PlayerProfile profile = Bukkit.createProfile(UUID.nameUUIDFromBytes(skin.id().getBytes(StandardCharsets.UTF_8)));
        profile.setProperty(skin.texture());
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        head.editMeta(SkullMeta.class, meta -> meta.setPlayerProfile(profile));
        return head;
    }

    // --------------------------------------------------------------- Befehle

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Das geht nur im Spiel."));
            return true;
        }
        if (locked.test(player)) {
            tellLocked(player);
            return true;
        }
        boolean nick = command.getName().equals("nick");
        if (args.length == 0 && !nick) {
            openMenu(player);
            return true;
        }
        if (args.length != 1) {
            return false;
        }
        if (nick) {
            setNick(player, args[0]);
        } else if (args[0].equalsIgnoreCase("reset")) {
            resetSkin(player);
        } else {
            copySkin(player, args[0]);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length == 1 && "reset".startsWith(args[0].toLowerCase(java.util.Locale.ROOT))
            ? List.of("reset") : List.of();
    }

    private static void tellLocked(Player player) {
        tell(player, "Während eines Spiels geht das nicht.");
    }

    private static void tell(Player player, String text) {
        player.sendMessage(Component.text("☃ ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE)));
    }
}
