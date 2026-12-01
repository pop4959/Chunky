package org.popcraft.chunky.listeners;

import org.popcraft.chunky.Chunky;
import org.popcraft.chunky.GenerationTask;
import org.popcraft.chunky.event.task.GenerationTaskUpdateEvent;
import org.popcraft.chunky.platform.BossBar;
import org.popcraft.chunky.platform.Player;
import org.popcraft.chunky.platform.World;

import java.util.Map;
import java.util.function.Consumer;

public class BossBarTaskUpdateListener implements Consumer<GenerationTaskUpdateEvent> {
    private final Map<String, BossBar> bossBars;

    public BossBarTaskUpdateListener(Map<String, BossBar> bossBars) {
        this.bossBars = bossBars;
    }

    @Override
    public void accept(final GenerationTaskUpdateEvent event) {
        final GenerationTask task = event.generationTask();
        final Chunky chunky = task.getChunky();
        final World world = task.getSelection().world();
        final String worldKey = world.getKey();

        final BossBar bossBar = this.bossBars.computeIfAbsent(worldKey, _ -> chunky.getServer().createBossBar(world));
        bossBar.addSinglePlayerPlayer();
        for (final Player player : chunky.getServer().getPlayers()) {
            if (chunky.isBossBarEnabled(player)) {
                bossBar.addPlayer(player);
            } else {
                bossBar.removePlayer(player);
            }
        }

        final GenerationTask.Progress progress = task.getProgress();
        bossBar.setName(String.format("%s | %s%% | %s:%s:%s",
                worldKey,
                String.format("%.2f", progress.getPercentComplete()),
                String.format("%01d", progress.getHours()),
                String.format("%02d", progress.getMinutes()),
                String.format("%02d", progress.getSeconds())));
        bossBar.setProgress(progress.getPercentComplete() / 100f);
        if (progress.isComplete()) {
            bossBar.removeAllPlayers();
            this.bossBars.remove(worldKey);
        }
    }
}
