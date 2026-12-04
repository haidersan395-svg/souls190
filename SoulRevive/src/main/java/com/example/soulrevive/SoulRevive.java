package com.example.soulrevive;

import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.util.*;

public final class SoulRevive extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private final Map<UUID, Integer> deaths = new HashMap<>();
    private final Set<UUID> waiting = new HashSet<>();
    private final Map<UUID, Location> deathLocations = new HashMap<>();
    private final Set<UUID> processing = new HashSet<>();
    private final Map<UUID, Long> lastNotice = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadData();
        Bukkit.getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("soul")).setExecutor(this);
        Objects.requireNonNull(getCommand("soul")).setTabCompleter(this);

        new BukkitRunnable() {
            @Override public void run() {
                scanSoulFires();
            }
        }.runTaskTimer(this, 2L, 2L);

        String green = "\u001B[32m";
        String reset = "\u001B[0m";
        getLogger().info(green + "==============================================");
        getLogger().info("          SOUL REVIVE PLUGIN");
        getLogger().info("             by _Nitozs0");
        getLogger().info("       TWO REVIVES - THIRD DEATH BAN");
        getLogger().info("==============================================" + reset);
    }

    @Override
    public void onDisable() {
        saveData();
    }

    private File dataFile() {
        return new File(getDataFolder(), "data.yml");
    }

    private void loadData() {
        if (!getDataFolder().exists()) getDataFolder().mkdirs();
        YamlConfiguration data = YamlConfiguration.loadConfiguration(dataFile());

        if (data.getConfigurationSection("deaths") != null) {
            for (String key : data.getConfigurationSection("deaths").getKeys(false)) {
                try {
                    deaths.put(UUID.fromString(key), Math.max(0, data.getInt("deaths." + key)));
                } catch (IllegalArgumentException ignored) { }
            }
        }
        for (String key : data.getStringList("waiting")) {
            try { waiting.add(UUID.fromString(key)); }
            catch (IllegalArgumentException ignored) { }
        }
    }

    private void saveData() {
        YamlConfiguration data = new YamlConfiguration();
        for (Map.Entry<UUID, Integer> entry : deaths.entrySet()) {
            data.set("deaths." + entry.getKey(), entry.getValue());
        }
        data.set("waiting", waiting.stream().map(UUID::toString).toList());
        try {
            data.save(dataFile());
        } catch (Exception ex) {
            getLogger().severe("Could not save data.yml: " + ex.getMessage());
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        UUID id = player.getUniqueId();
        int count = deaths.getOrDefault(id, 0) + 1;
        deaths.put(id, count);

        Location deathLocation = player.getLocation().clone();
        deathLocations.put(id, deathLocation);

        if (getConfig().getBoolean("auto-drop-player-head", true)) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            if (meta != null) {
                meta.setOwningPlayer(player);
                head.setItemMeta(meta);
                deathLocation.getWorld().dropItemNaturally(deathLocation, head);
            }
        }

        if (count >= 3 && getConfig().getBoolean("permanent-ban-on-third-death", true)) {
            waiting.remove(id);
            processing.remove(id);
            saveData();
            Bukkit.getScheduler().runTask(this, () -> {
                Bukkit.getBanList(BanList.Type.NAME).addBan(
                    player.getName(), "SoulRevive: third death", null, "_Nitozs0"
                );
                player.kickPlayer(ChatColor.RED + "You have used both soul revives. Third death = ban.");
            });
            return;
        }

        waiting.add(id);
        player.sendMessage(ChatColor.AQUA + "You are waiting for a soul revival.");
        if (count == 1) {
            player.sendMessage(ChatColor.YELLOW + "First death: throw your PLAYER HEAD + HEAVY CORE onto SOUL FIRE.");
        } else {
            player.sendMessage(ChatColor.YELLOW + "Second death: throw your PLAYER HEAD + NETHERITE BLOCK onto SOUL FIRE.");
        }
        player.sendMessage(ChatColor.GRAY + "Any nearby player can complete the offering.");
        saveData();
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (!waiting.contains(id)) return;

        Location death = deathLocations.get(id);
        if (death != null && death.getWorld() != null) {
            event.setRespawnLocation(death);
        }
        Bukkit.getScheduler().runTask(this, () -> {
            Player player = event.getPlayer();
            if (player.isOnline() && waiting.contains(id)
                && getConfig().getBoolean("spectator-on-death", true)) {
                player.setGameMode(GameMode.SPECTATOR);
            }
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (waiting.contains(id)) {
            Bukkit.getScheduler().runTask(this, () -> {
                if (player.isOnline()) player.setGameMode(GameMode.SPECTATOR);
            });
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        saveData();
    }

    private void scanSoulFires() {
        if (waiting.isEmpty()) return;

        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (!(entity instanceof Item headItem) || !headItem.isValid()) continue;
                if (headItem.getItemStack().getType() != Material.PLAYER_HEAD) continue;

                Location fire = findSoulFire(headItem.getLocation());
                if (fire == null) continue;

                UUID owner = getHeadOwner(headItem.getItemStack());
                if (owner == null || !waiting.contains(owner) || processing.contains(owner)) continue;

                Player deadPlayer = Bukkit.getPlayer(owner);
                if (deadPlayer == null || !deadPlayer.isOnline()) continue;

                int deathCount = deaths.getOrDefault(owner, 0);
                Material requiredOffering = deathCount == 1
                    ? Material.HEAVY_CORE
                    : Material.NETHERITE_BLOCK;

                List<Item> offerings = findOfferings(world, fire, requiredOffering, headItem.getUniqueId());
                if (offerings.isEmpty()) continue;

                // Everyone who threw the head or the offering items.
                Set<UUID> contributors = new HashSet<>();
                addThrower(contributors, headItem);
                for (Item o : offerings) addThrower(contributors, o);
                contributors.remove(owner);

                // Let other plugins (e.g. SoulTeams) cancel or change the cost.
                SoulReviveAttemptEvent attempt = new SoulReviveAttemptEvent(
                    owner, fire, requiredOffering, 1, contributors);
                Bukkit.getPluginManager().callEvent(attempt);
                if (attempt.isCancelled()) {
                    notifyFailure(owner, contributors, attempt.getCancelMessage());
                    continue;
                }

                int required = Math.max(1, attempt.getRequiredAmount());
                int available = 0;
                for (Item o : offerings) available += o.getItemStack().getAmount();
                if (available < required) {
                    String note = attempt.getCostNote() == null ? "" : " (" + attempt.getCostNote() + ")";
                    notifyFailure(owner, contributors, "This revival needs " + required + "x "
                        + requiredOffering.name() + note + ". Found only " + available + ".");
                    continue;
                }

                processing.add(owner);
                consumeOne(headItem);
                consumeAmount(offerings, required);
                revive(deadPlayer, fire);
            }
        }
    }

    private void addThrower(Set<UUID> set, Item item) {
        UUID thrower = item.getThrower();
        if (thrower != null) set.add(thrower);
    }

    private void notifyFailure(UUID owner, Set<UUID> contributors, String message) {
        long now = System.currentTimeMillis();
        Long last = lastNotice.get(owner);
        if (last != null && now - last < 4000L) return; // avoid chat spam
        lastNotice.put(owner, now);

        Set<UUID> targets = new HashSet<>(contributors);
        targets.add(owner);
        for (UUID id : targets) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(ChatColor.RED + message);
        }
    }

    private void consumeAmount(List<Item> items, int amount) {
        int left = amount;
        for (Item item : items) {
            if (left <= 0) break;
            int have = item.getItemStack().getAmount();
            int take = Math.min(have, left);
            if (take >= have) {
                item.remove();
            } else {
                ItemStack stack = item.getItemStack();
                stack.setAmount(have - take);
                item.setItemStack(stack);
            }
            left -= take;
        }
    }

    private Location findSoulFire(Location location) {
        World world = location.getWorld();
        if (world == null) return null;

        for (int y = location.getBlockY() - 1; y <= location.getBlockY() + 1; y++) {
            Block block = world.getBlockAt(location.getBlockX(), y, location.getBlockZ());
            if (block.getType() == Material.SOUL_FIRE) return block.getLocation();
        }
        return null;
    }

    private List<Item> findOfferings(World world, Location fire, Material type, UUID except) {
        List<Item> result = new ArrayList<>();
        for (Entity entity : world.getNearbyEntities(
            fire.clone().add(0.5, 0.5, 0.5), 1.5, 1.5, 1.5
        )) {
            if (entity instanceof Item item
                && item.isValid()
                && !item.getUniqueId().equals(except)
                && item.getItemStack().getType() == type) {
                result.add(item);
            }
        }
        return result;
    }

    private UUID getHeadOwner(ItemStack stack) {
        if (!(stack.getItemMeta() instanceof SkullMeta meta)) return null;
        OfflinePlayer owner = meta.getOwningPlayer();
        return owner == null ? null : owner.getUniqueId();
    }

    private void consumeOne(Item item) {
        ItemStack stack = item.getItemStack();
        if (stack.getAmount() <= 1) {
            item.remove();
        } else {
            stack.setAmount(stack.getAmount() - 1);
            item.setItemStack(stack);
        }
    }

    private void revive(Player player, Location fire) {
        UUID id = player.getUniqueId();
        Location spawn = fire.clone().add(0.5, 1.0, 0.5);
        spawn.setYaw(player.getLocation().getYaw());
        spawn.setPitch(0);

        fire.getWorld().strikeLightningEffect(fire.clone().add(0.5, 0.0, 0.5));

        Bukkit.getScheduler().runTask(this, () -> {
            if (!player.isOnline()) {
                processing.remove(id);
                return;
            }

            player.setGameMode(GameMode.SURVIVAL);
            player.teleport(spawn);
            player.setHealth(player.getMaxHealth());
            player.setFoodLevel(20);
            player.setFireTicks(0);

            waiting.remove(id);
            processing.remove(id);
            int used = deaths.getOrDefault(id, 1);
            player.sendMessage(ChatColor.GREEN + "Your soul has been revived! Attempts used: " + used + "/2.");
            if (used == 1) {
                player.sendMessage(ChatColor.YELLOW + "Your second revival requires your head + Netherite Block.");
            }
            saveData();
        });
    }

    private void resetSoul(UUID id) {
        deaths.remove(id);
        waiting.remove(id);
        processing.remove(id);
        deathLocations.remove(id);

        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            player.setGameMode(GameMode.SURVIVAL);
            player.sendMessage(ChatColor.GREEN + "Your soul death count has been reset.");
        }
        saveData();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("soul")) return true;

        if (args.length != 2 || !args[0].equalsIgnoreCase("reset")) {
            sender.sendMessage(ChatColor.YELLOW + "Usage: /soul reset <player|@a>");
            return true;
        }
        if (!sender.hasPermission("soulrevive.admin")) {
            sender.sendMessage(ChatColor.RED + "You do not have permission.");
            return true;
        }

        if (args[1].equalsIgnoreCase("@a")) {
            Set<UUID> all = new HashSet<>(deaths.keySet());
            all.addAll(waiting);
            for (Player player : Bukkit.getOnlinePlayers()) all.add(player.getUniqueId());
            for (UUID id : all) resetSoul(id);

            // Only remove bans created by this plugin.
            Bukkit.getBanList(BanList.Type.NAME).getBanEntries().forEach(entry -> {
                if ("_Nitozs0".equalsIgnoreCase(entry.getSource())
                    && "SoulRevive: third death".equals(entry.getReason())) {
                    Bukkit.getBanList(BanList.Type.NAME).pardon(entry.getTarget());
                }
            });
            sender.sendMessage(ChatColor.GREEN + "Soul deaths reset for all players.");
            return true;
        }

        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        resetSoul(target.getUniqueId());
        if (target.getName() != null) {
            Bukkit.getBanList(BanList.Type.NAME).getBanEntries().forEach(entry -> {
                if (target.getName().equalsIgnoreCase(entry.getTarget())
                    && "_Nitozs0".equalsIgnoreCase(entry.getSource())
                    && "SoulRevive: third death".equals(entry.getReason())) {
                    Bukkit.getBanList(BanList.Type.NAME).pardon(entry.getTarget());
                }
            });
        }
        sender.sendMessage(ChatColor.GREEN + "Soul deaths reset for " + args[1] + ".");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("reset");
        if (args.length == 2 && args[0].equalsIgnoreCase("reset")) {
            List<String> suggestions = new ArrayList<>();
            suggestions.add("@a");
            for (Player player : Bukkit.getOnlinePlayers()) suggestions.add(player.getName());
            return suggestions;
        }
        return Collections.emptyList();
    }
}
