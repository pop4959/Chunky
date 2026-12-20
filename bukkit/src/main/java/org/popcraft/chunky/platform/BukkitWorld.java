package org.popcraft.chunky.platform;

import org.bukkit.Effect;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.plugin.java.JavaPlugin;
import org.popcraft.chunky.ChunkyBukkit;
import org.popcraft.chunky.platform.util.Location;
import org.popcraft.chunky.util.Input;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

public class BukkitWorld implements World {
    private static final int TICKING_LOAD_DURATION = Input.tryInteger(System.getProperty("chunky.tickingLoadDuration")).orElse(0);
    private static final boolean AWAIT_TICKET_REMOVAL = Boolean.getBoolean("chunky.awaitTicketRemoval");
    private final JavaPlugin plugin = JavaPlugin.getPlugin(ChunkyBukkit.class);
    private final org.bukkit.World world;
    private final Border worldBorder;

    public BukkitWorld(final org.bukkit.World world) {
        this.world = world;
        this.worldBorder = new BukkitBorder(world.getWorldBorder());
    }

    @Override
    public String getName() {
        return world.getName();
    }

    @Override
    public String getKey() {
        return world.getKey().toString();
    }

    @Override
    public CompletableFuture<Boolean> isChunkGenerated(final int x, final int z) {
        if (Paper.isPaper() && Paper.hasChunkGenerationState()) {
            return Paper.isChunkGeneratedAsync(world, x, z);
        }
        if (Paper.isPaper()) {
            return CompletableFuture.supplyAsync(() -> {
                try {
                    return world.isChunkGenerated(x, z);
                } catch (CompletionException e) {
                    return false;
                }
            });
        } else {
            return CompletableFuture.completedFuture(world.getChunkAt(x, z, false).isGenerated());
        }
    }

    private CompletableFuture<Void> getChunkFuture(final int x, final int z) {
        final CompletableFuture<Void> chunkFuture;
        if (Paper.isPaper()) {
            chunkFuture = CompletableFuture.allOf(Paper.getChunkAtAsync(world, x, z));
        } else {
            chunkFuture = CompletableFuture.allOf(CompletableFuture.completedFuture(world.getChunkAt(x, z)));
        }

        return chunkFuture;
    }

    @Override
    public CompletableFuture<Void> getChunkAtAsync(final int x, final int z) {
        final CompletableFuture<Void> chunkFuture = this.getChunkFuture(x, z);
        if (TICKING_LOAD_DURATION > 0) {
            final CompletableFuture<Void> removeTicketFuture = new CompletableFuture<>();
            final CompletableFuture<Void> scheduled = chunkFuture.thenAccept(ignored -> {
                final Runnable addTicketTask = () -> world.addPluginChunkTicket(x, z, plugin);
                final Runnable removeTicketTask = () -> {
                    try {
                        world.removePluginChunkTicket(x, z, plugin);
                        removeTicketFuture.complete(null);
                    } catch (RuntimeException e) {
                        removeTicketFuture.completeExceptionally(e);
                        throw e;
                    }
                };
                if (Folia.isFolia()) {
                    final org.bukkit.Location location = new org.bukkit.Location(world, x << 4, 0, z << 4);
                    Folia.schedule(plugin, location, addTicketTask);
                    CompletableFuture.runAsync(() -> Folia.schedule(plugin, location, removeTicketTask), CompletableFuture.delayedExecutor(TICKING_LOAD_DURATION, TimeUnit.SECONDS))
                            .exceptionally(error -> {
                                removeTicketFuture.completeExceptionally(error);
                                return null;
                            });
                } else {
                    if (plugin.getServer().getScheduler().scheduleSyncDelayedTask(plugin, addTicketTask) == -1
                            || plugin.getServer().getScheduler().scheduleSyncDelayedTask(plugin, removeTicketTask, TICKING_LOAD_DURATION * 20L) == -1) {
                        throw new IllegalStateException("Could not schedule chunk ticket in " + world.getName());
                    }
                }
            });
            if (AWAIT_TICKET_REMOVAL) {
                return scheduled.thenCompose(ignored -> removeTicketFuture);
            }
        }
        return chunkFuture;
    }

    @Override
    public UUID getUUID() {
        return world.getUID();
    }

    @Override
    public int getSeaLevel() {
        return world.getSeaLevel();
    }

    @Override
    public Location getSpawn() {
        final org.bukkit.Location spawnLocation = world.getSpawnLocation();
        return new Location(this, spawnLocation.getX(), spawnLocation.getY(), spawnLocation.getZ(), spawnLocation.getYaw(), spawnLocation.getPitch());
    }

