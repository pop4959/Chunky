package org.popcraft.chunky.util;

import org.popcraft.chunky.nbt.CompoundTag;
import org.popcraft.chunky.nbt.StringTag;
import org.popcraft.chunky.nbt.util.Chunk;
import org.popcraft.chunky.nbt.util.ChunkFilter;
import org.popcraft.chunky.nbt.util.RegionFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public final class RegionStatusReader implements AutoCloseable {
    static final ChunkFilter FILTER = ChunkFilter.ofTags(RegionStatusReader::isIncomplete, "xPos", "zPos", "Status", "isLightOn", "LastUpdate", "DataVersion")
            .withAlias("Status", "status");
    private static final boolean UPDATE_CHUNK_NBT = Boolean.getBoolean("chunky.updateChunkNbt");
    private static final boolean LOAD_OUTDATED_CHUNKS = Boolean.parseBoolean(System.getProperty("chunky.loadOutdatedChunks", "true"));
    private static final int THREADS = Math.max(1, Input.tryInteger(System.getProperty("chunky.regionReaderThreads")).orElse(Runtime.getRuntime().availableProcessors() / 4));
    private final Path regionDirectory;
    private final RegionCache.WorldState worldState;
    private final int dataVersion;
    private final ExecutorService executor;
    private final Map<Long, CompletableFuture<Void>> regions = new ConcurrentHashMap<>();
    private final Set<Long> incompleteChunks = ConcurrentHashMap.newKeySet();

    public RegionStatusReader(final String worldName, final Path regionDirectory, final RegionCache.WorldState worldState, final int dataVersion) {
        this.regionDirectory = regionDirectory;
        this.worldState = worldState;
        this.dataVersion = dataVersion;
        final AtomicInteger count = new AtomicInteger();
        this.executor = Executors.newFixedThreadPool(THREADS, runnable -> {
            final Thread thread = new Thread(runnable, "Chunky Region Reader - %s #%d".formatted(worldName, count.incrementAndGet()));
            thread.setDaemon(true);
            return thread;
        });
    }

    public CompletableFuture<ChunkState> getState(final int x, final int z) {
        if (UPDATE_CHUNK_NBT) {
            return CompletableFuture.completedFuture(ChunkState.UNKNOWN);
        }
        final int regionX = x >> 5;
        final int regionZ = z >> 5;
        return regions.computeIfAbsent(ChunkMath.pack(regionX, regionZ), ignored -> {
            final CompletableFuture<?>[] parts = new CompletableFuture<?>[THREADS];
            for (int part = 0; part < THREADS; ++part) {
                final int index = part;
                parts[part] = CompletableFuture.runAsync(() -> read(regionX, regionZ, index), executor);
            }
            return CompletableFuture.allOf(parts);
        }).thenApply(ignored -> {
            if (worldState.isGenerated(x, z)) {
                return ChunkState.GENERATED;
            }
            return incompleteChunks.contains(ChunkMath.pack(x, z)) ? ChunkState.INCOMPLETE : ChunkState.UNKNOWN;
        }).exceptionally(ignored -> ChunkState.UNKNOWN);
    }

    private void read(final int regionX, final int regionZ, final int part) {
        final Path file = regionDirectory.resolve("r.%d.%d.mca".formatted(regionX, regionZ));
        if (!Files.exists(file)) {
            return;
        }
        final RegionFile regionFile = new RegionFile(file.toFile(), FILTER, part, THREADS);
        for (final Chunk chunk : regionFile.getChunks()) {
            if (chunk.getData() instanceof final CompoundTag data && isValid(data, chunk.getX(), chunk.getZ())) {
                if (isFull(data) && !isOutdated(data)) {
                    worldState.setGenerated(chunk.getX(), chunk.getZ());
                } else {
                    incompleteChunks.add(ChunkMath.pack(chunk.getX(), chunk.getZ()));
                }
            }
        }
    }

    private boolean isOutdated(final CompoundTag data) {
        return LOAD_OUTDATED_CHUNKS && dataVersion > 0 && data.getInt("DataVersion")
                .map(chunkDataVersion -> chunkDataVersion.value() < dataVersion)
                .orElse(true);
    }

    static boolean isValid(final CompoundTag data, final int x, final int z) {
        return data.getInt("xPos").filter(xPos -> xPos.value() == x).isPresent()
                && data.getInt("zPos").filter(zPos -> zPos.value() == z).isPresent();
    }

    static boolean isFullStatus(final CompoundTag data) {
        return data.getString("Status").map(StringTag::value)
                .filter(status -> "minecraft:full".equals(status) || "full".equals(status))
                .isPresent();
    }

    static boolean isFull(final CompoundTag data) {
        final boolean lit = data.get("isLightOn").isPresent();
        final boolean saved = data.getLong("LastUpdate").filter(lastUpdate -> lastUpdate.value() > 0).isPresent();
        return isFullStatus(data) && lit && saved;
    }

    static boolean isIncomplete(final CompoundTag data) {
        return data.get("xPos").isPresent() && data.get("zPos").isPresent() && data.get("Status").isPresent() && !isFullStatus(data);
    }

    @Override
    public void close() {
        executor.shutdown();
    }

    public enum ChunkState {
        GENERATED,
        INCOMPLETE,
        UNKNOWN
    }
}
