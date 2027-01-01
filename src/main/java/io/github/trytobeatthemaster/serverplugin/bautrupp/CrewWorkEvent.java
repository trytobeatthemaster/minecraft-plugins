package io.github.trytobeatthemaster.serverplugin.bautrupp;

import org.bukkit.block.Block;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Ein Bautrupp hat etwas verändert, das den Spielern gehört, etwa ein Haus mit {@code /haus} oder nach einem Bauplan. Dafür gibt es sonst
 * kein Ereignis, und ein Ort hielte das Haus für ein Stück Landschaft.
 */
public final class CrewWorkEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Block block;
    private final boolean isRestored;

    /** @param isRestored das Gebaute ist weg, in der ganzen Spalte ist es wieder wie vorher */
    public CrewWorkEvent(Block block, boolean isRestored) {
        this.block = block;
        this.isRestored = isRestored;
    }

    public Block block() {
        return block;
    }

    public boolean isRestored() {
        return isRestored;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
