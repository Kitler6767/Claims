package me.claims;

import org.bukkit.plugin.java.JavaPlugin;

public class ClaimsPlugin extends JavaPlugin {
    private ClaimStore store;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        store = new ClaimStore(this);
        store.load();
        ClaimCommand command = new ClaimCommand(this, store);
        getCommand("claims").setExecutor(command);
        getCommand("claims").setTabCompleter(command);
        getServer().getPluginManager().registerEvents(command, this);
        getServer().getPluginManager().registerEvents(new ProtectionListener(store), this);
    }

    @Override
    public void onDisable() {
        if (store != null) store.save();
    }
}
