package com.example.soulextras;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

/**
 * Keeps SoulRevive player heads in place:
 * - dropped heads stop sliding (water / knockback)
 * - heads cannot be stored in chests, hoppers, item frames...
 * Heads can still be picked up and thrown onto the Soul Fire.
 */
public final class HeadLockListener implements Listener {
    private final SoulExtras plugin;

    public HeadLockListener(SoulExtras plugin) { this.plugin = plugin; }

    private static boolean isSoulHead(ItemStack stack) {
        if (stack == null || stack.getType() != Material.PLAYER_HEAD) return false;
        return stack.getItemMeta() instanceof SkullMeta meta && meta.getOwningPlayer() != null;
    }

    private boolean blockContainers() {
        return plugin.getConfig().getBoolean("head-lock.block-containers", true);
    }

    // ---------------------------------------------------------- freeze on ground
    public void startFreezeTask() {
        if (!plugin.getConfig().getBoolean("head-lock.freeze-on-ground", true)) return;
        new BukkitRunnable() {
            @Override
            public void run() {
                for (World world : Bukkit.getWorlds()) {
                    for (Item item : world.getEntitiesByClass(Item.class)) {
                        if (!item.isValid() || !isSoulHead(item.getItemStack())) continue;
                        if (item.isOnGround() || item.isInWater()) {
                            Vector v = item.getVelocity();
                            if (v.getX() != 0 || v.getZ() != 0) {
                                item.setVelocity(new Vector(0, v.getY(), 0));
                            }
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, 2L, 2L);
    }

    // ---------------------------------------------------------- hoppers
    @EventHandler
    public void onHopperMove(InventoryMoveItemEvent event) {
        if (blockContainers() && isSoulHead(event.getItem())) event.setCancelled(true);
    }

    @EventHandler
    public void onHopperPickup(InventoryPickupItemEvent event) {
        if (blockContainers() && isSoulHead(event.getItem().getItemStack())) event.setCancelled(true);
    }

    // ---------------------------------------------------------- item frames
    @EventHandler
    public void onFrame(PlayerInteractEntityEvent event) {
        if (!blockContainers() || !(event.getRightClicked() instanceof ItemFrame)) return;
        Player p = event.getPlayer();
        ItemStack hand = event.getHand() == org.bukkit.inventory.EquipmentSlot.OFF_HAND
            ? p.getInventory().getItemInOffHand() : p.getInventory().getItemInMainHand();
        if (isSoulHead(hand)) {
            event.setCancelled(true);
            p.sendMessage(ChatColor.RED + "You cannot place a soul head there.");
        }
    }

    // ---------------------------------------------------------- inventories
    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!blockContainers()) return;
        Inventory top = event.getView().getTopInventory();
        if (top.getType() == InventoryType.CRAFTING) return; // only own inventory is open
        Inventory clicked = event.getClickedInventory();
        if (clicked == null) return;
        boolean clickedTop = clicked.equals(top);
        Player player = (Player) event.getWhoClicked();

        boolean block = false;
        if (clickedTop && isSoulHead(event.getCursor())) block = true;
        if (!clickedTop && event.isShiftClick() && isSoulHead(event.getCurrentItem())) block = true;
        if (clickedTop && event.getClick() == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0
            && isSoulHead(player.getInventory().getItem(event.getHotbarButton()))) block = true;
        if (clickedTop && event.getClick() == ClickType.SWAP_OFFHAND
            && isSoulHead(player.getInventory().getItemInOffHand())) block = true;

        if (block) {
            event.setCancelled(true);
            player.sendMessage(ChatColor.RED + "You cannot store a soul head.");
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!blockContainers()) return;
        Inventory top = event.getView().getTopInventory();
        if (top.getType() == InventoryType.CRAFTING) return;
        if (!isSoulHead(event.getOldCursor())) return;
        for (int slot : event.getRawSlots()) {
            if (slot < top.getSize()) {
                event.setCancelled(true);
                return;
            }
        }
    }
}
