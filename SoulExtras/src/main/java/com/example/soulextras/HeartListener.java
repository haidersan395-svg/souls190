package com.example.soulextras;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.FoodLevelChangeEvent;

/** Stops hunger while the Soul Heart is active. */
public final class HeartListener implements Listener {
    private final SoulExtras plugin;

    public HeartListener(SoulExtras plugin) { this.plugin = plugin; }

    @EventHandler
    public void onFood(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!plugin.noHunger()) return;
        // only block losing food; eating still works
        if (event.getFoodLevel() < player.getFoodLevel() && plugin.hasActiveHeart(player)) {
            event.setCancelled(true);
        }
    }
}
