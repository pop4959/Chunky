package org.popcraft.chunky.command.brigadier;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import org.popcraft.chunky.Chunky;
import org.popcraft.chunky.command.ChunkyCommand;
import org.popcraft.chunky.command.CommandArguments;
import org.popcraft.chunky.command.CommandLiteral;
import org.popcraft.chunky.command.suggestion.CommandSuggestions;
import org.popcraft.chunky.command.suggestion.WorldSuggestions;
import org.popcraft.chunky.platform.Sender;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Predicate;

public abstract class BrigadierCommand<S> {
    protected abstract Chunky getChunky();

    protected abstract Sender getSender(S source);

    protected abstract ArgumentType<?> worldArgumentType();

    protected ArgumentType<?> greedyWorldArgumentType() {
        return worldArgumentType();
    }

    protected ArgumentType<?> integerArgumentType() {
        return IntegerArgumentType.integer();
    }

    protected ArgumentType<?> wordArgumentType() {
        return StringArgumentType.word();
    }

    protected ArgumentType<?> stringArgumentType() {
        return StringArgumentType.string();
    }

    protected ArgumentType<?> greedyStringArgumentType() {
        return StringArgumentType.greedyString();
    }

    protected SuggestionProvider<S> commandSuggestions() {
        return (context, builder) -> CommandSuggestions.suggest(getChunky(), context, builder);
    }

    protected SuggestionProvider<S> worldSuggestions() {
        return (context, builder) -> WorldSuggestions.suggest(getChunky(), builder);
    }

    protected abstract boolean hasPermission(S source);

    protected boolean hasPermission(final S source, final String command) {
        return true;
    }

    protected Predicate<S> requirement() {
        return this::hasPermission;
    }

    protected Predicate<S> commandRequirement(final String command) {
        return source -> hasPermission(source, command);
    }

    protected Predicate<S> borderRequirement() {
        return source -> isBorderAvailable() && hasPermission(source, CommandLiteral.BORDER);
    }

    public LiteralArgumentBuilder<S> build() {
        final SuggestionProvider<S> suggestions = commandSuggestions();
        final SuggestionProvider<S> worldSuggestions = worldSuggestions();
        final LiteralArgumentBuilder<S> command = literal(CommandLiteral.CHUNKY)
                .requires(requirement())
                .executes(this::execute);
        registerCommand(command, CommandLiteral.CANCEL,
                greedyWorld(worldSuggestions));
        registerCommand(command, CommandLiteral.CENTER,
                argument(CommandLiteral.X, wordArgumentType()),
                argument(CommandLiteral.Z, wordArgumentType()));
        registerCommand(command, CommandLiteral.CONFIRM);
        registerCommand(command, CommandLiteral.CONTINUE,
                greedyWorld(worldSuggestions));
        registerCommand(command, CommandLiteral.CORNERS,
                argument(CommandLiteral.X1, wordArgumentType()),
                argument(CommandLiteral.Z1, wordArgumentType()),
                argument(CommandLiteral.X2, wordArgumentType()),
                argument(CommandLiteral.Z2, wordArgumentType()));
        registerCommand(command, CommandLiteral.DEBUG,
                literal(CommandLiteral.MAP));
        registerCommand(command, CommandLiteral.HELP,
                argument(CommandLiteral.PAGE, integerArgumentType()));
        registerCommand(command, CommandLiteral.LIMIT,
                argument(CommandLiteral.RATE, integerArgumentType()));
        registerCommand(command, CommandLiteral.PATTERN,
                suggestedArgument(CommandLiteral.PATTERN, stringArgumentType(), suggestions),
                argument(CommandLiteral.VALUE, stringArgumentType()));
        registerCommand(command, CommandLiteral.PAUSE,
                greedyWorld(worldSuggestions));
        registerCommand(command, CommandLiteral.PROGRESS);
        registerCommand(command, CommandLiteral.QUIET,
                argument(CommandLiteral.INTERVAL, integerArgumentType()));
        registerCommand(command, CommandLiteral.RADIUS,
                argument(CommandLiteral.RADIUS, wordArgumentType()),
                argument(CommandLiteral.RADIUS_Z, wordArgumentType()));
        registerCommand(command, CommandLiteral.RELOAD,
                suggestedArgument(CommandLiteral.TYPE, wordArgumentType(), suggestions));
        registerCommand(command, CommandLiteral.SELECTION);
        registerCommand(command, CommandLiteral.SHAPE,
                suggestedArgument(CommandLiteral.SHAPE, stringArgumentType(), suggestions));
        registerCommand(command, CommandLiteral.SILENT);
        registerCommand(command, CommandLiteral.SPAWN);
        registerCommand(command, CommandLiteral.START,
                world(worldSuggestions),
                suggestedArgument(CommandLiteral.SHAPE, stringArgumentType(), suggestions),
                argument(CommandLiteral.CENTER_X, wordArgumentType()),
                argument(CommandLiteral.CENTER_Z, wordArgumentType()),
                argument(CommandLiteral.RADIUS_X, wordArgumentType()),
                argument(CommandLiteral.RADIUS_Z, wordArgumentType()));
        registerCommand(command, CommandLiteral.TRIM,
                world(worldSuggestions),
                suggestedArgument(CommandLiteral.SHAPE, stringArgumentType(), suggestions),
                argument(CommandLiteral.CENTER_X, wordArgumentType()),
                argument(CommandLiteral.CENTER_Z, wordArgumentType()),
                argument(CommandLiteral.RADIUS_X, wordArgumentType()),
                argument(CommandLiteral.RADIUS_Z, wordArgumentType()),
                suggestedArgument(CommandLiteral.TRIM_MODE, stringArgumentType(), suggestions),
                suggestedArgument(CommandLiteral.FILTERS, greedyStringArgumentType(), suggestions));
        registerCommand(command, CommandLiteral.WORLDBORDER,
                world(worldSuggestions));
        registerCommand(command, CommandLiteral.WORLD,
                greedyWorld(worldSuggestions));
        final LiteralArgumentBuilder<S> borderCommand = literal(CommandLiteral.BORDER)
                .requires(borderRequirement());
        registerArguments(borderCommand, literal(CommandLiteral.ADD),
                world(worldSuggestions),
                suggestedArgument(CommandLiteral.SHAPE, stringArgumentType(), suggestions),
                argument(CommandLiteral.CENTER_X, wordArgumentType()),
                argument(CommandLiteral.CENTER_Z, wordArgumentType()),
                argument(CommandLiteral.RADIUS_X, wordArgumentType()),
                argument(CommandLiteral.RADIUS_Z, wordArgumentType()));
        registerArguments(borderCommand, literal(CommandLiteral.BYPASS),
                suggestedArgument(CommandLiteral.PLAYER, wordArgumentType(), suggestions));
        registerArguments(borderCommand, literal(CommandLiteral.HELP));
        registerArguments(borderCommand, literal(CommandLiteral.LIST));
        registerArguments(borderCommand, literal(CommandLiteral.LOAD),
                world(worldSuggestions));
        registerArguments(borderCommand, literal(CommandLiteral.REMOVE),
                world(worldSuggestions));
        registerArguments(borderCommand, literal(CommandLiteral.WRAP),
                suggestedArgument(CommandLiteral.WRAP, wordArgumentType(), suggestions));
        registerArguments(command, borderCommand);
        return command;
    }

