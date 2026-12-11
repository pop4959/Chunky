package org.popcraft.chunky.mixin;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.server.level.ServerPlayer;
import org.popcraft.chunky.command.brigadier.PermissionRequirement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParseContext.class)
public interface ParseContextMixin {
    @Inject(method = "of(Lnet/minecraft/commands/CommandSourceStack;)Lnet/minecraft/commands/ParseContext;", at = @At("RETURN"))
    private static void of(final CommandSourceStack source, final CallbackInfoReturnable<ParseContext> cir) {
        PermissionRequirement.registerParseContext(cir.getReturnValue(), source);
    }

    @Inject(method = "of(Lnet/minecraft/server/level/ServerPlayer;)Lnet/minecraft/commands/ParseContext;", at = @At("RETURN"))
    private static void of(final ServerPlayer player, final CallbackInfoReturnable<ParseContext> cir) {
        PermissionRequirement.registerParseContext(cir.getReturnValue(), player.createCommandSourceStack());
    }
}
