package org.popcraft.chunky.command.brigadier;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.world.entity.Entity;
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
    protected ArgumentType<?> integerArgumentType() {
        return IntegerArgument.integer();
    }

    @Override
    protected ArgumentType<?> wordArgumentType() {
        return StringArgument.word();
    }

    @Override
    protected ArgumentType<?> stringArgumentType() {
        return StringArgument.string();
    }

    @Override
    protected ArgumentType<?> greedyStringArgumentType() {
        return StringArgument.greedyString();
    }

    @Override
    protected SuggestionProvider<CommandSourceStack> commandSuggestions() {
        return SuggestionProviders.serverOnly((server, context, builder) -> CommandSuggestions.suggest(getChunky(), context, builder));
    }

    @Override
    protected SuggestionProvider<CommandSourceStack> worldSuggestions() {
        return SuggestionProviders.serverOnly((server, context, builder) -> WorldSuggestions.suggest(getChunky(), builder));
    }

    @Override
    protected boolean hasPermission(final CommandSourceStack source) {
        final MinecraftServer server = source.getServer();
        final ServerPlayer player = source.getPlayer();
        if (server != null && server.isSingleplayer() && (player == null || server.isSingleplayerOwner(player.nameAndId()))) {
            return true;
        }
        return new FabricSender(source).hasPermission("chunky.command", true);
    }

    @Override
    protected Predicate<CommandSourceStack> requirement() {
        return PermissionPredicates.custom(context -> {
            final MinecraftServer server = context.get(PermissionContext.SERVER);
            final Entity entity = context.get(PermissionContext.ENTITY);
            if (server != null && server.isSingleplayer() && (!(entity instanceof final ServerPlayer player) || server.isSingleplayerOwner(player.nameAndId()))) {
                return true;
            }
            return context.checkPermission(COMMAND_PERMISSION, PermissionLevel.GAMEMASTERS);
        }, false);
    }

    @Override
    protected Predicate<CommandSourceStack> commandRequirement(final String command) {
        return PermissionProviderCheck.ALWAYS_PASS.cast();
    }

    @Override
    protected Predicate<CommandSourceStack> borderRequirement() {
        return PermissionPredicates.custom(context -> isBorderAvailable(), false);
    }
}
