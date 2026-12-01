package org.popcraft.chunky.platform;

import org.bukkit.NamespacedKey;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarFlag;
import org.bukkit.boss.BarStyle;
import org.popcraft.chunky.ChunkyPaper;
import org.popcraft.chunky.integration.Integration;

import java.util.*;

public class PaperServer implements Server {
    private final ChunkyPaper plugin;
    private final Map<String, Integration> integrations;

    public PaperServer(final ChunkyPaper plugin) {
        this.plugin = plugin;
        this.integrations = new HashMap<>();
    }

    @Override
    public Map<String, Integration> getIntegrations() {
        return integrations;
    }

    @Override
    public Optional<World> getWorld(final String name) {
        final org.bukkit.Server server = plugin.getServer();
        return Optional.ofNullable(server.getWorld(name))
                .or(() -> Optional.ofNullable(NamespacedKey.fromString(name)).map(server::getWorld))
                .or(() -> server.getWorlds().stream().filter(world -> name.equals(world.getKey().getKey())).findFirst())
                .map(PaperWorld::new);
    }

    @Override
    public List<World> getWorlds() {
        final List<World> worlds = new ArrayList<>();
        plugin.getServer().getWorlds().forEach(world -> worlds.add(new PaperWorld(world)));
        return worlds;
    }

    @Override
    public int getMaxWorldSize() {
        return plugin.getServer().getMaxWorldSize();
    }

    @Override
    public Sender getConsole() {
        return new PaperSender(plugin.getServer().getConsoleSender());
    }

    @Override
    public Collection<Player> getPlayers() {
        final Collection<Player> players = new ArrayList<>();
        plugin.getServer().getOnlinePlayers().forEach(player -> players.add(new PaperPlayer(player)));
        return players;
    }

    @Override
    public Optional<Player> getPlayer(final String name) {
        return Optional.ofNullable(plugin.getServer().getPlayer(name)).map(PaperPlayer::new);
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
        return new PaperBossBar(bossBar);
    }

    private static BarColor bossBarColor(World world) {
        if (world instanceof PaperWorld paperWorld) {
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
