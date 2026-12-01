package org.popcraft.chunky.platform;

import org.bukkit.Bukkit;
import org.bukkit.Server;

public class BukkitBossBar implements BossBar {
    private final org.bukkit.boss.BossBar bossBar;
    private final Server server = Bukkit.getServer();

    public BukkitBossBar(org.bukkit.boss.BossBar bossBar) {
        this.bossBar = bossBar;
    }

    @Override
    public void setName(String name) {
        this.bossBar.setTitle(name);
    }

    @Override
    public void setProgress(float progress) {
        this.bossBar.setProgress(progress);
    }

    @Override
    public void addPlayer(Player player) {
        final org.bukkit.entity.Player bukkitPlayer = this.server.getPlayer(player.getUUID());
        if (bukkitPlayer != null) {
            this.bossBar.addPlayer(bukkitPlayer);
        }
    }

    @Override
    public void removePlayer(Player player) {
        final org.bukkit.entity.Player bukkitPlayer = this.server.getPlayer(player.getUUID());
        if (bukkitPlayer != null) {
            this.bossBar.removePlayer(bukkitPlayer);
        }
    }

    @Override
    public void removeAllPlayers() {
        this.bossBar.removeAll();
    }
}
