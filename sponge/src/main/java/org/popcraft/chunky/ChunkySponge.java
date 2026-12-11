package org.popcraft.chunky;

import com.google.inject.Inject;
import org.apache.logging.log4j.Logger;
import org.popcraft.chunky.command.CommandArguments;
import org.popcraft.chunky.command.CommandLiteral;
import org.popcraft.chunky.command.suggestion.SuggestionProviders;
import org.popcraft.chunky.platform.Sender;
import org.popcraft.chunky.platform.SpongeConfig;
import org.popcraft.chunky.platform.SpongePlayer;
import org.popcraft.chunky.platform.SpongeSender;
import org.popcraft.chunky.platform.SpongeServer;
import org.popcraft.chunky.util.Input;
import org.popcraft.chunky.util.TranslationKey;
import org.spongepowered.api.Game;
import org.spongepowered.api.ResourceKey;
import org.spongepowered.api.Server;
import org.spongepowered.api.command.Command;
import org.spongepowered.api.command.CommandResult;
import org.spongepowered.api.command.parameter.CommandContext;
import org.spongepowered.api.command.parameter.Parameter;
import org.spongepowered.api.config.ConfigDir;
import org.spongepowered.api.entity.living.player.server.ServerPlayer;
import org.spongepowered.api.event.Listener;
import org.spongepowered.api.event.lifecycle.ConstructPluginEvent;
import org.spongepowered.api.event.lifecycle.LoadedGameEvent;
import org.spongepowered.api.event.lifecycle.RegisterCommandEvent;
import org.spongepowered.api.event.lifecycle.StartedEngineEvent;
import org.spongepowered.api.event.lifecycle.StoppingEngineEvent;
import org.spongepowered.api.world.server.ServerWorld;
import org.spongepowered.plugin.PluginContainer;
import org.spongepowered.plugin.builtin.jvm.Plugin;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

import static org.popcraft.chunky.util.Translator.translate;

@Plugin("chunky")
public class ChunkySponge {
    private Chunky chunky;
    private PluginContainer container;
    private Logger logger;
    @Inject
    private Game game;
    @Inject
    @ConfigDir(sharedRoot = false)
    private Path configPath;

    @Listener
    public void onConstructPlugin(final ConstructPluginEvent event) {
        this.container = event.plugin();
        this.logger = event.plugin().logger();
    }

    @Listener
    public void onLoadedGame(final LoadedGameEvent event) {
        this.chunky = new Chunky(new SpongeServer(this), new SpongeConfig(this));
        if (chunky.getConfig().getContinueOnRestart()) {
            chunky.getCommands().get(CommandLiteral.CONTINUE).execute(chunky.getServer().getConsole(), CommandArguments.empty());
        }
    }

    @Listener
    public void onServerStarted(final StartedEngineEvent<Server> event) {
        disablePauseWhenEmptySeconds();
    }

    @Listener
    public void onServerStopping(final StoppingEngineEvent<Server> event) {
        if (chunky != null) {
            chunky.disable();
        }
    }

