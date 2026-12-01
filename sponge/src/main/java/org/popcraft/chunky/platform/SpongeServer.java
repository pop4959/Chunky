package org.popcraft.chunky.platform;

import net.kyori.adventure.bossbar.BossBar.Color;
import net.kyori.adventure.bossbar.BossBar.Flag;
import net.kyori.adventure.bossbar.BossBar.Overlay;
import net.kyori.adventure.text.Component;
import org.popcraft.chunky.ChunkySponge;
import org.popcraft.chunky.integration.Integration;
import org.spongepowered.api.ResourceKey;

import java.util.*;

public class SpongeServer implements Server {
    private static final int MAX_WORLD_SIZE = 29999984;
    private final ChunkySponge plugin;
    private final Map<String, Integration> integrations;

    public SpongeServer(final ChunkySponge plugin) {
        this.plugin = plugin;
        this.integrations = new HashMap<>();
    }

    @Override
    public Map<String, Integration> getIntegrations() {
        return integrations;
    }

    @Override
    public Optional<World> getWorld(final String name) {
        return plugin.getGame().server().worldManager().world(ResourceKey.resolve(name)).map(SpongeWorld::new);
    }

    @Override
    public List<World> getWorlds() {
        final List<World> worlds = new ArrayList<>();
        plugin.getGame().server().worldManager().worlds().forEach(world -> worlds.add(new SpongeWorld(world)));
        return worlds;
    }

    @Override
    public int getMaxWorldSize() {
        return MAX_WORLD_SIZE;
    }

    @Override
    public Sender getConsole() {
        return new SpongeSender(plugin.getGame().systemSubject());
    }

    @Override
    public Collection<Player> getPlayers() {
        final Collection<Player> players = new ArrayList<>();
        plugin.getGame().server().onlinePlayers().forEach(player -> players.add(new SpongePlayer(player)));
        return players;
    }

    @Override
    public Optional<Player> getPlayer(final String name) {
        return plugin.getGame().server().player(name).map(SpongePlayer::new);
    }

    @Override
    public Config getConfig() {
        return plugin.getChunky().getConfig();
    }

    @Override
    public BossBar createBossBar(World world) {
        final net.kyori.adventure.bossbar.BossBar bossBar = net.kyori.adventure.bossbar.BossBar.bossBar(
                Component.text(world.getKey()),
                0.0f,
                Color.WHITE,
                Overlay.PROGRESS
        );

        bossBar.removeFlag(Flag.DARKEN_SCREEN);
        bossBar.removeFlag(Flag.PLAY_BOSS_MUSIC);
        bossBar.removeFlag(Flag.CREATE_WORLD_FOG);
        return new SpongeBossBar(bossBar, this.plugin.getGame().server());
    }
}
