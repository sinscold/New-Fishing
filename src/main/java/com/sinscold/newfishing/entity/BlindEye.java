package com.sinscold.newfishing.entity;

import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Брошенное слепое око. Вместо ока эндера, указывающего на крепость, оно ведёт к ближайшему древнему городу (в Верхнем мире)
 * или городу Края (в Крае): поднимается на 10 блоков, пролетает 10 блоков в сторону цели и парит; потом (200 тиков) падает
 * предметом или разбивается с шансом 50%. Если цель ближе 20 блоков (око прошло бы половину пути и больше), в других измерениях
 * или если цель не нашлась, око «потеряно»: оно парит на месте и медленно мечется из стороны в сторону.
 * Движением управляет только сервер (позиция приходит клиенту каждый тик), клиент рисует частицы.
 */
public class BlindEye extends Entity implements ItemSupplier {
    public static final int LIFETIME = 200;
    /** Высота подъёма и длина перелёта к цели. */
    public static final double RISE = 10.0;
    public static final double FLIGHT = 10.0;
    private static final int RISE_TICKS = 30;
    private static final int FLY_TICKS = 40;
    private static final float DROP_CHANCE = 0.5F;

    /** Направление перелёта по горизонтали (единичный вектор); нулевой вектор — око потеряно. */
    private static final EntityDataAccessor<Float> DIR_X = SynchedEntityData.defineId(BlindEye.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DIR_Z = SynchedEntityData.defineId(BlindEye.class, EntityDataSerializers.FLOAT);

    private int life;
    private double x0;
    private double y0;
    private double z0;

    public BlindEye(EntityType<? extends BlindEye> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /** Куда лететь: единичный вектор по горизонтали или null, если око потеряно. */
    public void setDirection(double dx, double dz) {
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 1.0E-4) {
            this.setLost();
            return;
        }
        this.getEntityData().set(DIR_X, (float) (dx / length));
        this.getEntityData().set(DIR_Z, (float) (dz / length));
    }

    public void setLost() {
        this.getEntityData().set(DIR_X, 0.0F);
        this.getEntityData().set(DIR_Z, 0.0F);
    }

    public boolean isLost() {
        return this.getEntityData().get(DIR_X) == 0.0F && this.getEntityData().get(DIR_Z) == 0.0F;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DIR_X, 0.0F);
        builder.define(DIR_Z, 0.0F);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public ItemStack getItem() {
        return new ItemStack(ModItems.BLIND_EYE.get());
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 4096.0;
    }

    private static double ease(double u) {
        u = Mth.clamp(u, 0.0, 1.0);
        return u * u * (3.0 - 2.0 * u);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            this.level().addParticle(ParticleTypes.PORTAL, this.getX() + (this.random.nextDouble() - 0.5) * 0.5,
                    this.getY() - 0.2 + this.random.nextDouble() * 0.5, this.getZ() + (this.random.nextDouble() - 0.5) * 0.5,
                    (this.random.nextDouble() - 0.5) * 0.2, -0.1, (this.random.nextDouble() - 0.5) * 0.2);
            return;
        }
        if (this.life == 0) {
            this.x0 = this.getX();
            this.y0 = this.getY();
            this.z0 = this.getZ();
        }
        this.life++;
        double t = this.life;
        double x;
        double y;
        double z;
        if (this.isLost()) {
            // потерянное око: медленно мечется из стороны в сторону, покачиваясь
            x = this.x0 + Math.sin(t * 0.045) * 1.6 + Math.sin(t * 0.11 + 1.0) * 0.35;
            z = this.z0 + Math.sin(t * 0.037 + 2.0) * 1.6 + Math.sin(t * 0.09) * 0.35;
            y = this.y0 + Math.min(t, 20.0) * 0.02 + Math.sin(t * 0.12) * 0.4;
        } else {
            double dx = this.getEntityData().get(DIR_X);
            double dz = this.getEntityData().get(DIR_Z);
            double rise = RISE * ease(t / RISE_TICKS);
            double fly = FLIGHT * ease((t - RISE_TICKS) / FLY_TICKS);
            x = this.x0 + dx * fly;
            z = this.z0 + dz * fly;
            y = this.y0 + rise + Math.sin(t * 0.12) * 0.25;
        }
        this.setPos(x, y, z);
        if (this.life >= LIFETIME) {
            // как у ока эндера: в конце парения звук, затем предмет падает или око разбивается
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENDER_EYE_DEATH, SoundSource.NEUTRAL, 1.0F, 1.0F);
            this.discard();
            if (this.random.nextFloat() < DROP_CHANCE) {
                this.level().addFreshEntity(new ItemEntity(this.level(), this.getX(), this.getY(), this.getZ(), this.getItem()));
            } else {
                this.level().levelEvent(2003, this.blockPosition(), 0);
            }
        }
    }
}
