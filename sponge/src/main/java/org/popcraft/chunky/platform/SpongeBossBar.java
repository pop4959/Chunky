package org.popcraft.chunky.platform;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.spongepowered.api.Server;

public class SpongeBossBar implements BossBar {
    private final net.kyori.adventure.bossbar.BossBar bossBar;
    private final Server server;

    public SpongeBossBar(net.kyori.adventure.bossbar.BossBar bossBar, Server server) {
        this.bossBar = bossBar;
        this.server = server;
    }

    @Override
    public void setName(String name) {
        this.bossBar.name(Component.text(name));
    }

    @Override
    public void setProgress(float progress) {
        this.bossBar.progress(progress);
    }

    @Override
    public void addPlayer(Player player) {
        this.server.player(player.getUUID()).ifPresent(this.bossBar::addViewer);
    }

    @Override
    public void removePlayer(Player player) {
        this.server.player(player.getUUID()).ifPresent(this.bossBar::removeViewer);
    }

    @Override
    public void removeAllPlayers() {
        this.bossBar.viewers().forEach(viewer -> {
            if (viewer instanceof Audience aud) {
                this.bossBar.removeViewer(aud);
            }
        });
    }
}