    @Override
    public Border getWorldBorder() {
        return worldBorder;
    }

    @Override
    public int getElevation(final int x, final int z) {
        if (Folia.isFolia() && !Folia.isTickThread(this.world, x >> 4, z >> 4)) {
            throw new IllegalStateException("Async getElevation call");
        } else {
            return getElevationForLocation(x, z);
        }
    }

    @Override
    public CompletableFuture<Integer> getElevationAtAsync(final int x, final int z) {
        final int chunkX = x >> 4;
        final int chunkZ = z >> 4;

        return this.getChunkFuture(chunkX, chunkZ).thenApplyAsync(ignored -> this.getElevationForLocation(x, z), getMainThreadExecutor(chunkX, chunkZ));
    }

    private int getElevationForLocation(final int x, final int z) {
        final int height = world.getHighestBlockYAt(x, z) + 1;
        final int logicalHeight = world.getLogicalHeight();
        if (height >= logicalHeight) {
            Block block = world.getBlockAt(x, logicalHeight, z);
            int air = 0;
            while (block.getY() > world.getMinHeight()) {
                block = block.getRelative(BlockFace.DOWN);
                final Material type = block.getType();
                if (type.isSolid() && air > 1) {
                    return block.getY() + 1;
                }
                air = type.isAir() ? air + 1 : 0;
            }
        }
        return height;
    }

    /**
     * {@return a new executor that executes tasks on the main thread}
     * <p>
     * Must not be passed around different threads, since it shortcuts to immediately running tasks if the calling thread is already a main thread.
     *
     * @param chunkX The chunk x coord (for Folia)
     * @param chunkZ The chunk z coord (for Folia)
     */
    private Executor getMainThreadExecutor(final int chunkX, final int chunkZ) {
        if (!Folia.isFolia()) {
            if (plugin.getServer().isPrimaryThread()) {
                return Runnable::run;
            } else {
                return runnable -> plugin.getServer().getScheduler().runTask(plugin, runnable);
            }
        }

        if (Folia.isTickThread(world, chunkX, chunkZ)) {
            return Runnable::run;
        } else {
            return runnable -> Folia.schedule(plugin, world, chunkX, chunkZ, runnable);
        }
    }

    @Override
    public int getMaxElevation() {
        return world.getLogicalHeight();
    }

    @Override
    public void playEffect(final Player player, final String effect) {
        final Effect effectType;
        try {
            effectType = Effect.valueOf(effect.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return;
        }
        final Location location = player.getLocation();
        final org.bukkit.Location bukkitLocation = new org.bukkit.Location(world, location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
        world.playEffect(bukkitLocation, effectType, 0);
    }

    @Override
    public void playSound(final Player player, final String sound) {
        final Sound soundType;
        try {
            soundType = Sound.valueOf(sound.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return;
        }
        final Location location = player.getLocation();
        final org.bukkit.Location bukkitLocation = new org.bukkit.Location(world, location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
        world.playSound(bukkitLocation, soundType, 2f, 1f);
    }

    @Override
    public Optional<Path> getDirectory(final String name) {
        if (name == null) {
            return Optional.empty();
        }
        final NamespacedKey worldKey = world.getKey();
        final org.bukkit.World.Environment environment = world.getEnvironment();
        final String parent;
        final String dimension;
        if (org.bukkit.World.Environment.NETHER.equals(environment)) {
            parent = "DIM-1";
            dimension = "the_nether";
        } else if (org.bukkit.World.Environment.THE_END.equals(environment)) {
            parent = "DIM1";
            dimension = "the_end";
        } else if (org.bukkit.World.Environment.CUSTOM.equals(environment)) {
            parent = "";
            dimension = worldKey.getKey();
        } else {
            parent = "";
            dimension = "overworld";
        }
        final Path bukkitDir = world.getWorldFolder().toPath().resolve(parent).normalize().resolve(name);
        final Path vanillaDir = world.getWorldFolder().toPath().normalize().resolve(name);
        final Path spigotDir = world.getWorldFolder().toPath().resolve("dimensions").resolve(worldKey.getNamespace()).resolve(dimension).resolve(name);
        final Path directory;
        if (Files.isDirectory(bukkitDir)) {
            directory = bukkitDir;
        } else if (Files.isDirectory(vanillaDir)) {
            directory = vanillaDir;
        } else {
            directory = spigotDir;
        }
        return Files.isDirectory(directory) ? Optional.of(directory) : Optional.empty();
    }

    public String getDimension() {
        return switch (world.getEnvironment()) {
            case NORMAL -> "overworld";
            case NETHER -> "nether";
            case THE_END -> "end";
            default -> "custom";
        };
    }
}
