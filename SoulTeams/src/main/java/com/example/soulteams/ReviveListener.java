package com.example.soulteams;

import com.example.soulrevive.SoulReviveAttemptEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.Locale;
import java.util.UUID;

/** Applies the team rules to SoulRevive revivals. */
public final class ReviveListener implements Listener {
    private final SoulTeams plugin;
    private final TeamManager teams;

    public ReviveListener(SoulTeams plugin, TeamManager teams) {
        this.plugin = plugin;
        this.teams = teams;
    }

    @EventHandler
    public void onAttempt(SoulReviveAttemptEvent event) {
        String mode = plugin.getConfig().getString("teammate-revive-mode", "DOUBLE_COST")
            .toUpperCase(Locale.ROOT);
        if (mode.equals("ALLOWED")) return;

        Team team = teams.getTeamOf(event.getDeadPlayer());
        if (team == null) return;

        boolean teammateHelped = false;
        for (UUID id : event.getContributors()) {
            if (team.isMember(id)) { teammateHelped = true; break; }
        }
        if (!teammateHelped) return;

        if (mode.equals("BLOCKED")) {
            event.setCancelled(true);
            event.setCancelMessage("Teammates cannot revive each other.");
        } else {
            int multiplier = Math.max(1, plugin.getConfig().getInt("cost-multiplier", 2));
            event.setRequiredAmount(event.getRequiredAmount() * multiplier);
            event.setCostNote("teammate revival");
        }
    }
}
