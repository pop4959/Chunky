package org.popcraft.chunky;

import org.popcraft.chunky.api.event.task.GenerationCompleteEvent;
import org.popcraft.chunky.api.event.task.GenerationProgressEvent;
import org.popcraft.chunky.api.event.task.GenerationStartEvent;
import org.popcraft.chunky.event.task.GenerationTaskFinishEvent;
import org.popcraft.chunky.event.task.GenerationTaskUpdateEvent;
import org.popcraft.chunky.iterator.ChunkIterator;
import org.popcraft.chunky.iterator.ChunkIteratorFactory;
import org.popcraft.chunky.platform.Sender;
import org.popcraft.chunky.shape.Shape;
import org.popcraft.chunky.shape.ShapeFactory;
import org.popcraft.chunky.util.ChunkCoordinate;
import org.popcraft.chunky.util.Input;
import org.popcraft.chunky.util.MaxWorkingCount;
import org.popcraft.chunky.util.Pair;
import org.popcraft.chunky.util.RateLimiter;
import org.popcraft.chunky.util.RegionCache;
import org.popcraft.chunky.util.RegionStatusReader;
import org.popcraft.chunky.util.TranslationKey;

import java.util.Deque;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public class GenerationTask implements Runnable {
    private static final double SAMPLE_INTERVAL = 1000d * Math.max(Input.tryInteger(System.getProperty("chunky.sampleInterval")).orElse(30), 30);
    private static final double SAMPLE_SUB_INTERVAL = SAMPLE_INTERVAL / 30;
    private static final long AUTO_SAVE_INTERVAL = 1000L * Math.max(Input.tryInteger(System.getProperty("chunky.autoSaveInterval")).orElse(60), 0);
    private final Chunky chunky;
    private final Selection selection;
    private final Shape shape;
    private final AtomicLong startTime = new AtomicLong();
    private final AtomicLong updateTime = new AtomicLong();
    private final AtomicLong finishedChunks = new AtomicLong();
    private final TreeSet<Long> inFlightChunks = new TreeSet<>();
    private final Deque<Pair<Long, AtomicLong>> updateSamples = new ConcurrentLinkedDeque<>();
    private final Progress progress;
    private final RegionCache.WorldState worldState;
    private final RateLimiter rateLimiter;
    private ChunkIterator chunkIterator;
    private volatile boolean stopped, cancelled;
    private volatile ChunkCoordinate failedChunk;
    private boolean continued;
    private long prevTime;
    private long lastAutomaticSave, autoSaveCount, autoSaveTime;
    private String owner;

    public GenerationTask(final Chunky chunky, final Selection selection, final long count, final long time, final boolean cancelled) {
        this(chunky, selection);
        this.chunkIterator = ChunkIteratorFactory.getChunkIterator(selection, count);
        this.finishedChunks.set(count);
        this.cancelled = cancelled;
        this.continued = true;
        this.prevTime = time;
    }

    public GenerationTask(final Chunky chunky, final Selection selection) {
        this.chunky = chunky;
        this.selection = selection;
        this.chunkIterator = ChunkIteratorFactory.getChunkIterator(selection);
        this.shape = ShapeFactory.getShape(selection);
        this.progress = new Progress(selection.world().getName());
        this.worldState = chunky.getRegionCache().getWorld(selection.world().getName());
        this.rateLimiter = new RateLimiter((long) SAMPLE_INTERVAL, selection.rateLimit());
    }

    private synchronized void update(final int chunkX, final int chunkZ, final boolean loaded, final long chunkIndex) {
        if (stopped) {
            return;
        }
        synchronized (inFlightChunks) {
            if (chunkIndex >= 0) {
                inFlightChunks.remove(chunkIndex);
            }
            progress.chunkCount = finishedChunks.addAndGet(1);
        }
        progress.percentComplete = 100f * progress.chunkCount / chunkIterator.total();
        final long currentTime = System.currentTimeMillis();
        final Pair<Long, AtomicLong> bin = updateSamples.peekLast();
        if (loaded) {
            worldState.setGenerated(chunkX, chunkZ);
            if (bin != null && currentTime - bin.left() < SAMPLE_SUB_INTERVAL) {
                bin.right().addAndGet(1);
            } else if (updateSamples.add(Pair.of(currentTime, new AtomicLong(1)))) {
                while (!updateSamples.isEmpty() && currentTime - updateSamples.peek().left() > SAMPLE_INTERVAL) {
                    updateSamples.poll();
                }
            }
        }
        final Pair<Long, AtomicLong> oldest = updateSamples.peek();
        final long oldestTime = oldest == null ? currentTime : oldest.left();
        final long chunksLeft = chunkIterator.total() - finishedChunks.get();
        final double timeDiff = (currentTime - oldestTime) / 1e3;
        if (chunksLeft > 0 && timeDiff < 1e-1) {
            return;
        }
        long sampleCount = 0;
        for (Pair<Long, AtomicLong> b : updateSamples) {
            sampleCount += b.right().get();
        }
        final double rate = rateLimiter.getLimit() > 0 ? rateLimiter.rate(currentTime) : timeDiff > 0 ? sampleCount / timeDiff : 0;
        if (chunksLeft > 0 && rate <= 0) {
            return;
        }
        progress.rate = rate;
        final long time;
        if (chunksLeft == 0) {
            time = (prevTime + (currentTime - startTime.get())) / 1000;
            progress.complete = true;
        } else {
            time = (long) (chunksLeft / progress.rate);
        }
        progress.hours = time / 3600;
        progress.minutes = (time - progress.hours * 3600) / 60;
        progress.seconds = time - progress.hours * 3600 - progress.minutes * 60;
        progress.chunkX = chunkX;
        progress.chunkZ = chunkZ;
        chunky.getEventBus().call(new GenerationProgressEvent(progress.world, progress.chunkCount, progress.complete, progress.percentComplete, progress.hours, progress.minutes, progress.seconds, progress.rate, progress.chunkX, progress.chunkZ));
        if (progress.complete) {
            progress.sendUpdate(chunky.getServer().getConsole());
            if (owner != null) {
                chunky.getServer().getPlayer(owner).ifPresent(progress::sendUpdate);
            }
            chunky.getEventBus().call(new GenerationTaskUpdateEvent(this));
            return;
        }
        final boolean silentMode = chunky.getConfig().isSilent();
        final boolean updateIntervalElapsed = ((currentTime - updateTime.get()) / 1e3) > chunky.getConfig().getUpdateInterval();
        if (updateIntervalElapsed) {
            if (!silentMode) {
                progress.sendUpdate(chunky.getServer().getConsole());
            }
            chunky.getEventBus().call(new GenerationTaskUpdateEvent(this));
            updateTime.set(currentTime);
        }
    }

    private void autoSave() {
        if (AUTO_SAVE_INTERVAL <= 0) {
            return;
        }
        final long currentTime = System.currentTimeMillis();
        if (currentTime - lastAutomaticSave < AUTO_SAVE_INTERVAL) {
            return;
        }
        lastAutomaticSave = currentTime;
        chunky.getTaskLoader().saveTask(this, autoSaveCount, autoSaveTime);
        autoSaveCount = getResumeCount();
        autoSaveTime = getTotalTime();
    }

    @Override
    public void run() {
        final String poolThreadName = Thread.currentThread().getName();
        Thread.currentThread().setName(String.format("Chunky-%s Thread", selection.world().getName()));
        chunky.getEventBus().call(new GenerationStartEvent(selection.world().getName(), selection.shape(), selection.centerX(), selection.centerZ(), selection.radiusX(), selection.radiusZ(), chunkIterator.name(), owner, continued));
        if (!chunkIterator.process()) {
            stop(true);
        }
        final int maxWorkingCount = MaxWorkingCount.get();
        final Semaphore working = new Semaphore(maxWorkingCount);
        final boolean forceLoadExistingChunks = chunky.getConfig().isForceLoadExistingChunks();
        final RegionStatusReader regionStatusReader = !forceLoadExistingChunks ?
                selection.world().getRegionDirectory().map(regionDirectory -> new RegionStatusReader(selection.world().getName(), regionDirectory, worldState, chunky.getServer().getDataVersion())).orElse(null) :
                null;
        startTime.set(System.currentTimeMillis());
        lastAutomaticSave = startTime.get();
        autoSaveCount = getResumeCount();
        autoSaveTime = getTotalTime();
        long nextChunkIndex = finishedChunks.get();
        try {
            while (!stopped && chunkIterator.hasNext()) {
                final ChunkCoordinate chunk = chunkIterator.next();
                final long chunkIndex = nextChunkIndex++;
                final int chunkCenterX = (chunk.x() << 4) + 8;
                final int chunkCenterZ = (chunk.z() << 4) + 8;
                if (!shape.isBounding(chunkCenterX, chunkCenterZ)
                        || (!forceLoadExistingChunks && worldState.isGenerated(chunk.x(), chunk.z()))) {
                    update(chunk.x(), chunk.z(), false, -1);
                    continue;
                }
                if (!acquireWhileRunning(working, 1)) {
                    break;
                }
                final long rateWindow = rateLimiter.acquire(working, maxWorkingCount, () -> stopped);
                if (stopped || Thread.currentThread().isInterrupted()) {
                    working.release();
                    if (!stopped) {
                        stop(false);
                    }
                    break;
                }
                synchronized (inFlightChunks) {
                    inFlightChunks.add(chunkIndex);
                }
                isChunkGenerated(chunk, forceLoadExistingChunks, regionStatusReader)
                        .thenCompose(generated -> stopped || Boolean.TRUE.equals(generated) ? CompletableFuture.completedFuture(null)
                                : selection.world().getChunkAtAsync(chunk.x(), chunk.z()))
                        .whenComplete((ignored, throwable) -> {
                            try {
                                rateLimiter.release(rateWindow);
                                if (throwable == null) {
                                    update(chunk.x(), chunk.z(), true, chunkIndex);
                                } else if (!stopped) {
                                    failedChunk = chunk;
                                    stopped = true;
                                    if (chunky.isDebugErrors()) {
                                        throwable.printStackTrace();
                                    }
                                }
                            } finally {
                                working.release();
                            }
                        });
                autoSave();
            }
            // A normally exhausted iterator can still have unfinished platform futures.
            acquireWhileRunning(working, maxWorkingCount);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (!stopped) {
                stop(false);
            }
        }
        if (regionStatusReader != null) {
            regionStatusReader.close();
        }
        final GenerationCompleteEvent.Reason reason;
        if (stopped) {
            final ChunkCoordinate failed = failedChunk;
            if (failed != null && !cancelled) {
                chunky.getServer().getConsole().sendMessagePrefixed(TranslationKey.TASK_CHUNK_FAILED, selection.world().getName(), failed.x(), failed.z(), "/chunky continue");
            } else {
                chunky.getServer().getConsole().sendMessagePrefixed(TranslationKey.TASK_STOPPED, selection.world().getName());
            }
            reason = cancelled ? GenerationCompleteEvent.Reason.CANCELLED : GenerationCompleteEvent.Reason.PAUSED;
        } else {
            cancelled = true;
            reason = GenerationCompleteEvent.Reason.COMPLETED;
        }
        final Map<String, GenerationTask> generationTasks = chunky.getGenerationTasks();
        final String world = selection.world().getName();
        if (generationTasks.getOrDefault(world, this) == this) {
            chunky.getTaskLoader().saveTask(this);
        }
        generationTasks.remove(world, this);
        Thread.currentThread().setName(poolThreadName);
        chunky.getEventBus().call(new GenerationTaskFinishEvent(this));
        chunky.getEventBus().call(createCompleteEvent(reason));
    }

    private boolean acquireWhileRunning(final Semaphore working, final int permits) throws InterruptedException {
        while (!stopped) {
            if (working.tryAcquire(permits, 100, TimeUnit.MILLISECONDS)) {
                return true;
            }
        }
        return false;
    }

    private CompletableFuture<Boolean> isChunkGenerated(final ChunkCoordinate chunk, final boolean forceLoadExistingChunks,
                                                        final RegionStatusReader regionStatusReader) {
        try {
            if (forceLoadExistingChunks) {
                return CompletableFuture.completedFuture(false);
            }
            if (regionStatusReader == null) {
                return selection.world().isChunkGenerated(chunk.x(), chunk.z());
            }
            return regionStatusReader.getState(chunk.x(), chunk.z()).thenCompose(state -> switch (state) {
                case GENERATED -> CompletableFuture.completedFuture(true);
                case INCOMPLETE -> CompletableFuture.completedFuture(false);
                case UNKNOWN -> selection.world().isChunkGenerated(chunk.x(), chunk.z());
            });
        } catch (RuntimeException e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    public GenerationCompleteEvent createCompleteEvent(final GenerationCompleteEvent.Reason reason) {
        final long chunks = GenerationCompleteEvent.Reason.COMPLETED.equals(reason) ? chunkIterator.total() : getCount();
        return new GenerationCompleteEvent(selection.world().getName(), selection.shape(), selection.centerX(), selection.centerZ(), selection.radiusX(), selection.radiusZ(), chunkIterator.name(), owner, chunks, getTotalTime(), reason);
    }

    public void stop(final boolean cancelled) {
        this.cancelled = cancelled;
        this.stopped = true;
    }

    public Optional<String> getOwner() {
        return Optional.ofNullable(owner);
    }

    public void setOwner(final String owner) {
        this.owner = owner;
    }

    public Chunky getChunky() {
        return chunky;
    }

    public Selection getSelection() {
        return selection;
    }

    public long getCount() {
        return finishedChunks.get();
    }

    public long getResumeCount() {
        // Iterator offsets must not skip earlier chunks that are still in flight.
        synchronized (inFlightChunks) {
            return inFlightChunks.isEmpty() ? finishedChunks.get() : inFlightChunks.first();
        }
    }

    public ChunkIterator getChunkIterator() {
        return chunkIterator;
    }

    public RateLimiter getRateLimiter() {
        return rateLimiter;
    }

    public Shape getShape() {
        return shape;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public long getTotalTime() {
        return prevTime + (startTime.get() > 0 ? System.currentTimeMillis() - startTime.get() : 0);
    }

    public Progress getProgress() {
        return progress;
    }

    @SuppressWarnings("unused")
    public static final class Progress {
        private final String world;
        private long chunkCount;
        private boolean complete;
        private float percentComplete;
        private long hours, minutes, seconds;
        private double rate;
        private int chunkX, chunkZ;

        private Progress(final String world) {
            this.world = world;
        }

        public String getWorld() {
            return world;
        }

        public long getChunkCount() {
            return chunkCount;
        }

        public boolean isComplete() {
            return complete;
        }

        public float getPercentComplete() {
            return percentComplete;
        }

        public long getHours() {
            return hours;
        }

        public long getMinutes() {
            return minutes;
        }

        public long getSeconds() {
            return seconds;
        }

        public double getRate() {
            return rate;
        }

        public int getChunkX() {
            return chunkX;
        }

        public int getChunkZ() {
            return chunkZ;
        }

        public void sendUpdate(final Sender sender) {
            if (complete) {
                sender.sendMessagePrefixed(TranslationKey.TASK_DONE, world, chunkCount, String.format("%.2f", percentComplete), String.format("%01d", hours), String.format("%02d", minutes), String.format("%02d", seconds));
            } else {
                sender.sendMessagePrefixed(TranslationKey.TASK_UPDATE, world, chunkCount, String.format("%.2f", percentComplete), String.format("%01d", hours), String.format("%02d", minutes), String.format("%02d", seconds), String.format("%.1f", rate), chunkX, chunkZ);
            }
        }
    }
}
