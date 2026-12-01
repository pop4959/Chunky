package org.popcraft.chunky.command;

import org.popcraft.chunky.Chunky;
import org.popcraft.chunky.platform.BossBar;
import org.popcraft.chunky.platform.Player;
import org.popcraft.chunky.platform.Sender;
import org.popcraft.chunky.util.TranslationKey;

import java.util.List;

public class BossBarCommand implements ChunkyCommand{
    private final Chunky chunky;

    public BossBarCommand(Chunky chunky) {
        this.chunky = chunky;
    }

    @Override
    public void execute(Sender sender, CommandArguments arguments) {
        if (!(sender instanceof Player player)) {
            sender.sendMessagePrefixed(TranslationKey.COMMAND_PLAYER_ONLY);
            return;
        }

        if (this.chunky.isBossBarEnabled(player)) {
            this.chunky.setBossBarEnabled(player, false);
            for (final BossBar bossBar : this.chunky.getBossBars()) {
                bossBar.removePlayer(player);
            }
            player.sendMessagePrefixed(TranslationKey.FORMAT_BOSS_BAR_DISABLED);
        } else {
            this.chunky.setBossBarEnabled(player, true);
            for (final BossBar bossBar : this.chunky.getBossBars()) {
                bossBar.addPlayer(player);
            }
            player.sendMessagePrefixed(TranslationKey.FORMAT_BOSS_BAR_ENABLED);
        }
    }

    @Override
    public List<String> suggestions(CommandArguments arguments) {
        return List.of();
    }
}
