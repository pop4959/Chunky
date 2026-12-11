package org.popcraft.chunky.command.brigadier;

import com.google.common.collect.MapMaker;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.function.Predicate;

public record PermissionRequirement<T>(Predicate<CommandSourceStack> predicate, Predicate<Object> fallback) implements Predicate<T> {
    private static final Map<ParseContext, CommandSourceStack> PARSE_CONTEXT_SOURCES = new MapMaker().weakKeys().makeMap();

    public static void registerParseContext(final ParseContext context, final CommandSourceStack source) {
        PARSE_CONTEXT_SOURCES.put(context, source);
    }

    @Override
    public boolean test(final T context) {
        if (context instanceof final CommandSourceStack source) {
            return predicate.test(source);
        }
        if (context instanceof final ParseContext parseContext && PARSE_CONTEXT_SOURCES.get(parseContext) instanceof final CommandSourceStack source) {
            return predicate.test(source);
        }
        if (context instanceof final SuggestionContext suggestionContext) {
            if (suggestionContext.entity() instanceof final ServerPlayer player) {
                return predicate.test(player.createCommandSourceStack());
            }
            final MinecraftServer server = suggestionContext.server();
            if (suggestionContext.entity() == null && server != null) {
                return predicate.test(server.createCommandSourceStack());
            }
        }
        return fallback.test(context);
    }

    @SuppressWarnings("unchecked")
    public <S> PermissionRequirement<S> cast() {
        return (PermissionRequirement<S>) this;
    }
}
