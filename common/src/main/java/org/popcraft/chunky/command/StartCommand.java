package org.popcraft.chunky.command;

import org.popcraft.chunky.Chunky;
import org.popcraft.chunky.GenerationTask;
import org.popcraft.chunky.Selection;
import org.popcraft.chunky.platform.Sender;
import org.popcraft.chunky.platform.World;
import org.popcraft.chunky.shape.ShapeType;
import org.popcraft.chunky.util.Formatting;
import org.popcraft.chunky.util.Input;
import org.popcraft.chunky.util.TranslationKey;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.popcraft.chunky.util.Translator.translate;

public class StartCommand implements ChunkyCommand {
    private final Chunky chunky;

    public StartCommand(final Chunky chunky) {
        this.chunky = chunky;
    }

    @Override
    public void execute(final Sender sender, final CommandArguments arguments) {
        boolean allWorlds = false;
        if (arguments.size() > 0) {
            final String worldName = arguments.next().orElse("");
            if ("*".equals(worldName)) {
                allWorlds = true;
            } else {
                final Optional<World> world = Input.tryWorld(chunky, worldName);
                if (world.isPresent()) {
                    chunky.getSelection().world(world.get());
                } else {
                    sender.sendMessagePrefixed(TranslationKey.FORMAT_WORLD_NOT_FOUND, worldName, Formatting.worlds(chunky.getServer().getWorlds()));
                    return;
                }
            }
        }
        if (arguments.size() > 1) {
            final String shapeName = arguments.next().orElse("");
            final Optional<String> shape = Input.tryShape(shapeName);
            if (shape.isPresent()) {
                chunky.getSelection().shape(shape.get());
            } else {
                sender.sendMessagePrefixed(TranslationKey.FORMAT_SHAPE_NOT_FOUND, shapeName, String.join(", ", ShapeType.all().stream().sorted().toList()));
                return;
            }
        }
        if (arguments.size() > 2) {
            final Optional<Double> centerX = arguments.next().flatMap(Input::tryDoubleSuffixed).filter(c -> !Input.isPastWorldLimit(c));
            final Optional<Double> centerZ = arguments.next().flatMap(Input::tryDoubleSuffixed).filter(c -> !Input.isPastWorldLimit(c));
            if (centerX.isPresent() && centerZ.isPresent()) {
                chunky.getSelection().center(centerX.get(), centerZ.get());
            } else {
                sender.sendMessage(TranslationKey.HELP_START);
                return;
            }
        }
        if (arguments.size() > 4) {
            final Optional<Double> radiusX = arguments.next().flatMap(Input::tryDoubleSuffixed).filter(r -> r >= 0 && !Input.isPastWorldLimit(r));
            if (radiusX.isPresent()) {
                chunky.getSelection().radius(radiusX.get());
            } else {
                sender.sendMessage(TranslationKey.HELP_START);
                return;
            }
        }
        if (arguments.size() > 5) {
            final Optional<Double> radiusZ = arguments.next().flatMap(Input::tryDoubleSuffixed).filter(r -> r >= 0 && !Input.isPastWorldLimit(r));
            if (radiusZ.isPresent()) {
                chunky.getSelection().radiusZ(radiusZ.get());
            } else {
                sender.sendMessage(TranslationKey.HELP_START);
                return;
            }
        }
        final List<Selection> selections = new ArrayList<>();
        if (allWorlds) {
            final World selectedWorld = chunky.getSelection().build().world();
            for (final World world : chunky.getServer().getWorlds()) {
                selections.add(chunky.getSelection().world(world).build());
            }
            chunky.getSelection().world(selectedWorld);
        } else {
            selections.add(chunky.getSelection().build());
        }
        selections.removeIf(current -> {
            if (chunky.getGenerationTasks().containsKey(current.world().getName())) {
                sender.sendMessagePrefixed(TranslationKey.FORMAT_STARTED_ALREADY, current.world().getName());
                return true;
            }
            return false;
        });
        if (selections.isEmpty()) {
            return;
        }
        if (selections.getFirst().radiusX() > chunky.getLimit()) {
            sender.sendMessagePrefixed(TranslationKey.FORMAT_START_LIMIT, Formatting.number(chunky.getLimit()));
            return;
        }
        final Runnable startAction = () -> selections.forEach(current -> {
            if (chunky.getGenerationTasks().containsKey(current.world().getName())) {
                sender.sendMessagePrefixed(TranslationKey.FORMAT_STARTED_ALREADY, current.world().getName());
                return;
            }
            final GenerationTask generationTask = new GenerationTask(chunky, current);
            if (sender.isPlayer()) {
                generationTask.setOwner(sender.getName());
            }
            chunky.getGenerationTasks().put(current.world().getName(), generationTask);
            chunky.getScheduler().runTask(generationTask);
            sender.sendMessagePrefixed(TranslationKey.FORMAT_START, current.world().getName(), translate("shape_" + current.shape()), Formatting.number(current.centerX()), Formatting.number(current.centerZ()), Formatting.radius(current));
        });
        if (selections.stream().anyMatch(current -> chunky.getTaskLoader().loadTask(current.world()).filter(task -> !task.isCancelled()).isPresent())) {
            chunky.setPendingAction(sender, startAction);
            sender.sendMessagePrefixed(TranslationKey.FORMAT_START_CONFIRM, "/chunky continue", "/chunky confirm");
        } else {
            startAction.run();
        }
    }

    @Override
    public List<String> suggestions(final CommandArguments arguments) {
        if (arguments.size() == 1) {
            final List<String> suggestions = new ArrayList<>();
            chunky.getServer().getWorlds().forEach(world -> suggestions.add(world.getName()));
            suggestions.add("*");
            return suggestions;
        } else if (arguments.size() == 2) {
            return ShapeType.all();
        }
        return List.of();
    }
}
