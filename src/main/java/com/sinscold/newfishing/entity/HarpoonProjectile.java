package com.sinscold.newfishing.entity;

import javax.annotation.Nullable;

import org.joml.Vector3f;

import com.sinscold.newfishing.registry.ModEntities;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Снаряд гарпуна. Летит (вода его не тормозит), цепляется за живую цель и сидит в ней, пока цель жива и не сорвалась,
 * потом возвращается к стрелку, как трезубец с «Верностью». Пока стрелок держит ПКМ, цель тянет к нему.
 * Цель срывается, если достаточно долго сопротивляется: прыгает и убегает от стрелка. Всю логику ведёт сервер;
 * клиент только двигает снаряд между пакетами.
 */
public class HarpoonProjectile extends Projectile {
    /** Радиус поражения. */
    public static final double RANGE = 15.0;
    /** Дальше цепь обрывается (между RANGE и этим значением натянутая цепь сама подтягивает цель). */
    private static final double SNAP_RANGE = 20.0;
    private static final float DAMAGE = 2.0F;
    public static final float SPEED = 2.0F;
    public static final double GRAVITY = 0.03;
    /** Цель убита не дальше этого расстояния: снаряд не летит обратно, гарпун сразу перезаряжен. */
    private static final double NEAR = 4.0;
    /** Ближе цель не подтягивается. */
    private static final double PULL_STOP = 2.0;
    private static final double PULL_SPEED = 0.35;
    private static final double TAUT_SPEED = 0.15;
    /** Сопротивление: 1 = сорвалась. Бег прочь ≈ 4 секунды, с прыжками примерно вдвое быстрее. */
    private static final float STRUGGLE_RUN = 0.012F;
    private static final float STRUGGLE_JUMP = 0.12F;
    private static final float STRUGGLE_REST = 0.006F;
    private static final int RELOAD_TICKS = 10;

    private static final byte FLYING = 0;
    private static final byte HOOKED = 1;
    private static final byte RETURNING = 2;

    private static final EntityDataAccessor<Byte> STATE = SynchedEntityData.defineId(HarpoonProjectile.class, EntityDataSerializers.BYTE);
    /** Номер цели + 1 (0 — нет цели). */
    private static final EntityDataAccessor<Integer> TARGET = SynchedEntityData.defineId(HarpoonProjectile.class, EntityDataSerializers.INT);
    /** Где снаряд сидит относительно позиции цели. */
    private static final EntityDataAccessor<Vector3f> OFFSET = SynchedEntityData.defineId(HarpoonProjectile.class, EntityDataSerializers.VECTOR3);

    private ItemStack weapon = ItemStack.EMPTY;
    private float struggle;
    private int stateTicks;
    /** До этого тика прыжки не считаются: цель подбросила сама цепь (сервер принимает это за прыжок игрока). */
    private int hopUntil;

    public HarpoonProjectile(EntityType<? extends HarpoonProjectile> type, Level level) {
        super(type, level);
        this.noCulling = true; // цепь видна, даже когда сам снаряд за краем экрана
    }

