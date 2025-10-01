package com.meo;

import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.logging.Logger;

public class GameRuleManager extends JavaPlugin {
    
    private static GameRuleManager instance;
    private File configFile;
    private FileConfiguration config;
    private boolean foliaSupported = false;
    
    @Override
    public void onEnable() {
        instance = this;
        // 检查是否支持 Folia
        foliaSupported = isFolia();
        
        configFile = new File(getDataFolder(), "config.conf");
        loadCustomConfig();
        
        getLogger().info("GameRuleManager has been enabled!");
        getLogger().info("Supporting Minecraft versions 1.21.1 - 1.21.8");
        getLogger().info("Compatible with Paper and Folia servers");
        if (foliaSupported) {
            getLogger().info("Folia detected, using global region scheduler");
        } else {
            getLogger().info("Paper detected, using standard scheduler");
        }
    }
    
    @Override
    public void onDisable() {
        getLogger().info("GameRuleManager has been disabled!");
    }
    
    public static GameRuleManager getInstance() {
        return instance;
    }
    
    private void loadCustomConfig() {
        if (!configFile.exists()) {
            saveResource("config.conf", false);
        }
        config = YamlConfiguration.loadConfiguration(configFile);
    }
    
    public FileConfiguration getCustomConfig() {
        return config;
    }
    
    public void reloadCustomConfig() {
        config = YamlConfiguration.loadConfiguration(configFile);
    }
    
    public void applyGameRulesToAllWorlds() {
        for (World world : Bukkit.getWorlds()) {
            // 在 Folia 中使用全局区域调度器应用游戏规则
            if (foliaSupported) {
                getLogger().info("Scheduling game rules application for world: " + world.getName() + " using Folia scheduler");
                Bukkit.getGlobalRegionScheduler().execute(this, () -> {
                    getLogger().info("Executing game rules application for world: " + world.getName() + " on global region thread");
                    applyGameRulesToWorld(world);
                });
            } else {
                getLogger().info("Scheduling game rules application for world: " + world.getName() + " using Paper scheduler");
                // 在 Paper 中使用常规调度器
                if (Bukkit.isPrimaryThread()) {
                    getLogger().info("Executing game rules application for world: " + world.getName() + " on main thread");
                    applyGameRulesToWorld(world);
                } else {
                    Bukkit.getScheduler().runTask(this, () -> {
                        getLogger().info("Executing game rules application for world: " + world.getName() + " on scheduled main thread");
                        applyGameRulesToWorld(world);
                    });
                }
            }
        }
    }
    
    public void applyGameRulesToWorld(World world) {
        getLogger().info("Applying game rules to world: " + world.getName());
        for (String ruleName : config.getKeys(false)) {
            try {
                GameRule<?> gameRule = getGameRuleByName(ruleName);
                if (gameRule != null) {
                    Object value = config.get(ruleName);
                    setGameRuleWithCommand(world, gameRule, value);
                } else {
                    getLogger().warning("Unknown game rule: " + ruleName);
                }
            } catch (Exception e) {
                getLogger().warning("Failed to apply gamerule " + ruleName + ": " + e.getMessage());
            }
        }
    }
    
    private boolean isFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
    
    private GameRule<?> getGameRuleByName(String name) {
        // Try to get the game rule using the modern API
        try {
            return GameRule.getByName(name);
        } catch (Exception e) {
            // Fallback for older versions
            for (GameRule<?> rule : GameRule.values()) {
                if (rule.getName().equalsIgnoreCase(name)) {
                    return rule;
                }
            }
        }
        return null;
    }
    
    private <T> void setGameRuleWithCommand(World world, GameRule<T> gameRule, Object value) {
        try {
            String command = "gamerule " + gameRule.getName() + " " + value.toString();
            // 在全局区域执行命令
            if (foliaSupported) {
                Bukkit.getGlobalRegionScheduler().execute(this, () -> {
                    boolean result = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
                    if (result) {
                        getLogger().info("Successfully set gamerule " + gameRule.getName() + " to " + value + " in world " + world.getName() + " using command");
                    } else {
                        getLogger().warning("Failed to set gamerule " + gameRule.getName() + " to " + value + " in world " + world.getName() + " using command");
                    }
                });
            } else {
                boolean result = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
                if (result) {
                    getLogger().info("Successfully set gamerule " + gameRule.getName() + " to " + value + " in world " + world.getName() + " using command");
                } else {
                    getLogger().warning("Failed to set gamerule " + gameRule.getName() + " to " + value + " in world " + world.getName() + " using command");
                }
            }
        } catch (Exception e) {
            getLogger().warning("Failed to set gamerule " + gameRule.getName() + " using command: " + e.getMessage());
        }
    }
    
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("gamerulemanager") || command.getName().equalsIgnoreCase("grm")) {
            if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
                if (!sender.hasPermission("gamerulemanager.reload")) {
                    sender.sendMessage("You do not have permission to use this command!");
                    return true;
                }
                
                reloadCustomConfig();
                applyGameRulesToAllWorlds();
                sender.sendMessage("GameRuleManager configuration reloaded and applied to all worlds!");
                return true;
            } else {
                sender.sendMessage("Usage: /" + label + " reload");
                return true;
            }
        }
        return false;
    }
}