    private int execute(final CommandContext<S> context) {
        final Map<String, ChunkyCommand> commands = getChunky().getCommands();
        final String input = context.getInput().substring(context.getLastChild().getNodes().getFirst().getRange().getStart());
        final String[] tokens = input.split(" ");
        final String subCommand = tokens.length > 1 && commands.containsKey(tokens[1]) ? tokens[1] : CommandLiteral.HELP;
        final CommandArguments arguments = tokens.length > 2 ? CommandArguments.of(Arrays.copyOfRange(tokens, 2, tokens.length)) : CommandArguments.empty();
        commands.get(subCommand).execute(getSender(context.getSource()), arguments);
        return Command.SINGLE_SUCCESS;
    }

    protected boolean isBorderAvailable() {
        final Chunky chunky = getChunky();
        return chunky != null && chunky.getCommands().containsKey(CommandLiteral.BORDER);
    }

    private LiteralArgumentBuilder<S> literal(final String name) {
        return LiteralArgumentBuilder.literal(name);
    }

    private <T> RequiredArgumentBuilder<S, T> argument(final String name, final ArgumentType<T> type) {
        return RequiredArgumentBuilder.argument(name, type);
    }

    private <T> RequiredArgumentBuilder<S, T> suggestedArgument(final String name, final ArgumentType<T> type, final SuggestionProvider<S> suggestions) {
        return argument(name, type).suggests(suggestions);
    }

    private RequiredArgumentBuilder<S, ?> world(final SuggestionProvider<S> worldSuggestions) {
        return argument(CommandLiteral.WORLD, worldArgumentType()).suggests(worldSuggestions);
    }

    private RequiredArgumentBuilder<S, ?> greedyWorld(final SuggestionProvider<S> worldSuggestions) {
        return argument(CommandLiteral.WORLD, greedyWorldArgumentType()).suggests(worldSuggestions);
    }

    @SafeVarargs
    private void registerCommand(final LiteralArgumentBuilder<S> command, final String name, final ArgumentBuilder<S, ?>... arguments) {
        registerArguments(command, literal(name).requires(commandRequirement(name)), arguments);
    }

    @SafeVarargs
    private void registerArguments(final LiteralArgumentBuilder<S> command, final LiteralArgumentBuilder<S> literal, final ArgumentBuilder<S, ?>... arguments) {
        for (int i = arguments.length - 1; i > 0; --i) {
            arguments[i - 1].then(arguments[i].executes(this::execute));
        }
        if (arguments.length > 0) {
            literal.then(arguments[0].executes(this::execute));
        }
        command.then(literal.executes(this::execute));
    }
}
