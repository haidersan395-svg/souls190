package com.example.soulteams;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.*;

public final class TeamManager {
    public record Invite(String teamKey, UUID inviter, long expiresAt) { }

    private final JavaPlugin plugin;
    private final Map<String, Team> teams = new LinkedHashMap<>();   // key = lowercase name
    private final Map<UUID, String> memberTeam = new HashMap<>();    // player -> team key
    private final Map<UUID, Invite> invites = new HashMap<>();

    private boolean allDisabled = false;
    private final Set<UUID> disabled = new HashSet<>();
    private final Set<UUID> exempt = new HashSet<>();                // allowed even when allDisabled

    public TeamManager(JavaPlugin plugin) { this.plugin = plugin; }

    // ---------- queries ----------
    public Team getTeamOf(UUID id) {
        String key = memberTeam.get(id);
        return key == null ? null : teams.get(key);
    }
    public Team getTeam(String name) { return teams.get(name.toLowerCase(Locale.ROOT)); }
    public Collection<Team> allTeams() { return teams.values(); }

    public boolean isDisabled(UUID id) {
        if (disabled.contains(id)) return true;
        return allDisabled && !exempt.contains(id);
    }

    // ---------- team actions ----------
    public Team create(String name, UUID leader) {
        Team team = new Team(name, leader);
        teams.put(name.toLowerCase(Locale.ROOT), team);
        memberTeam.put(leader, name.toLowerCase(Locale.ROOT));
        save();
        return team;
    }

    public void addMember(Team team, UUID id) {
        team.getMembers().add(id);
        memberTeam.put(id, team.getName().toLowerCase(Locale.ROOT));
        invites.remove(id);
        save();
    }

    public void removeMember(Team team, UUID id) {
        team.getMembers().remove(id);
        memberTeam.remove(id);
        save();
    }

    public void disband(Team team) {
        for (UUID id : new ArrayList<>(team.getMembers())) memberTeam.remove(id);
        teams.remove(team.getName().toLowerCase(Locale.ROOT));
        invites.values().removeIf(i -> i.teamKey().equals(team.getName().toLowerCase(Locale.ROOT)));
        save();
    }

    // ---------- invites ----------
    public void putInvite(UUID target, Invite invite) { invites.put(target, invite); }
    public Invite getInvite(UUID target) {
        Invite i = invites.get(target);
        if (i != null && i.expiresAt() < System.currentTimeMillis()) {
            invites.remove(target);
            return null;
        }
        return i;
    }

    // ---------- enable / disable ----------
    public void disablePlayer(UUID id) {
        disabled.add(id);
        exempt.remove(id);
        save();
    }
    public void enablePlayer(UUID id) {
        disabled.remove(id);
        if (allDisabled) exempt.add(id);
        save();
    }
    public void disableAll() {
        allDisabled = true;
        exempt.clear();
        save();
    }
    public void enableAll() {
        allDisabled = false;
        disabled.clear();
        exempt.clear();
        save();
    }
    public boolean isAllDisabled() { return allDisabled; }

    // ---------- storage ----------
    private File file() { return new File(plugin.getDataFolder(), "data.yml"); }

    public void load() {
        if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file());

        allDisabled = data.getBoolean("all-disabled", false);
        disabled.addAll(readUuids(data.getStringList("disabled")));
        exempt.addAll(readUuids(data.getStringList("exempt")));

        ConfigurationSection sec = data.getConfigurationSection("teams");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            String name = sec.getString(key + ".name", key);
            String leaderStr = sec.getString(key + ".leader");
            if (leaderStr == null) continue;
            UUID leader;
            try { leader = UUID.fromString(leaderStr); } catch (IllegalArgumentException ex) { continue; }
            Team team = new Team(name, leader);
            team.getMembers().addAll(readUuids(sec.getStringList(key + ".members")));
            team.getMembers().add(leader);
            teams.put(key, team);
            for (UUID m : team.getMembers()) memberTeam.put(m, key);
        }
    }

    public void save() {
        YamlConfiguration data = new YamlConfiguration();
        data.set("all-disabled", allDisabled);
        data.set("disabled", disabled.stream().map(UUID::toString).toList());
        data.set("exempt", exempt.stream().map(UUID::toString).toList());
        for (Map.Entry<String, Team> e : teams.entrySet()) {
            String base = "teams." + e.getKey();
            Team t = e.getValue();
            data.set(base + ".name", t.getName());
            data.set(base + ".leader", t.getLeader().toString());
            data.set(base + ".members", t.getMembers().stream().map(UUID::toString).toList());
        }
        try {
            data.save(file());
        } catch (Exception ex) {
            plugin.getLogger().severe("Could not save data.yml: " + ex.getMessage());
        }
    }

    private List<UUID> readUuids(List<String> raw) {
        List<UUID> out = new ArrayList<>();
        for (String s : raw) {
            try { out.add(UUID.fromString(s)); } catch (IllegalArgumentException ignored) { }
        }
        return out;
    }
}
