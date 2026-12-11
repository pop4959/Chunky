package org.popcraft.chunky;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.popcraft.chunky.command.CommandArguments;
import org.popcraft.chunky.command.CommandLiteral;
import org.popcraft.chunky.command.brigadier.NeoForgeCommand;
import org.popcraft.chunky.event.task.GenerationTaskFinishEvent;
import org.popcraft.chunky.event.task.GenerationTaskUpdateEvent;
import org.popcraft.chunky.listeners.bossbar.BossBarTaskFinishListener;
import org.popcraft.chunky.listeners.bossbar.BossBarTaskUpdateListener;
import org.popcraft.chunky.platform.NeoForgeSender;
import org.popcraft.chunky.platform.NeoForgeServer;
import org.popcraft.chunky.platform.impl.GsonConfig;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Mod(ChunkyNeoForge.MOD_ID)
public class ChunkyNeoForge {
    public static final String MOD_ID = "chunky";
    public static final boolean MOONRISE_LOADED = ModList.get().isLoaded("moonrise");
    public static final boolean SYNC_CHUNK_WRITES = Boolean.getBoolean("chunky.syncChunkWrites");
    private Chunky chunky;
    private final Map<Identifier, ServerBossEvent> bossBars = new ConcurrentHashMap<>();

    public ChunkyNeoForge() {
        NeoForge.EVENT_BUS.register(this);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, NeoForgeSender::registerPermissions);
    }

    @SubscribeEvent
    public void onServerStarting(final ServerStartingEvent event) {
        final MinecraftServer server = event.getServer();
        final Path configPath = FMLPaths.CONFIGDIR.get().resolve("chunky/config.json");
        final Path dataDirectory = server.isDedicatedServer() ? configPath.getParent() : server.getWorldPath(LevelResource.ROOT).normalize().resolve("chunky");
        this.chunky = new Chunky(new NeoForgeServer(this, server), new GsonConfig(configPath, dataDirectory));
        if (chunky.getConfig().getContinueOnRestart()) {
            chunky.getCommands().get(CommandLiteral.CONTINUE).execute(chunky.getServer().getConsole(), CommandArguments.empty());
        }
        chunky.getEventBus().subscribe(GenerationTaskUpdateEvent.class, new BossBarTaskUpdateListener(bossBars));
        chunky.getEventBus().subscribe(GenerationTaskFinishEvent.class, new BossBarTaskFinishListener(bossBars));
    }

    @SubscribeEvent
    public void onRegisterCommands(final RegisterCommandsEvent event) {
        final NeoForgeCommand command = new NeoForgeCommand(this);
        event.getDispatcher().register(command.build());
    }

    @SubscribeEvent
    public void onServerStopping(final ServerStoppingEvent event) {
        if (chunky != null) {
            chunky.disable();
        }
    }

    public Chunky getChunky() {
        return chunky;
    }
}
