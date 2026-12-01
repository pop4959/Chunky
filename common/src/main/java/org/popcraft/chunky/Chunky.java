package org.popcraft.chunky;

import org.popcraft.chunky.api.ChunkyAPI;
import org.popcraft.chunky.api.ChunkyAPIImpl;
import org.popcraft.chunky.command.*;
import org.popcraft.chunky.event.EventBus;
import org.popcraft.chunky.event.task.GenerationTaskFinishEvent;
import org.popcraft.chunky.event.task.GenerationTaskUpdateEvent;
import org.popcraft.chunky.listeners.BossBarTaskFinishListener;
import org.popcraft.chunky.listeners.BossBarTaskUpdateListener;
import org.popcraft.chunky.platform.*;
import org.popcraft.chunky.util.Input;
import org.popcraft.chunky.util.PendingAction;
import org.popcraft.chunky.util.PlayerPauseTask;
import org.popcraft.chunky.util.RegionCache;
import org.popcraft.chunky.util.TaskLoader;
import org.popcraft.chunky.util.TaskLogger;
import org.popcraft.chunky.util.TaskScheduler;
import org.popcraft.chunky.util.Translator;
import org.popcraft.chunky.util.Version;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class Chunky {
    private final Server server;
    private final Config config;
    private final TaskLoader taskLoader;
    private final EventBus eventBus;
    private final Selection.Builder selection;
    private final TaskScheduler scheduler = new TaskScheduler();
    private final Map<String, GenerationTask> generationTasks = new ConcurrentHashMap<>();
    private final Map<String, TrimCommand.Task> trimTasks = new ConcurrentHashMap<>();
    private final Map<String, PendingAction> pendingActions = new HashMap<>();
    private final Map<String, BossBar> bossBars = new ConcurrentHashMap<>();
    private final Set<UUID> bossBarsEnabled = Collections.synchronizedSet(new HashSet<>());
    private final RegionCache regionCache = new RegionCache();
    private final double limit;
    private final Version version;
    private final Map<String, ChunkyCommand> commands;
    private final ChunkyAPI api;
    private final PlayerPauseTask playerPauseTask;

    public Chunky(final Server server, final Config config) {
        this.server = server;
        this.config = config;
        this.taskLoader = new TaskLoader(this);
        this.eventBus = new EventBus();
        this.eventBus.subscribe(GenerationTaskUpdateEvent.class, new BossBarTaskUpdateListener(bossBars));
        this.eventBus.subscribe(GenerationTaskFinishEvent.class, new BossBarTaskFinishListener(bossBars));
        new TaskLogger(this).register(eventBus);
        this.selection = Selection.builder(this, server.getWorlds().get(0));
        this.limit = loadLimit().orElse(Double.MAX_VALUE);
        this.version = loadVersion();
        this.commands = loadCommands();
        this.api = new ChunkyAPIImpl(this);
        ChunkyProvider.register(this);
        this.playerPauseTask = new PlayerPauseTask(this);
        playerPauseTask.register(eventBus);
    }

    public void disable() {
        playerPauseTask.stop();
        taskLoader.saveTasks();
        getGenerationTasks().values().forEach(generationTask -> generationTask.stop(false));
        getScheduler().cancelTasks();
        ChunkyProvider.unregister();
    }

    private Optional<Double> loadLimit() {
        final Path limitFile = config.getDirectory().resolve(".chunky.properties");
        try (final InputStream input = Files.newInputStream(limitFile)) {
            final Properties properties = new Properties();
            properties.load(input);
            return Input.tryDouble(properties.getProperty("radius-limit"));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    private Version loadVersion() {
        try (final InputStream input = getClass().getClassLoader().getResourceAsStream("version.properties")) {
            final Properties properties = new Properties();
            properties.load(input);
            return new Version(properties.getProperty("version"));
        } catch (IOException e) {
            return Version.INVALID;
        }
    }

    private Map<String, ChunkyCommand> loadCommands() {
        final Map<String, ChunkyCommand> commandMap = new HashMap<>();
        commandMap.put(CommandLiteral.BOSS_BAR, new BossBarCommand(this));
        commandMap.put(CommandLiteral.CANCEL, new CancelCommand(this));
        commandMap.put(CommandLiteral.CENTER, new CenterCommand(this));
        commandMap.put(CommandLiteral.CONFIRM, new ConfirmCommand(this));
        commandMap.put(CommandLiteral.CONTINUE, new ContinueCommand(this));
        commandMap.put(CommandLiteral.CORNERS, new CornersCommand(this));
        commandMap.put(CommandLiteral.DEBUG, new DebugCommand(this));
        commandMap.put(CommandLiteral.HELP, new HelpCommand(this));
        commandMap.put(CommandLiteral.LIMIT, new LimitCommand(this));
        commandMap.put(CommandLiteral.PATTERN, new PatternCommand(this));
        commandMap.put(CommandLiteral.PAUSE, new PauseCommand(this));
        commandMap.put(CommandLiteral.PROGRESS, new ProgressCommand(this));
        commandMap.put(CommandLiteral.QUIET, new QuietCommand(this));
        commandMap.put(CommandLiteral.RADIUS, new RadiusCommand(this));
        commandMap.put(CommandLiteral.RELOAD, new ReloadCommand(this));
        commandMap.put(CommandLiteral.SELECTION, new SelectionCommand(this));
        commandMap.put(CommandLiteral.SHAPE, new ShapeCommand(this));
        commandMap.put(CommandLiteral.SILENT, new SilentCommand(this));
        commandMap.put(CommandLiteral.SPAWN, new SpawnCommand(this));
        commandMap.put(CommandLiteral.START, new StartCommand(this));
        commandMap.put(CommandLiteral.TRIM, new TrimCommand(this));
        commandMap.put(CommandLiteral.WORLDBORDER, new WorldBorderCommand(this));
        commandMap.put(CommandLiteral.WORLD, new WorldCommand(this));
        return commandMap;
    }

    public TaskScheduler getScheduler() {
        return scheduler;
    }

    public Server getServer() {
        return server;
    }

    public Config getConfig() {
        return config;
    }

    public TaskLoader getTaskLoader() {
        return taskLoader;
    }

    public EventBus getEventBus() {
        return eventBus;
    }

    public Map<String, GenerationTask> getGenerationTasks() {
        return generationTasks;
    }

    public Map<String, TrimCommand.Task> getTrimTasks() {
        return trimTasks;
    }

    public Map<String, ChunkyCommand> getCommands() {
        return commands;
    }

    public Selection.Builder getSelection() {
        return selection;
    }

    public Optional<Runnable> getPendingAction(final Sender sender) {
        pendingActions.values().removeIf(PendingAction::hasExpired);
        final PendingAction pendingAction = pendingActions.remove(sender.getName());
        return Optional.ofNullable(pendingAction).map(PendingAction::getAction);
    }

    public void setPendingAction(final Sender sender, final Runnable action) {
        pendingActions.put(sender.getName(), new PendingAction(action));
    }

    public void setLanguage(final String language) {
        Translator.setLanguage(language);
    }

    public RegionCache getRegionCache() {
        return regionCache;
    }

    public double getLimit() {
        return limit;
    }

    public Version getVersion() {
        return version;
    }

    public ChunkyAPI getApi() {
        return api;
    }

    public Collection<BossBar> getBossBars() {
        return this.bossBars.values();
    }

    public boolean isBossBarEnabled(Player player) {
        return this.bossBarsEnabled.contains(player.getUUID());
    }

    public void setBossBarEnabled(Player player, boolean value) {
        if (value) {
            this.bossBarsEnabled.add(player.getUUID());
        } else {
            this.bossBarsEnabled.remove(player.getUUID());
        }
    }
}
