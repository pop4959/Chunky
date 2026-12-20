package org.popcraft.chunky;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.popcraft.chunky.api.event.task.GenerationCompleteEvent;
import org.popcraft.chunky.api.event.task.GenerationProgressEvent;
import org.popcraft.chunky.command.CommandArguments;
import org.popcraft.chunky.command.CommandLiteral;
import org.popcraft.chunky.platform.Config;
import org.popcraft.chunky.platform.Sender;
import org.popcraft.chunky.platform.Server;
import org.popcraft.chunky.platform.World;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class GenerationTaskTest {
    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    private final CompletableFuture<GenerationCompleteEvent> completion = new CompletableFuture<>();
    private final CompletableFuture<GenerationProgressEvent> finalProgress = new CompletableFuture<>();
    private Chunky chunky;
    private World world;

    @After
    public void disable() {
        if (chunky != null) {
            chunky.disable();
        }
    }

    @Test
    public void waitsForTheLastChunkAndReportsProgressBeforeCompletion() throws Exception {
        final CompletableFuture<Void> chunk = new CompletableFuture<>();
        final CompletableFuture<Void> requested = new CompletableFuture<>();
        start(0, () -> {
            requested.complete(null);
            return chunk;
        });
        try {
            requested.get(5, TimeUnit.SECONDS);
            assertThrows(TimeoutException.class, () -> completion.get(200, TimeUnit.MILLISECONDS));
            assertTrue(chunky.getApi().isRunning("world"));
        } finally {
            chunk.complete(null);
        }
        final GenerationCompleteEvent result = completion.get(5, TimeUnit.SECONDS);
        assertTrue(finalProgress.isDone());
        assertEquals(GenerationCompleteEvent.Reason.COMPLETED, result.reason());
        assertEquals(1L, result.chunks());
        assertFalse(chunky.getApi().isRunning("world"));
        assertEquals(1L, chunky.getTaskLoader().loadTask(world).orElseThrow().getCount());
    }

    @Test
    public void pausesWithoutWaitingAndSavesBeforeTheFirstUnfinishedChunk() throws Exception {
        final CompletableFuture<Void> pending = new CompletableFuture<>();
        final AtomicInteger requests = new AtomicInteger();
        start(16, () -> requests.getAndIncrement() == 0 ? pending : CompletableFuture.completedFuture(null));
        try {
            final GenerationTask task = chunky.getGenerationTasks().get("world");
            final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (task.getCount() < 8 && System.nanoTime() < deadline) {
                Thread.sleep(10);
            }
            assertEquals(8L, task.getCount());
            assertEquals(0L, task.getResumeCount());
            assertTrue(chunky.getApi().pauseTask("world"));
            final GenerationCompleteEvent result = completion.get(5, TimeUnit.SECONDS);
            assertEquals(GenerationCompleteEvent.Reason.PAUSED, result.reason());
            assertEquals(8L, result.chunks());
            final GenerationTask saved = chunky.getTaskLoader().loadTask(world).orElseThrow();
            assertFalse(saved.isCancelled());
            assertEquals(0L, saved.getCount());
        } finally {
            pending.complete(null);
        }
    }

    @Test
    public void keepsAFailedChunkResumableInsteadOfReportingSuccess() throws Exception {
        final AtomicInteger requests = new AtomicInteger();
        start(0, () -> {
            if (requests.getAndIncrement() == 0) {
                throw new IllegalStateException("simulated chunk load failure");
            }
            return CompletableFuture.completedFuture(null);
        });
        final GenerationCompleteEvent result = completion.get(5, TimeUnit.SECONDS);
        assertEquals(GenerationCompleteEvent.Reason.PAUSED, result.reason());
        assertEquals(0L, result.chunks());
        assertFalse(finalProgress.isDone());

        final CompletableFuture<GenerationCompleteEvent> retried = new CompletableFuture<>();
        chunky.getApi().onGenerationComplete(retried::complete);
        assertTrue(chunky.getApi().continueTask("world"));
        assertEquals(GenerationCompleteEvent.Reason.COMPLETED, retried.get(5, TimeUnit.SECONDS).reason());
        assertEquals(2, requests.get());
    }

    private void start(final int radius, final Supplier<CompletableFuture<Void>> loadChunk) throws IOException {
        final Path directory = temp.newFolder().toPath();
        world = stub(World.class, method -> switch (method) {
            case "getName" -> "world";
            case "getChunkAtAsync" -> loadChunk.get();
            default -> throw new AssertionError(method);
        });
        final Sender console = stub(Sender.class, method -> switch (method) {
            case "isPlayer" -> false;
            case "sendMessage", "sendMessagePrefixed" -> null;
            default -> throw new AssertionError(method);
        });
        final Config config = stub(Config.class, method -> switch (method) {
            case "getDirectory", "getDataDirectory" -> directory;
            case "getPlayerPauseCount", "getUpdateInterval" -> 0;
            case "isForceLoadExistingChunks", "isSilent" -> true;
            default -> throw new AssertionError(method);
        });
        final Server server = stub(Server.class, method -> switch (method) {
            case "getWorlds" -> List.of(world);
            case "getWorld" -> Optional.of(world);
            case "getConsole" -> console;
            default -> throw new AssertionError(method);
        });
        chunky = new Chunky(server, config);
        chunky.getApi().onGenerationComplete(completion::complete);
        chunky.getApi().onGenerationProgress(progress -> {
            if (progress.complete()) {
                finalProgress.complete(progress);
            }
        });
        chunky.getCommands().get(CommandLiteral.START).execute(console,
                CommandArguments.of("world", "square", "0", "0", Integer.toString(radius)));
    }

    private static <T> T stub(final Class<T> type, final Function<String, Object> body) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> body.apply(method.getName())));
    }
}
