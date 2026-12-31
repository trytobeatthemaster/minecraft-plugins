package io.github.trytobeatthemaster.serverplugin.gebiet;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import io.papermc.paper.event.entity.ItemTransportingEntityValidateTargetEvent;
import io.papermc.paper.event.player.PlayerInsertLecternBookEvent;
import java.util.List;
import java.util.Set;
import org.bukkit.Fluid;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Chest;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Camel;
import org.bukkit.entity.ChestBoat;
import org.bukkit.entity.Display;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.block.SculkBloomEvent;
import org.bukkit.event.block.SpongeAbsorbEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketEntityEvent;
import org.bukkit.event.player.PlayerBucketEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerEggThrowEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerTakeLecternBookEvent;
import org.bukkit.event.world.PortalCreateEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Hält gesperrte Gebiete unverändert, damit dort noch Kartenstücke ausgetauscht werden können. Was das Plugin selbst baut
 * (Bautrupp, Siedlungen, Förster, Weltbau), löst keines dieser Ereignisse aus und bleibt deshalb erlaubt.
 */
final class BuildRules implements Listener {

    /** Anklicken verändert nichts oder stellt sich von selbst zurück. Alles andere, auch jede Kiste, bleibt zu. */
    private static final Set<Material> USABLE = Set.of(Material.BELL, Material.CRAFTING_TABLE, Material.ENDER_CHEST, Material.STONECUTTER,
        Material.LOOM, Material.CARTOGRAPHY_TABLE, Material.GRINDSTONE, Material.SMITHING_TABLE, Material.ENCHANTING_TABLE, Material.LECTERN);
    /** Was man in der Hand benutzen darf, während man auf einen Block schaut. Essbares und Blöcke entscheiden sich woanders. */
    private static final Set<Material> HARMLESS = Set.of(Material.BOW, Material.CROSSBOW, Material.TRIDENT, Material.SHIELD, Material.SPYGLASS,
        Material.ENDER_PEARL, Material.MAP, Material.FILLED_MAP, Material.WRITTEN_BOOK, Material.WRITABLE_BOOK, Material.GOAT_HORN,
        Material.COMPASS, Material.SNOWBALL, Material.EGG, Material.FIREWORK_ROCKET, Material.SPLASH_POTION, Material.LINGERING_POTION,
        Material.FISHING_ROD, Material.MILK_BUCKET, Material.WIND_CHARGE, Material.EXPERIENCE_BOTTLE);
    private static final int CLICK_REACH = 6;
    private static final Set<Material> TRAMPLED = Set.of(Material.FARMLAND, Material.TURTLE_EGG);
    private static final Set<EntityDamageEvent.DamageCause> EXPLOSIONS =
        Set.of(EntityDamageEvent.DamageCause.ENTITY_EXPLOSION, EntityDamageEvent.DamageCause.BLOCK_EXPLOSION);
    /** Im Uhrzeigersinn, siehe {@link #otherHalf}. */
    private static final List<BlockFace> SIDES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);

    private final Territory land;

    BuildRules(Territory land) {
        this.land = land;
    }

    private void protect(Player player, Block block, Cancellable event, String text) {
        if (land.isLocked(block) && !land.mayBuild(player)) {
            event.setCancelled(true);
            land.refuse(player, block.getLocation(), text);
        }
    }

    private void protect(Player player, Entity entity, Cancellable event, String text) {
        if (land.isLocked(entity) && !land.mayBuild(player)) {
            event.setCancelled(true);
            land.refuse(player, entity.getLocation(), text);
        }
    }

    private void protect(Block block, Cancellable event) {
        if (land.isLocked(block)) {
            event.setCancelled(true);
        }
    }

    /** Die zweite Hälfte einer Doppelkiste. Sie kann jenseits der Grenze stehen, null bei allem anderen. */
    private static Block otherHalf(Block block) {
        if (!(block.getBlockData() instanceof Chest chest) || chest.getType() == Chest.Type.SINGLE) {
            return null;
        }
        int turn = chest.getType() == Chest.Type.LEFT ? 1 : 3;
        return block.getRelative(SIDES.get((SIDES.indexOf(chest.getFacing()) + turn) % 4));
    }

    /** Der Block selbst oder seine zweite Kistenhälfte, je nachdem, was gesperrt ist. Null, wenn beides offen ist. */
    private Block lockedPart(Block block) {
        if (land.isLocked(block)) {
            return block;
        }
        Block other = otherHalf(block);
        return other != null && land.isLocked(other) ? other : null;
    }

    private boolean isAtEdge(Block locked) {
        return SIDES.stream().anyMatch(side -> !land.isLocked(locked.getRelative(side)));
    }

    // ------------------------------------------------------------------ Spieler

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block locked = lockedPart(event.getBlock());
        if (locked != null) {
            protect(event.getPlayer(), locked, event, Notices.BUILD);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        protect(event.getPlayer(), event.getBlock(), event, Notices.BUILD);
        if (event instanceof BlockMultiPlaceEvent both) {
            both.getReplacedBlockStates().forEach(state -> protect(event.getPlayer(), state.getBlock(), event, Notices.BUILD));
        }
        // Eine Kiste, die sich mit einer im gesperrten Gebiet verbinden würde, gäbe deren Inhalt frei
        if (!event.isCancelled() && !land.mayBuild(event.getPlayer()) && lockedPart(event.getBlock()) != null) {
            event.setCancelled(true);
            land.notices.tell(event.getPlayer(), Notices.CHEST);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlaced(BlockPlaceEvent event) {
        Block block = event.getBlock();
        if (block.getWorld().equals(land.world) && !land.isLocked(block)) {
            land.regions.built(land.at(block.getLocation()), event.getPlayer().getUniqueId(), event.getPlayer().getName(), 1);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEmpty(PlayerBucketEmptyEvent event) {
        bucket(event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFill(PlayerBucketFillEvent event) {
        bucket(event);
    }

    private void bucket(PlayerBucketEvent event) {
        protect(event.getPlayer(), event.getBlock(), event, Notices.BUILD);
    }

    /** Erst nach den Werkzeugen des Plugins, die ihren Klick selbst abfangen. Ohne ignoreCancelled, siehe dort. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Block clicked = event.getClickedBlock();
        if (clicked == null && event.getItem() != null && event.getItem().getType().name().endsWith("_SPAWN_EGG")) {
            // Spawneier wirken auch auf Wasser, das meldet das Spiel als Klick in die Luft
            clicked = player.getTargetBlockExact(CLICK_REACH, FluidCollisionMode.SOURCE_ONLY);
        }
        Block block = clicked == null || event.getAction() == Action.LEFT_CLICK_BLOCK ? null : lockedPart(clicked);
        if (block == null || land.mayBuild(player)) {
            return;
        }
        if (event.getAction() == Action.PHYSICAL) {
            if (TRAMPLED.contains(block.getType())) {
                event.setCancelled(true);
            }
            return;
        }
        boolean refused = false;
        ItemStack item = event.getItem();
        // Nur was auf Klicks reagiert: Eine Absage hier sperrt auch das Boot in der Hand und den Block für die offene Seite
        if (event.useInteractedBlock() != Event.Result.DENY && block.getType().isInteractable() && !isUsable(block.getType())) {
            event.setUseInteractedBlock(Event.Result.DENY);
            refused = true;
        }
        if (item != null && event.useItemInHand() != Event.Result.DENY && !isHarmless(item, block)) {
            event.setUseItemInHand(Event.Result.DENY);
            refused = true;
        }
        if (refused) {
            land.refuse(player, block.getLocation(), Notices.TOUCH);
        }
    }

    private static boolean isUsable(Material type) {
        return USABLE.contains(type) || Tag.DOORS.isTagged(type) || Tag.TRAPDOORS.isTagged(type) || Tag.FENCE_GATES.isTagged(type)
            || Tag.BUTTONS.isTagged(type);
    }

    /** Wofür es ein eigenes Ereignis gibt (Blöcke, Eimer, Bilder, Rüstungsständer, Loren), das entscheidet dort. */
    private static boolean isHarmless(ItemStack item, Block block) {
        Material type = item.getType();
        return type.isBlock() || type.isEdible() || HARMLESS.contains(type) || Tag.ITEMS_BOATS.isTagged(type) || Tag.ITEMS_CHEST_BOATS.isTagged(type)
            || type.name().endsWith("BUCKET") || type == Material.POTION && !Tag.CONVERTIBLE_TO_MUD.isTagged(block.getType());
    }

    @EventHandler(ignoreCancelled = true)
    public void onLecternTake(PlayerTakeLecternBookEvent event) {
        protect(event.getPlayer(), event.getLectern().getBlock(), event, Notices.TOUCH);
    }

    @EventHandler(ignoreCancelled = true)
    public void onLecternInsert(PlayerInsertLecternBookEvent event) {
        protect(event.getPlayer(), event.getBlock(), event, Notices.TOUCH);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHang(HangingPlaceEvent event) {
        if (event.getPlayer() == null) {
            if (land.isLocked(event.getEntity())) {
                event.setCancelled(true);
            }
        } else {
            protect(event.getPlayer(), event.getEntity(), event, Notices.BUILD);
        }
    }

    /** Rüstungsständer, Loren und Kristalle. Boote dürfen zum Weiterreisen ins Wasser, siehe {@link Travel}. */
    @EventHandler(ignoreCancelled = true)
    public void onPlaceEntity(EntityPlaceEvent event) {
        if (event.getEntity() instanceof Boat) {
            return;
        }
        if (event.getPlayer() != null) {
            protect(event.getPlayer(), event.getEntity(), event, Notices.BUILD);
        } else if (land.isLocked(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------- Tiere und Figuren

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        interact(event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractAt(PlayerInteractAtEntityEvent event) {
        interact(event);
    }

    private void interact(PlayerInteractEntityEvent event) {
        Entity entity = event.getRightClicked();
        boolean fine = switch (entity) {
            // Reden und handeln verändert den Ort nicht, dazu kommen die Figuren des Plugins
            case Player player -> true;
            case AbstractVillager villager -> true;
            case Interaction interaction -> true;
            case Display display -> true;
            case Enemy enemy -> true;
            case ChestBoat boat -> Travel.isBrought(boat);
            case Boat boat -> true;
            case Minecart cart -> Travel.isBrought(cart);
            default -> isOwned(entity);
        };
        if (!fine) {
            protect(event.getPlayer(), entity, event, entity instanceof LivingEntity && !(entity instanceof ArmorStand) ? Notices.ANIMAL : Notices.TOUCH);
        }
    }

    /** Gezähmt, gesattelt, mit Geschirr oder aus einem offenen Gebiet mitgebracht. Kamele gelten dem Spiel immer als gezähmt. */
    static boolean isOwned(Entity entity) {
        return Travel.isBrought(entity)
            || entity instanceof Tameable pet && pet.isTamed() && (pet.getOwnerUniqueId() != null || !(pet instanceof Camel))
            || entity instanceof LivingEntity living && (wears(living, EquipmentSlot.SADDLE) || wears(living, EquipmentSlot.BODY));
    }

    private static boolean wears(LivingEntity entity, EquipmentSlot slot) {
        return entity.canUseEquipmentSlot(slot) && entity.getEquipment() != null && !entity.getEquipment().getItem(slot).isEmpty();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity victim = event.getEntity();
        if (victim instanceof Player || victim instanceof Enemy || !land.isLocked(victim)) {
            return;
        }
        if (event.getDamageSource().getCausingEntity() instanceof Player player) {
            boolean defence = victim instanceof Mob mob && player.equals(mob.getTarget());
            boolean own = player.getUniqueId().equals(Travel.owner(victim));
            if (!defence && !own) {
                protect(player, victim, event, victim instanceof ArmorStand || victim instanceof Hanging || victim instanceof AbstractVillager
                    ? Notices.TOUCH : Notices.ANIMAL);
            }
        } else if (EXPLOSIONS.contains(event.getCause())) {
            // Wer das TNT gelegt hat, weiß das Spiel nicht immer
            event.setCancelled(true);
        } else if ((victim instanceof ArmorStand || victim instanceof Hanging) && event.getCause() != EntityDamageEvent.DamageCause.KILL
            && event.getCause() != EntityDamageEvent.DamageCause.VOID) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent event) {
        if (event.getCause() == HangingBreakEvent.RemoveCause.PHYSICS || event.getCause() == HangingBreakEvent.RemoveCause.OBSTRUCTION) {
            return;
        }
        if (event instanceof HangingBreakByEntityEvent by && by.getDamageSource().getCausingEntity() instanceof Player player) {
            protect(player, event.getEntity(), event, Notices.TOUCH);
        } else if (land.isLocked(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onLeash(PlayerLeashEntityEvent event) {
        if (!isOwned(event.getEntity())) {
            protect(event.getPlayer(), event.getEntity(), event, Notices.ANIMAL);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSplash(PotionSplashEvent event) {
        if (event.getPotion().getShooter() instanceof Player player && !land.mayBuild(player)) {
            event.getAffectedEntities().stream().filter(this::isWild).toList().forEach(entity -> event.setIntensity(entity, 0));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCloud(AreaEffectCloudApplyEvent event) {
        if (event.getEntity().getSource() instanceof Player player && !land.mayBuild(player)) {
            event.getAffectedEntities().removeIf(this::isWild);
        }
    }

    private boolean isWild(LivingEntity entity) {
        return !(entity instanceof Player) && !(entity instanceof Enemy) && land.isLocked(entity) && !isOwned(entity);
    }

    /** Futter in der Hand soll kein Tier aus dem Gebiet locken. */
    @EventHandler(ignoreCancelled = true)
    public void onTempt(EntityTargetLivingEntityEvent event) {
        if (event.getReason() == EntityTargetEvent.TargetReason.TEMPT && land.isLocked(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEntity(PlayerBucketEntityEvent event) {
        protect(event.getPlayer(), event.getEntity(), event, Notices.ANIMAL);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() == PlayerFishEvent.State.CAUGHT_ENTITY && event.getCaught() instanceof Mob mob && !(mob instanceof Enemy)) {
            protect(event.getPlayer(), mob, event, Notices.ANIMAL);
        }
    }

    @EventHandler
    public void onEgg(PlayerEggThrowEvent event) {
        if (land.isLocked(event.getEgg()) && !land.mayBuild(event.getPlayer())) {
            event.setHatching(false);
        }
    }

    // --------------------------------------------------------- Was von selbst geschieht

    /** Trichter, Trichterloren, Spender und Werkbänke mit Redstone: nichts über die Grenze, und keine Lore lädt drüben etwas ein. */
    @EventHandler(ignoreCancelled = true)
    public void onMove(InventoryMoveItemEvent event) {
        boolean from = isLocked(event.getSource());
        boolean to = isLocked(event.getDestination());
        if (from != to || from && (event.getSource().getHolder(false) instanceof Entity || event.getDestination().getHolder(false) instanceof Entity)) {
            event.setCancelled(true);
        }
    }

    private boolean isLocked(Inventory inventory) {
        if (inventory instanceof DoubleChestInventory chest) {
            return isLocked(chest.getLeftSide()) || isLocked(chest.getRightSide());
        }
        Location spot = inventory.getLocation();
        if (spot == null && inventory.getHolder(false) instanceof BlockInventoryHolder holder) {
            // Der Komposter
            return land.isLocked(holder.getBlock());
        }
        return spot != null && land.isLocked(spot);
    }

    /** Kupfergolems. Es gibt sie nur, wo Spieler sie bauen, also haben sie an Kisten im gesperrten Gebiet nichts zu suchen. */
    @EventHandler
    public void onCarry(ItemTransportingEntityValidateTargetEvent event) {
        if (event.isAllowed() && lockedPart(event.getBlock()) != null) {
            event.setAllowed(false);
        }
    }

    /** Was an einem Block jenseits der Grenze hängt, bleibt hängen, wenn der verschwindet: Fackeln, Leitern, halbe Betten. */
    @EventHandler(ignoreCancelled = true)
    public void onDrop(BlockDestroyEvent event) {
        if (land.isLocked(event.getBlock()) && isAtEdge(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    /** Lava und Betonpulver werden nicht durch Wasser von jenseits der Grenze hart. */
    @EventHandler(ignoreCancelled = true)
    public void onForm(BlockFormEvent event) {
        if (land.isLocked(event.getBlock()) && SIDES.stream().map(event.getBlock()::getRelative).anyMatch(side -> !land.isLocked(side)
            && side.getWorld().isChunkLoaded(side.getX() >> 4, side.getZ() >> 4)
            && side.getWorld().getFluidData(side.getLocation()).getFluidType() != Fluid.EMPTY)) {
            event.setCancelled(true);
        }
    }

    /** Sculk wächst nicht um einen Katalysator, neben dem jemand Monster erlegt. */
    @EventHandler(ignoreCancelled = true)
    public void onSculk(SculkBloomEvent event) {
        protect(event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(land::isLocked);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(land::isLocked);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPrime(TNTPrimeEvent event) {
        protect(event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (event.getPlayer() != null) {
            protect(event.getPlayer(), event.getBlock(), event, Notices.BUILD);
        } else {
            protect(event.getBlock(), event);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        protect(event.getBlock(), event);
    }

    /** Innerhalb des Gebiets darf Wasser laufen, nur nicht hinein. Ein Drachenei, das jemand anschlägt, springt gar nicht. */
    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent event) {
        if (land.isLocked(event.getBlock()) ? event.getBlock().getType() == Material.DRAGON_EGG : land.isLocked(event.getToBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent event) {
        if (land.isLocked(event.getBlock()) && !land.isLocked(event.getSource())) {
            event.setCancelled(true);
        }
    }

    /** Schnee und Eis schmelzen nicht von Fackeln jenseits der Grenze. Feuer darf ausgehen. */
    @EventHandler(ignoreCancelled = true)
    public void onFade(BlockFadeEvent event) {
        if (!Tag.FIRE.isTagged(event.getBlock().getType())) {
            protect(event.getBlock(), event);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDecay(LeavesDecayEvent event) {
        protect(event.getBlock(), event);
    }

    /** Eisläufer-Stiefel und Schneegolems. */
    @EventHandler(ignoreCancelled = true)
    public void onEntityForm(EntityBlockFormEvent event) {
        protect(event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonExtendEvent event) {
        if (crosses(event.getBlock(), event.getBlocks(), event.getDirection())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonRetractEvent event) {
        if (crosses(event.getBlock(), event.getBlocks(), event.getDirection())) {
            event.setCancelled(true);
        }
    }

    /** Ein Kolben, der ganz auf einer Seite arbeitet, ist erlaubt, etwa ein Tor einer fertigen Stadt. */
    private boolean crosses(Block piston, List<Block> moved, BlockFace direction) {
        boolean locked = land.isLocked(piston);
        return land.isLocked(piston.getRelative(direction)) != locked
            || moved.stream().anyMatch(block -> land.isLocked(block) != locked || land.isLocked(block.getRelative(direction)) != locked);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        Block block = event.getBlock();
        if (!land.isLocked(block) && block.getBlockData() instanceof org.bukkit.block.data.Directional data
            && land.isLocked(block.getRelative(data.getFacing()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onGrow(StructureGrowEvent event) {
        boolean inside = land.isLocked(event.getLocation());
        if (inside && event.getPlayer() != null && !land.mayBuild(event.getPlayer())) {
            event.setCancelled(true);
        } else if (!inside) {
            event.getBlocks().removeIf(state -> land.isLocked(state.getLocation()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFertilize(BlockFertilizeEvent event) {
        if (event.getPlayer() == null || !land.mayBuild(event.getPlayer())) {
            event.getBlocks().removeIf(state -> land.isLocked(state.getLocation()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSponge(SpongeAbsorbEvent event) {
        if (!land.isLocked(event.getBlock())) {
            event.getBlocks().removeIf(state -> land.isLocked(state.getLocation()));
        }
    }

    /** Endermen, Schafe, Silberfische, Pfeile auf Krügen. Bauern dürfen ernten, und Kies des Gebiets darf fallen. */
    @EventHandler(ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof AbstractVillager || entity instanceof Player player && land.mayBuild(player) || !land.isLocked(event.getBlock())) {
            return;
        }
        Location origin = entity instanceof FallingBlock ? entity.getOrigin() : null;
        if (origin == null || !land.isLocked(origin)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTrample(EntityInteractEvent event) {
        if (TRAMPLED.contains(event.getBlock().getType())) {
            protect(event.getBlock(), event);
        }
    }

    /** Auch die Rückkehr aus dem Nether baut ein Tor, wo noch keines steht. */
    @EventHandler(ignoreCancelled = true)
    public void onPortal(PortalCreateEvent event) {
        if (event.getWorld().equals(land.world) && event.getBlocks().stream().anyMatch(state -> land.isLocked(state.getLocation()))
            && !(event.getEntity() instanceof Player player && land.mayBuild(player))) {
            event.setCancelled(true);
            if (event.getEntity() instanceof Player player) {
                land.notices.tell(player, Notices.PORTAL);
            }
        }
    }
}
