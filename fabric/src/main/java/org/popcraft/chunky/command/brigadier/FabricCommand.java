package org.popcraft.chunky.command.brigadier;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.fabricmc.fabric.api.permission.v1.PermissionEvents;
import net.fabricmc.fabric.api.permission.v1.PermissionNode;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionProviderCheck;
import org.popcraft.chunky.Chunky;
import org.popcraft.chunky.ChunkyFabric;
import org.popcraft.chunky.command.suggestion.CommandSuggestions;
import org.popcraft.chunky.command.suggestion.WorldSuggestions;
import org.popcraft.chunky.platform.FabricPlayer;
import org.popcraft.chunky.platform.FabricSender;
import org.popcraft.chunky.platform.Sender;

import java.util.function.Predicate;

public class FabricCommand extends BrigadierCommand<CommandSourceStack> {
    private static final Identifier COMMAND_PERMISSION = Identifier.fromNamespaceAndPath("chunky", "command");
    private static final Identifier BORDER_AVAILABLE = Identifier.fromNamespaceAndPath("chunky", "border_available");
    private static final Identifier PERMISSION_PHASE = Identifier.fromNamespaceAndPath("chunky", "permissions");
    private final ChunkyFabric plugin;

    public FabricCommand(final ChunkyFabric plugin) {
        this.plugin = plugin;
    }

    @Override
    protected Chunky getChunky() {
        return plugin.getChunky();
    }

    @Override
    protected Sender getSender(final CommandSourceStack source) {
        if (source.getEntity() instanceof final ServerPlayer player) {
            return new FabricPlayer(player);
        }
        return new FabricSender(source);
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
        return commandRequirement().test(source);
    }

    @Override
    protected Predicate<CommandSourceStack> commandRequirement() {
        return PermissionPredicates.require(COMMAND_PERMISSION, PermissionLevel.GAMEMASTERS);
    }

    @Override
    protected Predicate<CommandSourceStack> subCommandRequirement(final String command) {
        return PermissionProviderCheck.ALWAYS_PASS.cast();
    }

    @Override
    protected Predicate<CommandSourceStack> borderRequirement() {
        return PermissionPredicates.require(BORDER_AVAILABLE, true);
    }

    public void registerPermissions() {
        PermissionEvents.ON_REQUEST.addPhaseOrdering(PERMISSION_PHASE, Event.DEFAULT_PHASE);
        PermissionEvents.ON_REQUEST.register(PERMISSION_PHASE, this::handlePermissionRequest);
    }

    private <T> T handlePermissionRequest(final PermissionContext context, final PermissionNode<T> permission) {
        if (permission.codec() != Codec.BOOL) {
            return null;
        }
        final Identifier key = permission.key();
        if (COMMAND_PERMISSION.equals(key)) {
            return isSingleplayerOwner(context) ? permission.cast(true) : null;
        }
        if (BORDER_AVAILABLE.equals(key)) {
            return permission.cast(isBorderAvailable());
        }
        return null;
    }

    private boolean isSingleplayerOwner(final PermissionContext context) {
        final MinecraftServer server = context.get(PermissionContext.SERVER);
        final ServerPlayer player = context.get(PermissionContext.ENTITY) instanceof final ServerPlayer serverPlayer ? serverPlayer : null;
        return server != null && server.isSingleplayer() && (player == null || server.isSingleplayerOwner(player.nameAndId()));
    }
}
