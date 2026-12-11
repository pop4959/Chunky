package org.popcraft.chunky.command.suggestion;

import org.popcraft.chunky.shape.ShapeType;
import org.spongepowered.api.command.CommandCompletion;
import org.spongepowered.api.command.parameter.CommandContext;
import org.spongepowered.api.command.parameter.managed.ValueCompleter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ShapeSuggestionProvider implements ValueCompleter {
    @Override
    public List<CommandCompletion> complete(final CommandContext context, final String currentInput) {
        final List<CommandCompletion> completions = new ArrayList<>();
        ShapeType.all().forEach(pattern -> {
            if (pattern.contains(currentInput.toLowerCase(Locale.ROOT))) {
                completions.add(CommandCompletion.of(pattern));
            }
        });
        return completions;
    }
}
