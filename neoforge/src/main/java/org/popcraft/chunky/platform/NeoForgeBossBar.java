package org.popcraft.chunky.platform;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;

public class NeoForgeBossBar implements BossBar {
    private final ServerBossEvent bossBar;
    private final MinecraftServer server;

    public NeoForgeBossBar(ServerBossEvent bossBar, MinecraftServer server) {
        this.bossBar = bossBar;
        this.server = server;
    }

    @Override
    public void setName(String name) {
        this.bossBar.setName(Component.nullToEmpty(name));
    }

    @Override
    public void setProgress(float progress) {
        this.bossBar.setProgress(progress);
    }

    @Override
    public void addPlayer(Player player) {
        final ServerPlayer serverPlayer = this.server.getPlayerList().getPlayer(player.getUUID());
        if (serverPlayer != null) {
            this.bossBar.addPlayer(serverPlayer);
        }
    }

    @Override
    public void removePlayer(Player player) {
        final ServerPlayer serverPlayer = this.server.getPlayerList().getPlayer(player.getUUID());
        if (serverPlayer != null) {
            this.bossBar.removePlayer(serverPlayer);
        }
    }

    @Override
    public void removeAllPlayers() {
        this.bossBar.removeAllPlayers();
    }

    @Override
    public void addSinglePlayerPlayer() {
        if (!this.server.isSingleplayer()) {
            return;
        }

        for (final ServerPlayer player : this.server.getPlayerList().getPlayers()) {
            if ((this.server.isSingleplayerOwner(player.nameAndId())) || hasBossBarPermission(player)) {
                this.bossBar.addPlayer(player);
            } else {
                this.bossBar.removePlayer(player);
            }
        }
    }

    private static boolean hasBossBarPermission(final ServerPlayer player) {
        return new NeoForgeSender(player.createCommandSourceStack()).hasPermission("chunky.progress.bossbar");
    }
}
