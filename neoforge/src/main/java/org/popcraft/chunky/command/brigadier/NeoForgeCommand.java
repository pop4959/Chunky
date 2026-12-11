package org.popcraft.chunky.command.brigadier;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionProviderCheck;
import org.popcraft.chunky.Chunky;
import org.popcraft.chunky.ChunkyNeoForge;
import org.popcraft.chunky.command.suggestion.CommandSuggestions;
import org.popcraft.chunky.command.suggestion.WorldSuggestions;
import org.popcraft.chunky.platform.NeoForgePlayer;
import org.popcraft.chunky.platform.NeoForgeSender;
import org.popcraft.chunky.platform.Sender;

import java.util.function.Predicate;

public class NeoForgeCommand extends BrigadierCommand<CommandSourceStack> {
    private final ChunkyNeoForge plugin;

    public NeoForgeCommand(final ChunkyNeoForge plugin) {
        this.plugin = plugin;
    }

    @Override
    protected Chunky getChunky() {
        return plugin.getChunky();
    }

    @Override
    protected Sender getSender(final CommandSourceStack source) {
        if (source.getEntity() instanceof final ServerPlayer player) {
            return new NeoForgePlayer(player);
        }
        return new NeoForgeSender(source);
    }

    @Override
    protected ArgumentType<?> worldArgumentType() {
        return DimensionArgument.dimension();
    }

    @Override
    @SuppressWarnings("unchecked")
    protected <T> ArgumentType<T> argumentType(final ArgumentType<T> type) {
        if (type instanceof final StringArgumentType stringType) {
            return (ArgumentType<T>) switch (stringType.getType()) {
                case SINGLE_WORD -> StringArgument.word();
                case QUOTABLE_PHRASE -> StringArgument.string();
                case GREEDY_PHRASE -> StringArgument.greedyString();
            };
        }
        if (type instanceof final IntegerArgumentType integerType) {
            final int minimum = integerType.getMinimum();
            final int maximum = integerType.getMaximum();
            if (minimum == Integer.MIN_VALUE && maximum == Integer.MAX_VALUE) {
                return (ArgumentType<T>) IntegerArgument.integer();
            }
            return (ArgumentType<T>) IntegerArgument.integer(minimum, maximum);
        }
        return type;
    }

    @Override
    protected SuggestionProvider<CommandSourceStack> commandSuggestions() {
        return SuggestionProviders.serverOnly((ServerOnlyCustomSuggestion) (server, context, builder) -> CommandSuggestions.suggest(getChunky(), context, builder));
    }

    @Override
    protected SuggestionProvider<CommandSourceStack> worldSuggestions() {
        return SuggestionProviders.serverOnly((ServerOnlyCustomSuggestion) (server, context, builder) -> WorldSuggestions.suggest(getChunky(), builder));
    }

    @Override
    protected boolean hasPermission(final CommandSourceStack source) {
        final MinecraftServer server = source.getServer();
        final ServerPlayer player = source.getPlayer();
        //noinspection ConstantValue
        if (server != null && server.isSingleplayer() && (player == null || server.isSingleplayerOwner(player.nameAndId()))) {
            return true;
        }
        return new NeoForgeSender(source).hasPermission("chunky.command");
    }

    @Override
    protected boolean canExecute(final CommandSourceStack source) {
        return hasPermission(source);
    }

    @Override
    protected Predicate<CommandSourceStack> commandRequirement() {
        return new PermissionRequirement<>(this::hasPermission, context -> context instanceof ParseContext);
    }

    @Override
    protected Predicate<CommandSourceStack> subCommandRequirement(final String command) {
        return PermissionProviderCheck.ALWAYS_PASS.cast();
    }

    @Override
    protected Predicate<CommandSourceStack> borderRequirement() {
        return new PermissionRequirement<>(source -> isBorderAvailable(), context -> isBorderAvailable());
    }
}
