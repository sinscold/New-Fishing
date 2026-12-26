package com.sinscold.newfishing.entity;

import java.util.EnumSet;

import javax.annotation.Nullable;

import com.sinscold.newfishing.registry.ModTags;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * Зомби (все, кроме кадавра) боятся жуков-убийц, которые охотятся на их плоть. Череп скелета-иссушителя похож на панцирь
 * жука-убийцы, поэтому так же пугают блок черепа, игрок в черепе, скелет-иссушитель и иссушитель.
 */
public class ZombieFearGoal extends Goal {
    private static final double RANGE = 8.0;
    private static final int RANGE_UP = 4;
    private static final int CHECK_INTERVAL = 10;

    private final PathfinderMob mob;
    private int cooldown;
    @Nullable
    private Path path;

    public ZombieFearGoal(PathfinderMob mob) {
        this.mob = mob;
        this.cooldown = mob.getRandom().nextInt(CHECK_INTERVAL);
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    /** Кого зомби боятся: на таких они и не нападают (см. ZombieFearEvents). */
    public static boolean isScary(LivingEntity entity) {
        if (entity instanceof Player player) {
            return !player.isCreative() && !player.isSpectator() && player.getItemBySlot(EquipmentSlot.HEAD).is(Items.WITHER_SKELETON_SKULL);
        }
        return entity instanceof Beetle beetle && beetle.isKiller() || entity instanceof WitherSkeleton || entity instanceof WitherBoss;
    }

    @Override
    public boolean canUse() {
        if (--this.cooldown > 0) return false;
        this.cooldown = this.adjustedTickDelay(CHECK_INTERVAL);
        Vec3 danger = this.findDanger();
        if (danger == null) return false;
        Vec3 away = DefaultRandomPos.getPosAway(this.mob, 16, 7, danger);
        if (away == null || away.distanceToSqr(danger) < this.mob.distanceToSqr(danger)) return false;
        this.path = this.mob.getNavigation().createPath(away.x, away.y, away.z, 0);
        return this.path != null;
    }

    @Override
    public boolean canContinueToUse() {
        return !this.mob.getNavigation().isDone();
    }

    @Override
    public void start() {
        if (this.mob.getTarget() != null && isScary(this.mob.getTarget())) this.mob.setTarget(null);
        this.mob.getNavigation().moveTo(this.path, 1.25);
    }

    @Override
    public void stop() {
        this.path = null;
        this.cooldown = 0; // опасность могла остаться рядом: проверить сразу
    }

    @Nullable
    private Vec3 findDanger() {
        LivingEntity nearest = null;
        for (LivingEntity entity : this.mob.level().getEntitiesOfClass(LivingEntity.class, this.mob.getBoundingBox().inflate(RANGE, RANGE_UP, RANGE),
                e -> e != this.mob && e.isAlive() && isScary(e))) {
            if (nearest == null || this.mob.distanceToSqr(entity) < this.mob.distanceToSqr(nearest)) nearest = entity;
        }
        if (nearest != null) return nearest.position();
        BlockPos skull = findSkull(this.mob.level(), this.mob.blockPosition());
        return skull == null ? null : Vec3.atBottomCenterOf(skull);
    }

    /** Ближайший череп. Секции чанка, в палитре которых черепов нет, пропускаются целиком, поэтому обычно не проверяется ни одного блока. */
    @Nullable
    private static BlockPos findSkull(Level level, BlockPos center) {
        int range = (int) RANGE;
        BlockPos min = center.offset(-range, -RANGE_UP, -range);
        BlockPos max = center.offset(range, RANGE_UP, range);
        BlockPos nearest = null;
        for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
            for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (int cy = Math.max(min.getY() >> 4, level.getMinSection()); cy <= Math.min(max.getY() >> 4, level.getMaxSection() - 1); cy++) {
                    LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(cy));
                    if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(ModTags.ZOMBIE_FEAR))) continue;
                    BlockPos from = SectionPos.of(cx, cy, cz).origin();
                    for (BlockPos pos : BlockPos.betweenClosed(
                            Math.max(min.getX(), from.getX()), Math.max(min.getY(), from.getY()), Math.max(min.getZ(), from.getZ()),
                            Math.min(max.getX(), from.getX() + 15), Math.min(max.getY(), from.getY() + 15), Math.min(max.getZ(), from.getZ() + 15))) {
                        if ((nearest == null || pos.distSqr(center) < nearest.distSqr(center)) && chunk.getBlockState(pos).is(ModTags.ZOMBIE_FEAR)) nearest = pos.immutable();
                    }
                }
            }
        }
        return nearest;
    }
}