    public HarpoonProjectile(LivingEntity owner, ItemStack weapon) {
        this(ModEntities.HARPOON.get(), owner.level());
        this.setOwner(owner);
        this.weapon = weapon.copy();
        this.setPos(owner.getX(), owner.getEyeY() - 0.1, owner.getZ());
        HarpoonLink.of(owner).setFired(this);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STATE, FLYING);
        builder.define(TARGET, 0);
        builder.define(OFFSET, new Vector3f());
    }

    public boolean isHooked() {
        return this.entityData.get(STATE) == HOOKED;
    }

    public boolean isReturning() {
        return this.entityData.get(STATE) == RETURNING;
    }

    /** Цель, в которой сидит снаряд. */
    @Nullable
    public LivingEntity getHooked() {
        return this.isHooked() && this.level().getEntity(this.entityData.get(TARGET) - 1) instanceof LivingEntity living ? living : null;
    }

    /** Гарпун с «Силой» бьёт больнее, но не убивает: цели остаётся 1 здоровья, см. HarpoonEvents. */
    public boolean spares() {
        return this.weapon.getEnchantments().keySet().stream().anyMatch(enchantment -> enchantment.is(Enchantments.POWER));
    }

    public Vec3 getHookOffset() {
        return new Vec3(this.entityData.get(OFFSET));
    }

    private void setState(byte state) {
        this.entityData.set(STATE, state);
        this.stateTicks = 0;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key)) this.stateTicks = 0; // и на клиенте: от времени зависит скорость возврата
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return target != this.getOwner() && super.canHitEntity(target); // отражённый снаряд не цепляет самого стрелка
    }

    @Override
    protected double getDefaultGravity() {
        return GRAVITY;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 64.0 * 64.0;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        this.stateTicks++;
        if (!(this.getOwner() instanceof LivingEntity owner) || !owner.isAlive() || owner.isSpectator() || owner.level() != this.level()) {
            if (!this.level().isClientSide) this.discard();
            return;
        }
        HarpoonLink.of(owner).setFired(this);
        if (!this.level().isClientSide && !this.isReturning() && !owner.isHolding(ModItems.HARPOON.get())) {
            this.release(); // убрал гарпун из рук
        }
        if (this.isHooked()) {
            this.tickHooked(owner);
        } else if (this.isReturning()) {
            this.tickReturning(owner);
        } else {
            this.tickFlying(owner);
        }
    }

    private void tickFlying(LivingEntity owner) {
        Vec3 movement = this.getDeltaMovement();
        if (!this.level().isClientSide) {
            double left = RANGE - this.position().distanceTo(owner.getEyePosition());
            if (left <= 0.0 || movement.lengthSqr() < 1.0E-4) {
                this.release();
                return;
            }
            // последний отрезок укорачивается, чтобы не доставать дальше радиуса
            if (movement.lengthSqr() > left * left) this.setDeltaMovement(movement.normalize().scale(left + 0.01));
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS && !net.neoforged.neoforge.event.EventHooks.onProjectileImpact(this, hit)) {
                this.hitTargetOrDeflectSelf(hit);
                if (this.isRemoved() || this.isHooked() || this.isReturning()) return;
            }
            movement = this.getDeltaMovement();
        }
        this.setPos(this.position().add(movement));
        this.checkInsideBlocks();
        this.applyGravity(); // сопротивления воды и воздуха нет
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        this.setPos(result.getLocation());
        this.playSound(SoundEvents.TRIDENT_HIT_GROUND, 1.0F, 1.2F);
        this.release();
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!(this.level() instanceof ServerLevel level)) return;
        Entity entity = result.getEntity();
        DamageSource source = this.damageSources().trident(this, this.getEffectSource());
        // «Сила» действует как на стрелы: тип снаряда лежит в теге minecraft:arrows
        float damage = EnchantmentHelper.modifyDamage(level, this.weapon, entity, source, DAMAGE);
        this.setPos(result.getLocation());
        boolean hurt = entity.hurt(source, damage);
        if (hurt) {
            EnchantmentHelper.doPostAttackEffectsWithItemSource(level, entity, source, this.weapon);
            this.playSound(SoundEvents.TRIDENT_HIT, 1.0F, 1.0F);
        }
        if (!hurt || !(entity instanceof LivingEntity target) || target instanceof ArmorStand) {
            this.release();
        } else if (!target.isAlive()) {
            this.targetDied(target);
        } else {
            target.stopRiding();
            Vec3 offset = this.position().subtract(target.position());
            double half = target.getBbWidth() * 0.4;
            this.entityData.set(OFFSET, new Vec3(net.minecraft.util.Mth.clamp(offset.x, -half, half),
                    net.minecraft.util.Mth.clamp(offset.y, target.getBbHeight() * 0.2, target.getBbHeight() * 0.8),
                    net.minecraft.util.Mth.clamp(offset.z, -half, half)).toVector3f());
            this.entityData.set(TARGET, target.getId() + 1);
            this.setState(HOOKED);
            this.setDeltaMovement(Vec3.ZERO);
            this.struggle = 0.0F;
            HarpoonLink link = HarpoonLink.of(target);
            link.fleeing = false;
            link.addStuck(this);
        }
    }

    private void tickHooked(LivingEntity owner) {
        LivingEntity target = this.getHooked();
        if (this.level().isClientSide) {
            if (target != null) {
                HarpoonLink.of(target).addStuck(this);
                this.setPos(target.position().add(this.getHookOffset()));
            }
            return;
        }
        if (target == null) {
            this.release();
            return;
        }
        this.setPos(target.position().add(this.getHookOffset()));
        if (!target.isAlive()) {
            this.targetDied(target);
            return;
        }
        double distance = owner.distanceTo(target);
        boolean fleeing = this.isFleeing(target, owner);
        this.struggle = Math.max(0.0F, this.struggle + (fleeing ? STRUGGLE_RUN : -STRUGGLE_REST));
        if (this.struggle >= 1.0F || distance > SNAP_RANGE || target.isSpectator()) {
            this.playSound(SoundEvents.CHAIN_BREAK, 1.0F, 1.0F);
            this.release();
            return;
        }
        if (this.stateTicks % 10 == 1) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1), owner);
        }
        if (this.stateTicks % 20 == 1) this.makeMobStruggle(target, owner);
        if (isPulling(owner) && distance > PULL_STOP) {
            this.pull(target, owner, PULL_SPEED);
            if (this.stateTicks % 8 == 0) this.playSound(SoundEvents.CHAIN_STEP, 0.6F, 0.9F);
        } else if (distance > RANGE) {
            this.pull(target, owner, TAUT_SPEED);
        }
    }

    /** Игрок держит ПКМ; утопленник тянет зацепленную цель всегда, чем бы ни был занят. */
    private static boolean isPulling(LivingEntity owner) {
        return !(owner instanceof Player) || owner.isUsingItem() && owner.getUseItem().is(ModItems.HARPOON.get());
    }

    private void pull(LivingEntity target, LivingEntity owner, double speed) {
        speed *= 1.0 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        if (speed <= 0.0) return;
        Vec3 way = owner.position().subtract(target.position());
        Vec3 pull = way.normalize().scale(speed);
        double y = target.getKnownMovement().y;
        if (target.isInWater() || target.isNoGravity()) {
            y = pull.y;
        } else if (target.horizontalCollision) {
            y = Math.max(y, 0.3); // перетаскиваем через уступ
            this.hopUntil = this.tickCount + 5;
        } else if (way.y > 1.0) {
            y = Math.max(y, pull.y + 0.08);
            this.hopUntil = this.tickCount + 5;
        }
        target.setDeltaMovement(pull.x, y, pull.z);
        target.hasImpulse = true;
        target.hurtMarked = true; // игроку скорость отправляется пакетом
        if (y > -0.5) target.resetFallDistance();
    }

    /** Убегает ли цель: у игрока по нажатым клавишам, у моба по точке, куда он идёт. */
    private boolean isFleeing(LivingEntity target, LivingEntity owner) {
        if (target instanceof Player) return HarpoonLink.of(target).fleeing;
        if (!(target instanceof Mob mob) || !mob.getNavigation().isInProgress()) return false;
        net.minecraft.core.BlockPos goal = mob.getNavigation().getTargetPos();
        return goal != null && goal.getCenter().distanceTo(owner.position()) > target.distanceTo(owner) + 1.0;
    }

    /** Мобы, которые не нападают на стрелка, вырываются: бегут от него и иногда прыгают. */
    private void makeMobStruggle(LivingEntity target, LivingEntity owner) {
        if (!(target instanceof PathfinderMob mob) || mob.getTarget() == owner || mob.isNoAi()) return;
        Vec3 away = DefaultRandomPos.getPosAway(mob, 12, 5, owner.position());
        if (away != null) mob.getNavigation().moveTo(away.x, away.y, away.z, 1.25);
        if (mob.onGround() && this.random.nextInt(3) == 0) mob.getJumpControl().jump();
    }

    /** Цель прыгнула (событие LivingJumpEvent). */
    public void onTargetJump() {
        if (this.tickCount > this.hopUntil) this.struggle += STRUGGLE_JUMP;
    }

    private void targetDied(LivingEntity target) {
        if (this.getOwner() instanceof LivingEntity owner && owner.distanceTo(target) <= NEAR) {
            this.reload(owner);
        } else {
            this.release();
        }
    }

    /** Отцепиться (если зацеплен) и лететь обратно к стрелку. */
    public void release() {
        if (this.level().isClientSide || this.isReturning()) return;
        this.entityData.set(TARGET, 0);
        this.setState(RETURNING);
        this.setDeltaMovement(Vec3.ZERO);
        this.playSound(SoundEvents.TRIDENT_RETURN, 1.0F, 1.2F);
    }

    private void tickReturning(LivingEntity owner) {
        this.noPhysics = true;
        Vec3 way = owner.getEyePosition().subtract(0.0, 0.3, 0.0).subtract(this.position());
        double speed = 1.0 + 0.05 * this.stateTicks;
        if (way.length() <= Math.max(1.0, speed)) {
            if (!this.level().isClientSide) this.reload(owner);
            return;
        }
        this.setDeltaMovement(way.normalize().scale(speed));
        this.setPos(this.position().add(this.getDeltaMovement()));
    }

    /** Снаряд снова в гарпуне. */
    private void reload(LivingEntity owner) {
        SoundEvent sound = SoundEvents.CROSSBOW_LOADING_END.value();
        this.level().playSound(null, owner.getX(), owner.getY(), owner.getZ(), sound, owner.getSoundSource(), 0.8F, 1.0F);
        if (owner instanceof Player player) player.getCooldowns().addCooldown(ModItems.HARPOON.get(), RELOAD_TICKS);
        this.discard();
    }
}
