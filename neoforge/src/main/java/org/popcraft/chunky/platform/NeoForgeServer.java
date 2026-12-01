package org.popcraft.chunky.platform;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerInterface;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.Level;
import org.popcraft.chunky.ChunkyNeoForge;
import org.popcraft.chunky.integration.Integration;

import java.util.*;
import java.util.stream.Collectors;

public class NeoForgeServer implements Server {
    private final ChunkyNeoForge plugin;
    private final MinecraftServer server;

    public NeoForgeServer(final ChunkyNeoForge plugin, final MinecraftServer server) {
        this.plugin = plugin;
        this.server = server;
    }

    @Override
    public Map<String, Integration> getIntegrations() {
        return Map.of();
    }

    @Override
    public Optional<World> getWorld(final String name) {
        return Optional.ofNullable(Identifier.tryParse(name))
                .map(resourceLocation -> server.getLevel(ResourceKey.create(Registries.DIMENSION, resourceLocation)))
                .or(() -> {
                    for (final ServerLevel level : server.getAllLevels()) {
                        if (name.equals(level.dimension().identifier().getPath())) {
                            return Optional.of(level);
                        }
                    }
                    return Optional.empty();
                })
                .map(NeoForgeWorld::new);
    }

    @Override
    public List<World> getWorlds() {
        final List<World> worlds = new ArrayList<>();
        server.getAllLevels().forEach(world -> worlds.add(new NeoForgeWorld(world)));
        return worlds;
    }

    @Override
    public int getMaxWorldSize() {
        if (server instanceof final ServerInterface serverInterface) {
            return serverInterface.getProperties().maxWorldSize;
        } else {
            return server.getAbsoluteMaxWorldSize();
        }
    }

    @Override
    public Sender getConsole() {
        return new NeoForgeSender(server.createCommandSourceStack());
    }

    @Override
    public Collection<Player> getPlayers() {
        return server.getPlayerList().getPlayers().stream().map(NeoForgePlayer::new).collect(Collectors.toList());
    }

    @Override
    public Optional<Player> getPlayer(final String name) {
        return Optional.ofNullable(server.getPlayerList().getPlayerByName(name)).map(NeoForgePlayer::new);
    }

    @Override
    public Config getConfig() {
        return plugin.getChunky().getConfig();
    }

    @Override
    public BossBar createBossBar(World world) {
        final ServerBossEvent bossBar = new ServerBossEvent(
                UUID.randomUUID(),
                Component.nullToEmpty(world.getKey()),
                bossBarColor(Identifier.tryParse(world.getKey())),
                BossEvent.BossBarOverlay.PROGRESS
        );
        bossBar.setDarkenScreen(false);
        bossBar.setPlayBossMusic(false);
        bossBar.setCreateWorldFog(false);
        if (this.server.isSingleplayer()) {
            final boolean silent = plugin.getChunky().getConfig().isSilent();
            bossBar.setVisible(!silent);
        }
        return new NeoForgeBossBar(bossBar, this.server);
    }

    private static BossEvent.BossBarColor bossBarColor(Identifier worldIdentifier) {
        final BossEvent.BossBarColor bossBarColor;
        if (Level.OVERWORLD.identifier().equals(worldIdentifier)) {
            bossBarColor = BossEvent.BossBarColor.GREEN;
        } else if (Level.NETHER.identifier().equals(worldIdentifier)) {
            bossBarColor = BossEvent.BossBarColor.RED;
        } else if (Level.END.identifier().equals(worldIdentifier)) {
            bossBarColor = BossEvent.BossBarColor.PURPLE;
        } else {
            bossBarColor = BossEvent.BossBarColor.BLUE;
        }
        return bossBarColor;
    }
}
