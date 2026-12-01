package org.popcraft.chunky.platform;

public interface BossBar {

    void setName(String name);

    void setProgress(float progress);

    void addPlayer(Player player);

    void removePlayer(Player player);

    void removeAllPlayers();

    default void addSinglePlayerPlayer() {
        // no-op
    }
}
