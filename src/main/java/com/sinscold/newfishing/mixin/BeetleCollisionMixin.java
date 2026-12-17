package com.sinscold.newfishing.mixin;

import com.sinscold.newfishing.entity.Beetle;
import com.sinscold.newfishing.registry.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Для жуков блоки сложной формы (тег {@code newfishing:beetle_full_blocks}: воронка, котёл, компостер, кафедра, наковальня) — целый куб:
 * жук ползает по ним, как по обычному блоку, а не застревает во впадинах. Остальные существа видят обычную форму.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BeetleCollisionMixin {
    @Inject(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"), cancellable = true)
    private void newfishing$beetleFullBlock(BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        if (context instanceof EntityCollisionContext entityContext && entityContext.getEntity() instanceof Beetle
                && ((BlockBehaviour.BlockStateBase) (Object) this).is(ModTags.BEETLE_FULL_BLOCKS)) {
            cir.setReturnValue(Shapes.block());
        }
    }
}
