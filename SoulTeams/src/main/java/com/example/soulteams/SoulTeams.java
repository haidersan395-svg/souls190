package com.example.soulteams;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.regex.Pattern;

public final class SoulTeams extends JavaPlugin implements CommandExecutor, TabCompleter {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{2,16}");
    private static final List<String> SUBS = List.of(
        "create", "invite", "accept", "leave", "disband", "kick", "info", "list", "disable", "enable");

    private TeamManager teams;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        teams = new TeamManager(this);
        teams.load();
        Bukkit.getPluginManager().registerEvents(new ReviveListener(this, teams), this);
        Objects.requireNonNull(getCommand("team")).setExecutor(this);
        Objects.requireNonNull(getCommand("team")).setTabCompleter(this);
        getLogger().info("SoulTeams enabled (linked to SoulRevive).");
    }

    @Override
    public void onDisable() {
        if (teams != null) teams.save();
    }

    // ------------------------------------------------------------------ commands
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) { usage(sender); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);

        // admin commands work from console too
        if (sub.equals("disable") || sub.equals("enable")) {
            adminToggle(sender, sub.equals("disable"), args);
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }

        switch (sub) {
            case "create" -> create(player, args);
            case "invite" -> invite(player, args);
            case "accept" -> accept(player);
            case "leave" -> leave(player);
            case "disband" -> disband(player);
            case "kick" -> kick(player, args);
            case "info" -> info(player, args);
            case "list" -> list(player);
            default -> usage(sender);
        }
        return true;
    }

    private void usage(CommandSender s) {
        s.sendMessage(ChatColor.YELLOW + "/team create <name> | invite <player> | accept | leave | disband | kick <player> | info [team] | list");
        if (s.hasPermission("soulteams.admin")) {
            s.sendMessage(ChatColor.YELLOW + "/team disable <player|@a> | /team enable <player|@a>");
        }
    }

    private void create(Player p, String[] args) {
        if (teams.isDisabled(p.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "You are not allowed to create or join teams.");
            return;
        }
        if (args.length != 2) { p.sendMessage(ChatColor.YELLOW + "Usage: /team create <name>"); return; }
        if (teams.getTeamOf(p.getUniqueId()) != null) {
            p.sendMessage(ChatColor.RED + "You are already in a team. Use /team leave first.");
            return;
        }
        if (!NAME.matcher(args[1]).matches()) {
            p.sendMessage(ChatColor.RED + "Team name must be 2-16 letters, numbers or underscores.");
            return;
        }
        if (teams.getTeam(args[1]) != null) {
            p.sendMessage(ChatColor.RED + "That team name is taken.");
            return;
        }
        Team t = teams.create(args[1], p.getUniqueId());
        p.sendMessage(ChatColor.GREEN + "Team " + t.getName() + " created.");
    }

    private void invite(Player p, String[] args) {
        if (args.length != 2) { p.sendMessage(ChatColor.YELLOW + "Usage: /team invite <player>"); return; }
        Team team = teams.getTeamOf(p.getUniqueId());
        if (team == null) { p.sendMessage(ChatColor.RED + "You are not in a team."); return; }
        if (!team.getLeader().equals(p.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "Only the team leader can invite.");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) { p.sendMessage(ChatColor.RED + "Player not online."); return; }
        if (target.equals(p)) { p.sendMessage(ChatColor.RED + "You cannot invite yourself."); return; }
        if (teams.isDisabled(target.getUniqueId())) {
            p.sendMessage(ChatColor.RED + target.getName() + " is not allowed to join teams.");
            return;
        }
        if (teams.getTeamOf(target.getUniqueId()) != null) {
            p.sendMessage(ChatColor.RED + target.getName() + " is already in a team.");
            return;
        }
        int max = getConfig().getInt("max-team-size", 0);
        if (max > 0 && team.getMembers().size() >= max) {
            p.sendMessage(ChatColor.RED + "Your team is full (" + max + ").");
            return;
        }
        long timeout = Math.max(5, getConfig().getInt("invite-timeout-seconds", 60)) * 1000L;
        teams.putInvite(target.getUniqueId(), new TeamManager.Invite(
            team.getName().toLowerCase(Locale.ROOT), p.getUniqueId(), System.currentTimeMillis() + timeout));
        p.sendMessage(ChatColor.GREEN + "Invite sent to " + target.getName() + ".");
        target.sendMessage(ChatColor.AQUA + p.getName() + " invited you to team " + team.getName()
            + ". Type /team accept to join.");
    }

    private void accept(Player p) {
        TeamManager.Invite inv = teams.getInvite(p.getUniqueId());
        if (inv == null) { p.sendMessage(ChatColor.RED + "You have no pending invite."); return; }
        if (teams.isDisabled(p.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "You are not allowed to create or join teams.");
            return;
        }
        if (teams.getTeamOf(p.getUniqueId()) != null) {
            p.sendMessage(ChatColor.RED + "You are already in a team.");
            return;
        }
        Team team = teams.getTeam(inv.teamKey());
        if (team == null) { p.sendMessage(ChatColor.RED + "That team no longer exists."); return; }
        int max = getConfig().getInt("max-team-size", 0);
        if (max > 0 && team.getMembers().size() >= max) {
            p.sendMessage(ChatColor.RED + "That team is full.");
            return;
        }
        teams.addMember(team, p.getUniqueId());
        p.sendMessage(ChatColor.GREEN + "You joined team " + team.getName() + ".");
        broadcast(team, ChatColor.AQUA + p.getName() + " joined the team.", p.getUniqueId());
    }

    private void leave(Player p) {
        Team team = teams.getTeamOf(p.getUniqueId());
        if (team == null) { p.sendMessage(ChatColor.RED + "You are not in a team."); return; }

        if (team.getMembers().size() == 1) {
            teams.disband(team);
            p.sendMessage(ChatColor.GREEN + "You left and the team was disbanded.");
            return;
        }
        boolean wasLeader = team.getLeader().equals(p.getUniqueId());
        teams.removeMember(team, p.getUniqueId());
        if (wasLeader) {
            UUID next = team.getMembers().iterator().next();
            team.setLeader(next);
            teams.save();
            broadcast(team, ChatColor.YELLOW + nameOf(next) + " is the new team leader.", null);
        }
        p.sendMessage(ChatColor.GREEN + "You left team " + team.getName() + ".");
        broadcast(team, ChatColor.YELLOW + p.getName() + " left the team.", null);
    }

    private void disband(Player p) {
        Team team = teams.getTeamOf(p.getUniqueId());
        if (team == null) { p.sendMessage(ChatColor.RED + "You are not in a team."); return; }
        if (!team.getLeader().equals(p.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "Only the team leader can disband.");
            return;
        }
        broadcast(team, ChatColor.YELLOW + "Team " + team.getName() + " was disbanded.", p.getUniqueId());
        teams.disband(team);
        p.sendMessage(ChatColor.GREEN + "Team disbanded.");
    }

    private void kick(Player p, String[] args) {
        if (args.length != 2) { p.sendMessage(ChatColor.YELLOW + "Usage: /team kick <player>"); return; }
        Team team = teams.getTeamOf(p.getUniqueId());
        if (team == null) { p.sendMessage(ChatColor.RED + "You are not in a team."); return; }
        if (!team.getLeader().equals(p.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "Only the team leader can kick.");
            return;
        }
        UUID target = null;
        for (UUID id : team.getMembers()) {
            if (nameOf(id).equalsIgnoreCase(args[1])) { target = id; break; }
        }
        if (target == null) { p.sendMessage(ChatColor.RED + "That player is not in your team."); return; }
        if (target.equals(p.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "Use /team disband or /team leave instead.");
            return;
        }
        teams.removeMember(team, target);
        p.sendMessage(ChatColor.GREEN + "Kicked " + nameOf(target) + ".");
        Player online = Bukkit.getPlayer(target);
        if (online != null) online.sendMessage(ChatColor.RED + "You were kicked from team " + team.getName() + ".");
    }

    private void info(Player p, String[] args) {
        Team team = args.length >= 2 ? teams.getTeam(args[1]) : teams.getTeamOf(p.getUniqueId());
        if (team == null) { p.sendMessage(ChatColor.RED + "Team not found."); return; }
        StringJoiner names = new StringJoiner(", ");
        for (UUID id : team.getMembers()) names.add(nameOf(id));
        p.sendMessage(ChatColor.AQUA + "Team " + team.getName());
        p.sendMessage(ChatColor.GRAY + "Leader: " + ChatColor.WHITE + nameOf(team.getLeader()));
        p.sendMessage(ChatColor.GRAY + "Members (" + team.getMembers().size() + "): " + ChatColor.WHITE + names);
    }

    private void list(Player p) {
        if (teams.allTeams().isEmpty()) { p.sendMessage(ChatColor.YELLOW + "There are no teams."); return; }
        p.sendMessage(ChatColor.AQUA + "Teams:");
        for (Team t : teams.allTeams()) {
            p.sendMessage(ChatColor.GRAY + "- " + ChatColor.WHITE + t.getName()
                + ChatColor.GRAY + " (" + t.getMembers().size() + ")");
        }
    }

    private void adminToggle(CommandSender sender, boolean disable, String[] args) {
        if (!sender.hasPermission("soulteams.admin")) {
            sender.sendMessage(ChatColor.RED + "You do not have permission.");
            return;
        }
        String cmd = disable ? "disable" : "enable";
        if (args.length != 2) {
            sender.sendMessage(ChatColor.YELLOW + "Usage: /team " + cmd + " <player|@a>");
            return;
        }
        if (args[1].equalsIgnoreCase("@a")) {
            if (disable) teams.disableAll(); else teams.enableAll();
            sender.sendMessage(ChatColor.GREEN + (disable
                ? "Nobody can create or join teams now."
                : "Everyone can create and join teams again."));
            return;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        if (disable) teams.disablePlayer(target.getUniqueId()); else teams.enablePlayer(target.getUniqueId());
        sender.sendMessage(ChatColor.GREEN + args[1] + (disable
            ? " can no longer create or join teams."
            : " can create and join teams."));
        Player online = target.getPlayer();
        if (online != null) {
            online.sendMessage(disable
                ? ChatColor.RED + "You are no longer allowed to create or join teams."
                : ChatColor.GREEN + "You can create and join teams again.");
        }
    }

    // ------------------------------------------------------------------ helpers
    private String nameOf(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n == null ? id.toString().substring(0, 8) : n;
    }

    private void broadcast(Team team, String msg, UUID except) {
        for (UUID id : team.getMembers()) {
            if (id.equals(except)) continue;
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(msg);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> out = new ArrayList<>();
            for (String s : SUBS) {
                if ((s.equals("disable") || s.equals("enable")) && !sender.hasPermission("soulteams.admin")) continue;
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
            return out;
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            switch (sub) {
                case "invite" -> { for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName()); }
                case "disable", "enable" -> {
                    if (!sender.hasPermission("soulteams.admin")) return Collections.emptyList();
                    out.add("@a");
                    for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
                }
                case "kick" -> {
                    if (sender instanceof Player pl) {
                        Team t = teams.getTeamOf(pl.getUniqueId());
                        if (t != null) for (UUID id : t.getMembers()) out.add(nameOf(id));
                    }
                }
                case "info" -> { for (Team t : teams.allTeams()) out.add(t.getName()); }
                default -> { }
            }
            out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(prefix));
            return out;
        }
        return Collections.emptyList();
    }
}
