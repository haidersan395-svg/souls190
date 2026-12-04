package com.example.soulteams;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public final class Team {
    private final String name;
    private UUID leader;
    private final Set<UUID> members = new LinkedHashSet<>();

    public Team(String name, UUID leader) {
        this.name = name;
        this.leader = leader;
        this.members.add(leader);
    }

    public String getName() { return name; }
    public UUID getLeader() { return leader; }
    public void setLeader(UUID leader) { this.leader = leader; }
    public Set<UUID> getMembers() { return members; }
    public boolean isMember(UUID id) { return members.contains(id); }
}
