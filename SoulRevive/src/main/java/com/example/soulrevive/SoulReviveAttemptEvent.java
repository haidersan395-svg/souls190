package com.example.soulrevive;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;

/**
 * Fired by SoulRevive when a dead player's head AND the required offering are
 * on a Soul Fire, right before anything is consumed.
 * Other plugins can cancel it or change how many offering items are needed.
 */
public final class SoulReviveAttemptEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID deadPlayer;
    private final Location fire;
    private final Material offeringType;
    private final Set<UUID> contributors;
    private int requiredAmount;
    private boolean cancelled;
    private String cancelMessage = "This revival was blocked.";
    private String costNote;

    public SoulReviveAttemptEvent(UUID deadPlayer, Location fire, Material offeringType,
                                  int requiredAmount, Set<UUID> contributors) {
        super(false); // always fired on the main thread
        this.deadPlayer = deadPlayer;
        this.fire = fire;
        this.offeringType = offeringType;
        this.requiredAmount = requiredAmount;
        this.contributors = Collections.unmodifiableSet(contributors);
    }

    /** The player being revived. */
    public UUID getDeadPlayer() { return deadPlayer; }

    /** The Soul Fire block location. */
    public Location getFire() { return fire; }

    /** HEAVY_CORE (first death) or NETHERITE_BLOCK (second death). */
    public Material getOfferingType() { return offeringType; }

    /** Players who threw the head or the offering items (the dead player is excluded). */
    public Set<UUID> getContributors() { return contributors; }

    public int getRequiredAmount() { return requiredAmount; }
    public void setRequiredAmount(int requiredAmount) { this.requiredAmount = Math.max(1, requiredAmount); }

    public String getCancelMessage() { return cancelMessage; }
    public void setCancelMessage(String cancelMessage) { this.cancelMessage = cancelMessage; }

    /** Optional short text shown next to the cost, e.g. "teammate revival". */
    public String getCostNote() { return costNote; }
    public void setCostNote(String costNote) { this.costNote = costNote; }

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }

    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
