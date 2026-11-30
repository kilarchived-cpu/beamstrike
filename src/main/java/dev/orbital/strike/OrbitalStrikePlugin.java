package dev.orbital.strike;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class OrbitalStrikePlugin extends JavaPlugin {

    private Settings settings;
    private DestructionManager destruction;
    private AttackManager attacks;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadSettings();
        destruction = new DestructionManager();
        attacks = new AttackManager(this);
        attacks.startTicking();

        PluginCommand cmd = getCommand("orbitalstrike");
        if (cmd != null) {
            OrbitalCommand handler = new OrbitalCommand(this);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }
        getServer().getPluginManager().registerEvents(new DeathListener(this), this);
        getLogger().info("OrbitalStrike enabled. Satellite online.");
    }

    @Override
    public void onDisable() {
        if (attacks != null) attacks.shutdown();
        if (destruction != null) destruction.clear();
    }

    void reloadSettings() {
        reloadConfig();
        settings = new Settings(getConfig(), getLogger());
        Fx.configure(settings);
    }

    Settings settings() {
        return settings;
    }

    DestructionManager destruction() {
        return destruction;
    }

    AttackManager attacks() {
        return attacks;
    }
}