    @Listener
    public void onRegisterCommand(final RegisterCommandEvent<Command.Parameterized> event) {
        final Command.Parameterized cancelCommand = Command.builder()
                .permission("chunky.command.cancel")
                .addParameters(Parameter.world().key(CommandLiteral.WORLD).terminal().build())
                .terminal(true)
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    ctx.one(Parameter.key(CommandLiteral.WORLD, ServerWorld.class)).map(ServerWorld::key).map(ResourceKey::asString).ifPresent(args::add);
                    executeSpongeCommand(ctx, CommandLiteral.CANCEL, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized centerCommand = Command.builder()
                .permission("chunky.command.center")
                .addParameters(
                        Parameter.string().key(CommandLiteral.X).terminal().build(),
                        Parameter.string().key(CommandLiteral.Z).terminal().build()
                )
                .terminal(true)
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    ctx.one(Parameter.key(CommandLiteral.X, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.Z, String.class)).ifPresent(args::add);
                    executeSpongeCommand(ctx, CommandLiteral.CENTER, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized confirmCommand = Command.builder()
                .permission("chunky.command.confirm")
                .executor(ctx -> {
                    executeSpongeCommand(ctx, CommandLiteral.CONFIRM, List.of());
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized continueCommand = Command.builder()
                .permission("chunky.command.continue")
                .addParameters(Parameter.world().key(CommandLiteral.WORLD).terminal().build())
                .terminal(true)
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    ctx.one(Parameter.key(CommandLiteral.WORLD, ServerWorld.class)).map(ServerWorld::key).map(ResourceKey::asString).ifPresent(args::add);
                    executeSpongeCommand(ctx, CommandLiteral.CONTINUE, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized cornersCommand = Command.builder()
                .permission("chunky.command.corners")
                .addParameters(
                        Parameter.string().key(CommandLiteral.X1).build(),
                        Parameter.string().key(CommandLiteral.Z1).build(),
                        Parameter.string().key(CommandLiteral.X2).build(),
                        Parameter.string().key(CommandLiteral.Z2).build()
                )
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    args.add(ctx.requireOne(Parameter.key(CommandLiteral.X1, String.class)));
                    args.add(ctx.requireOne(Parameter.key(CommandLiteral.Z1, String.class)));
                    args.add(ctx.requireOne(Parameter.key(CommandLiteral.X2, String.class)));
                    args.add(ctx.requireOne(Parameter.key(CommandLiteral.Z2, String.class)));
                    executeSpongeCommand(ctx, CommandLiteral.CORNERS, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized debugErrorsCommand = Command.builder()
                .executor(ctx -> {
                    executeSpongeCommand(ctx, CommandLiteral.DEBUG, List.of(CommandLiteral.ERRORS));
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized debugMapCommand = Command.builder()
                .executor(ctx -> {
                    executeSpongeCommand(ctx, CommandLiteral.DEBUG, List.of(CommandLiteral.MAP));
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized debugCommand = Command.builder()
                .permission("chunky.command.debug")
                .addChild(debugErrorsCommand, CommandLiteral.ERRORS)
                .addChild(debugMapCommand, CommandLiteral.MAP)
                .executor(ctx -> {
                    executeSpongeCommand(ctx, CommandLiteral.DEBUG, List.of());
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized helpCommand = Command.builder()
                .permission("chunky.command.help")
                .addParameters(Parameter.integerNumber().key(CommandLiteral.PAGE).terminal().build())
                .terminal(true)
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    ctx.one(Parameter.key(CommandLiteral.PAGE, Integer.class)).map(String::valueOf).ifPresent(args::add);
                    executeSpongeCommand(ctx, CommandLiteral.HELP, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized limitCommand = Command.builder()
                .permission("chunky.command.limit")
                .addParameters(Parameter.integerNumber().key(CommandLiteral.RATE).build())
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    args.add(String.valueOf(ctx.requireOne(Parameter.key(CommandLiteral.RATE, Integer.class))));
                    executeSpongeCommand(ctx, CommandLiteral.LIMIT, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized patternCommand = Command.builder()
                .permission("chunky.command.pattern")
                .addParameters(
                        Parameter.string().key(CommandLiteral.PATTERN).completer(SuggestionProviders.PATTERNS).terminal().build(),
                        Parameter.string().key(CommandLiteral.VALUE).terminal().build()
                )
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    args.add(ctx.requireOne(Parameter.key(CommandLiteral.PATTERN, String.class)));
                    ctx.one(Parameter.key(CommandLiteral.VALUE, String.class)).ifPresent(args::add);
                    executeSpongeCommand(ctx, CommandLiteral.PATTERN, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized pauseCommand = Command.builder()
                .permission("chunky.command.pause")
                .addParameters(Parameter.world().key(CommandLiteral.WORLD).terminal().build())
                .terminal(true)
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    ctx.one(Parameter.key(CommandLiteral.WORLD, ServerWorld.class)).map(ServerWorld::key).map(ResourceKey::asString).ifPresent(args::add);
                    executeSpongeCommand(ctx, CommandLiteral.PAUSE, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized progressCommand = Command.builder()
                .permission("chunky.command.progress")
                .executor(ctx -> {
                    executeSpongeCommand(ctx, CommandLiteral.PROGRESS, List.of());
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized quietCommand = Command.builder()
                .permission("chunky.command.quiet")
                .addParameters(Parameter.integerNumber().key(CommandLiteral.INTERVAL).build())
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    args.add(String.valueOf(ctx.requireOne(Parameter.key(CommandLiteral.INTERVAL, Integer.class))));
                    executeSpongeCommand(ctx, CommandLiteral.QUIET, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized radiusCommand = Command.builder()
                .permission("chunky.command.radius")
                .addParameters(
                        Parameter.string().key(CommandLiteral.RADIUS_X).terminal().build(),
                        Parameter.string().key(CommandLiteral.RADIUS_Z).terminal().build()
                )
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    args.add(ctx.requireOne(Parameter.key(CommandLiteral.RADIUS_X, String.class)));
                    ctx.one(Parameter.key(CommandLiteral.RADIUS_Z, String.class)).ifPresent(args::add);
                    executeSpongeCommand(ctx, CommandLiteral.RADIUS, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized reloadCommand = Command.builder()
                .permission("chunky.command.reload")
                .addParameters(Parameter.string().key(CommandLiteral.TYPE).terminal().build())
                .terminal(true)
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    ctx.one(Parameter.key(CommandLiteral.TYPE, String.class)).ifPresent(args::add);
                    executeSpongeCommand(ctx, CommandLiteral.RELOAD, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized selectionCommand = Command.builder()
                .permission("chunky.command.selection")
                .executor(ctx -> {
                    executeSpongeCommand(ctx, CommandLiteral.SELECTION, List.of());
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized shapeCommand = Command.builder()
                .permission("chunky.command.shape")
                .addParameters(Parameter.string().key(CommandLiteral.SHAPE).completer(SuggestionProviders.SHAPES).build())
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    args.add(ctx.requireOne(Parameter.key(CommandLiteral.SHAPE, String.class)));
                    executeSpongeCommand(ctx, CommandLiteral.SHAPE, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized silentCommand = Command.builder()
                .permission("chunky.command.silent")
                .executor(ctx -> {
                    executeSpongeCommand(ctx, CommandLiteral.SILENT, List.of());
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized spawnCommand = Command.builder()
                .permission("chunky.command.spawn")
                .executor(ctx -> {
                    executeSpongeCommand(ctx, CommandLiteral.SPAWN, List.of());
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized startAllCommand = Command.builder()
                .permission("chunky.command.start")
                .addParameters(
                        Parameter.string().key(CommandLiteral.SHAPE).terminal().completer(SuggestionProviders.SHAPES).build(),
                        Parameter.string().key(CommandLiteral.X).terminal().build(),
                        Parameter.string().key(CommandLiteral.Z).terminal().build(),
                        Parameter.string().key(CommandLiteral.RADIUS_X).terminal().build(),
                        Parameter.string().key(CommandLiteral.RADIUS_Z).terminal().build()
                )
                .terminal(true)
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    args.add("*");
                    ctx.one(Parameter.key(CommandLiteral.SHAPE, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.X, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.Z, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.RADIUS_X, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.RADIUS_Z, String.class)).ifPresent(args::add);
                    executeSpongeCommand(ctx, CommandLiteral.START, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized startCommand = Command.builder()
                .permission("chunky.command.start")
                .addParameters(
                        Parameter.world().key(CommandLiteral.WORLD).terminal().build(),
                        Parameter.string().key(CommandLiteral.SHAPE).terminal().completer(SuggestionProviders.SHAPES).build(),
                        Parameter.string().key(CommandLiteral.X).terminal().build(),
                        Parameter.string().key(CommandLiteral.Z).terminal().build(),
                        Parameter.string().key(CommandLiteral.RADIUS_X).terminal().build(),
                        Parameter.string().key(CommandLiteral.RADIUS_Z).terminal().build()
                )
                .terminal(true)
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    ctx.one(Parameter.key(CommandLiteral.WORLD, ServerWorld.class)).map(ServerWorld::key).map(ResourceKey::asString).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.SHAPE, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.X, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.Z, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.RADIUS_X, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.RADIUS_Z, String.class)).ifPresent(args::add);
                    executeSpongeCommand(ctx, CommandLiteral.START, args);
                    return CommandResult.success();
                })
                .addChild(startAllCommand, "*")
                .build();
        final Command.Parameterized trimCommand = Command.builder()
                .permission("chunky.command.trim")
                .addParameters(
                        Parameter.world().key(CommandLiteral.WORLD).terminal().build(),
                        Parameter.string().key(CommandLiteral.SHAPE).terminal().completer(SuggestionProviders.SHAPES).build(),
                        Parameter.string().key(CommandLiteral.X).terminal().build(),
                        Parameter.string().key(CommandLiteral.Z).terminal().build(),
                        Parameter.string().key(CommandLiteral.RADIUS_X).terminal().build(),
                        Parameter.string().key(CommandLiteral.RADIUS_Z).terminal().build(),
                        Parameter.string().key(CommandLiteral.TRIM_MODE).terminal().build(),
                        Parameter.remainingJoinedStrings().key(CommandLiteral.FILTERS).terminal().build()
                )
                .terminal(true)
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    ctx.one(Parameter.key(CommandLiteral.WORLD, ServerWorld.class)).map(ServerWorld::key).map(ResourceKey::asString).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.SHAPE, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.X, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.Z, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.RADIUS_X, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.RADIUS_Z, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.TRIM_MODE, String.class)).ifPresent(args::add);
                    ctx.one(Parameter.key(CommandLiteral.FILTERS, String.class)).map(filters -> filters.split(" ")).map(List::of).ifPresent(args::addAll);
                    executeSpongeCommand(ctx, CommandLiteral.TRIM, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized worldborderCommand = Command.builder()
                .permission("chunky.command.worldborder")
                .addParameters(Parameter.world().key(CommandLiteral.WORLD).terminal().build())
                .terminal(true)
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    ctx.one(Parameter.key(CommandLiteral.WORLD, ServerWorld.class)).map(ServerWorld::key).map(ResourceKey::asString).ifPresent(args::add);
                    executeSpongeCommand(ctx, CommandLiteral.WORLDBORDER, args);
                    return CommandResult.success();
                })
                .build();
        final Command.Parameterized worldCommand = Command.builder()
                .permission("chunky.command.world")
                .addParameters(Parameter.world().key(CommandLiteral.WORLD).build())
                .executor(ctx -> {
                    final List<String> args = new ArrayList<>();
                    ctx.one(Parameter.key(CommandLiteral.WORLD, ServerWorld.class)).map(ServerWorld::key).map(ResourceKey::asString).ifPresent(args::add);
                    executeSpongeCommand(ctx, CommandLiteral.WORLD, args);
                    return CommandResult.success();
                })
                .build();
        event.register(this.container, Command.builder()
                .permission("chunky.command.base")
                .addChild(cancelCommand, CommandLiteral.CANCEL)
                .addChild(centerCommand, CommandLiteral.CENTER)
                .addChild(confirmCommand, CommandLiteral.CONFIRM)
                .addChild(continueCommand, CommandLiteral.CONTINUE)
                .addChild(cornersCommand, CommandLiteral.CORNERS)
                .addChild(debugCommand, CommandLiteral.DEBUG)
                .addChild(helpCommand, CommandLiteral.HELP)
                .addChild(limitCommand, CommandLiteral.LIMIT)
                .addChild(patternCommand, CommandLiteral.PATTERN)
                .addChild(pauseCommand, CommandLiteral.PAUSE)
                .addChild(progressCommand, CommandLiteral.PROGRESS)
                .addChild(quietCommand, CommandLiteral.QUIET)
                .addChild(radiusCommand, CommandLiteral.RADIUS)
                .addChild(reloadCommand, CommandLiteral.RELOAD)
                .addChild(selectionCommand, CommandLiteral.SELECTION)
                .addChild(shapeCommand, CommandLiteral.SHAPE)
                .addChild(silentCommand, CommandLiteral.SILENT)
                .addChild(spawnCommand, CommandLiteral.SPAWN)
                .addChild(startCommand, CommandLiteral.START)
                .addChild(trimCommand, CommandLiteral.TRIM)
                .addChild(worldborderCommand, CommandLiteral.WORLDBORDER)
                .addChild(worldCommand, CommandLiteral.WORLD)
                .executor(ctx -> {
                    executeSpongeCommand(ctx, CommandLiteral.HELP, List.of());
                    return CommandResult.success();
                })
                .build(), CommandLiteral.CHUNKY);
    }

    private void executeSpongeCommand(final CommandContext ctx, final String command, final List<String> args) {
        final Sender sender = ctx.subject() instanceof final ServerPlayer player ? new SpongePlayer(player) : new SpongeSender(ctx.subject());
        chunky.getCommands().get(command).execute(sender, CommandArguments.of(args));
    }

    private void disablePauseWhenEmptySeconds() {
        final File serverPropertiesFile = Path.of(".").resolve("server.properties").toFile();
        final Properties serverProperties = new Properties();
        try (final FileInputStream serverPropertiesFileInputStream = new FileInputStream(serverPropertiesFile)) {
            serverProperties.load(serverPropertiesFileInputStream);
            final Optional<Integer> pauseWhenEmptySeconds = Input.tryInteger(serverProperties.getProperty("pause-when-empty-seconds"));
            if (pauseWhenEmptySeconds.isPresent() && pauseWhenEmptySeconds.get() > 0) {
                serverProperties.setProperty("pause-when-empty-seconds", "0");
                try (final FileOutputStream serverPropertiesFileOutputStream = new FileOutputStream(serverPropertiesFile)) {
                    serverProperties.store(serverPropertiesFileOutputStream, "Minecraft server properties");
                    logger.warn(translate(TranslationKey.ERROR_PAUSE_WHEN_EMPTY_SECONDS));
                } catch (final IOException e) {
                    e.printStackTrace();
                }
            }
        } catch (final IOException e) {
            e.printStackTrace();
        }
    }

    public Chunky getChunky() {
        return chunky;
    }

    public PluginContainer getContainer() {
        return container;
    }

    public Logger getLogger() {
        return logger;
    }

    public Game getGame() {
        return game;
    }

    public Path getConfigPath() {
        return configPath;
    }
}
