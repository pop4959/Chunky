package org.popcraft.chunky.platform;

import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarFlag;
import org.bukkit.boss.BarStyle;
import org.popcraft.chunky.ChunkyBukkit;
import org.popcraft.chunky.integration.Integration;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class BukkitServer implements Server {
    private final ChunkyBukkit plugin;
    private final Map<String, Integration> integrations;

    public BukkitServer(final ChunkyBukkit plugin) {
        this.plugin = plugin;
        this.integrations = new HashMap<>();
    }

    @Override
    public Map<String, Integration> getIntegrations() {
        return integrations;
    }

    @Override
    public Optional<World> getWorld(final String name) {
        final org.bukkit.World world = plugin.getServer().getWorld(name);
        return Optional.ofNullable(world == null ? null : new BukkitWorld(world));
    }

    @Override
    public List<World> getWorlds() {
        final List<World> worlds = new ArrayList<>();
        plugin.getServer().getWorlds().forEach(world -> worlds.add(new BukkitWorld(world)));
        return worlds;
    }

    @Override
    public int getMaxWorldSize() {
        return plugin.getServer().getMaxWorldSize();
    }

    @Override
    public Sender getConsole() {
        return new BukkitSender(plugin.getServer().getConsoleSender());
    }

    @Override
    public Collection<Player> getPlayers() {
        final Collection<Player> players = new ArrayList<>();
        plugin.getServer().getOnlinePlayers().forEach(player -> players.add(new BukkitPlayer(player)));
        return players;
    }

    @Override
    public Optional<Player> getPlayer(final String name) {
        return Optional.ofNullable(plugin.getServer().getPlayer(name)).map(BukkitPlayer::new);
    }

    @Override
    public Config getConfig() {
        return plugin.getChunky().getConfig();
    }
    @Override
    public BossBar createBossBar(World world) {
        final org.bukkit.boss.BossBar bossBar = this.plugin.getServer().createBossBar(
                world.getKey(),
                bossBarColor(world),
                BarStyle.SOLID
        );
        bossBar.removeFlag(BarFlag.DARKEN_SKY);
        bossBar.removeFlag(BarFlag.PLAY_BOSS_MUSIC);
        bossBar.removeFlag(BarFlag.CREATE_FOG);
        return new BukkitBossBar(bossBar);
    }

    private static BarColor bossBarColor(World world) {
        if (world instanceof BukkitWorld paperWorld) {
            return switch (paperWorld.getEnvironment()) {
                case NORMAL -> BarColor.GREEN;
                case NETHER -> BarColor.RED;
                case THE_END -> BarColor.PURPLE;
                default -> BarColor.BLUE;
            };
        }
        return BarColor.BLUE;
    }
}
