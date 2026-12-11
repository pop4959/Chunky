package org.popcraft.chunky.mixin;

import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandBox;
import net.minecraft.server.permissions.PermissionSetSupplier;
import org.popcraft.chunky.command.brigadier.PermissionRequirement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

@Mixin(CommandBox.class)
public abstract class CommandBoxMixin {
    @Inject(method = "canNodeRun", at = @At(value = "INVOKE", target = "Ljava/lang/UnsupportedOperationException;<init>(Ljava/lang/String;)V"), cancellable = true)
    private static void canNodeRun(final CommandNode<? extends PermissionSetSupplier> node, final PermissionSetSupplier context, final CallbackInfoReturnable<Boolean> cir) {
        if (node.getRequirement() instanceof final PermissionRequirement<?> requirement) {
            cir.setReturnValue(requirement.<PermissionSetSupplier>cast().test(context));
        }
    }

    @Inject(method = "convertNodePermissionCheck", at = @At(value = "INVOKE", target = "Ljava/lang/UnsupportedOperationException;<init>(Ljava/lang/String;)V"), cancellable = true)
    private static void convertNodePermissionCheck(final Predicate<? extends PermissionSetSupplier> original, final CallbackInfoReturnable<Predicate<PermissionSetSupplier>> cir) {
        if (original instanceof final PermissionRequirement<?> requirement) {
            cir.setReturnValue(requirement.cast());
        }
    }
}
