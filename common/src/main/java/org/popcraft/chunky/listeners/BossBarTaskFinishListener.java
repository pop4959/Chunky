package org.popcraft.chunky.listeners;

import org.popcraft.chunky.GenerationTask;
import org.popcraft.chunky.event.task.GenerationTaskFinishEvent;
import org.popcraft.chunky.platform.BossBar;
import org.popcraft.chunky.platform.World;

import java.util.Map;
import java.util.function.Consumer;

public class BossBarTaskFinishListener implements Consumer<GenerationTaskFinishEvent> {
    private final Map<String, BossBar> bossBars;

    public BossBarTaskFinishListener(final Map<String, BossBar> bossBars) {
        this.bossBars = bossBars;
    }

    @Override
    public void accept(final GenerationTaskFinishEvent event) {
        final GenerationTask task = event.generationTask();
        final World world = task.getSelection().world();
        final String worldKey = world.getKey();

        final BossBar bossBar = this.bossBars.remove(worldKey);
        if (bossBar != null) {
            bossBar.removeAllPlayers();
        }
    }
}
