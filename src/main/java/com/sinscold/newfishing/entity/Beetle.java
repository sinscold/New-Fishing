package com.sinscold.newfishing.entity;

import java.util.ArrayList;
import java.util.List;

import com.sinscold.newfishing.registry.ModEntities;

import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import com.sinscold.newfishing.block.entity.EatenLogBlockEntity;
import com.sinscold.newfishing.registry.ModBlocks;
import com.sinscold.newfishing.world.EatenLogs;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Жук и жук-убийца (один класс, тип определяет повадки). Ползает по полу, стенам, потолкам и по хитбоксам других существ:
 * брюхом всегда к поверхности ({@link #ATTACH} синхронизируется, ориентацию модели считает клиент по движению).
 * Движение целиком ведёт сервер в {@link #travel}: ванильная навигация и гравитация не используются.
 * Жук ползёт медленно и бродит без цели; жук-убийца быстрый, петляет, нападает на всех (кроме жуков) и бьёт на 1, взбираясь на чужой хитбокс.
 * Тяжёлых проверок нет: поверхность смотрится только по ходу движения (небольшие зонды у самого тела).
 */
public class Beetle extends PathfinderMob {
    /** Сторона, к которой прижато брюхо (DOWN — стоит на полу). */
    private static final EntityDataAccessor<Direction> ATTACH = SynchedEntityData.defineId(Beetle.class, EntityDataSerializers.DIRECTION);

    /** Половина размера хитбокса. */
    public static final float HALF = 0.25F;
    private static final double PEACEFUL_SPEED = 0.02;
    private static final double KILLER_SPEED = 0.2;

    /** Куда ползёт (единичный вектор в плоскости поверхности); только на сервере, клиент выводит из движения. */
    private Vec3 heading = new Vec3(0.0, 0.0, -1.0);
    private int turnTimer;
    private int attackCooldown;
    /** Пока > 0, жук стоит на месте. */
    private int restTimer;
    /** Пока > 0, жук летит (отброшен ударом или выпрыгнул из песка): обычная физика вместо ползания. */
    private int airborne;
    /** Существо, к которому жук прилип, когда взобрался на его хитбокс (отлипает сам или от удара). */
    private Entity host;
    private Vec3 hostLast = Vec3.ZERO;
    private int stickTimer;
    private Entity supportEntity;

    // жизненный цикл обычного жука: листва → выеденное бревно (дом) → 3 захода → личинка → новый жук ищет дерево
    private enum Task { IDLE, TO_LEAVES, EATING, TO_HOME, TO_TREE }
    private Task task = Task.IDLE;
    private BlockPos goal;
    private int taskTicks;
    private int planTimer;
    private BlockPos home;
    private int trips;
    private boolean fed;

    // клиент: ориентация и анимация шагов (сглаживаются, чтобы поворот на стену не был рывком)
    public Vec3 upO = new Vec3(0.0, 1.0, 0.0);
    public Vec3 up = new Vec3(0.0, 1.0, 0.0);
    public Vec3 fwdO = new Vec3(0.0, 0.0, -1.0);
    public Vec3 fwd = new Vec3(0.0, 0.0, -1.0);
    public float phaseO;
    public float phase;
    private float moveSpeed;

    public Beetle(EntityType<? extends Beetle> type, Level level) {
        super(type, level);
        setNoGravity(true);
        setPersistenceRequired();
        planTimer = 40 + random.nextInt(100);
    }

    public static AttributeSupplier.Builder createAttributes(boolean killer) {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, killer ? 6.0 : 2.0)
                .add(Attributes.MOVEMENT_SPEED, killer ? KILLER_SPEED : PEACEFUL_SPEED)
                .add(Attributes.ATTACK_DAMAGE, 1.0)
                .add(Attributes.STEP_HEIGHT, 0.0); // подъёмы по стенам считаем сами
    }

    public boolean isKiller() {
        return getType() == ModEntities.KILLER_BEETLE.get();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ATTACH, Direction.DOWN);
    }

    public Direction attach() {
        return entityData.get(ATTACH);
    }

    @Override
    protected void registerGoals() {
        // жук-убийца нападает на всех, кроме жуков; игроки в творческом режиме отсеиваются условиями цели
        if (isKiller()) {
            targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, false, false,
                    target -> !(target instanceof Beetle)));
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("Attach", (byte) attach().get3DDataValue());
        if (home != null) tag.putLong("Home", home.asLong());
        tag.putInt("Trips", trips);
        tag.putBoolean("Fed", fed);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Attach")) entityData.set(ATTACH, Direction.from3DDataValue(tag.getByte("Attach")));
        home = tag.contains("Home") ? BlockPos.of(tag.getLong("Home")) : null;
        trips = tag.getInt("Trips");
        fed = tag.getBoolean("Fed");
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    /** Жук не толкает других своим хитбоксом. */
    @Override
    protected void doPush(Entity entity) {}

    @Override
    protected void pushEntities() {}

    /** Удар отбрасывает жука и отлепляет его от существа. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide) {
            airborne = 12;
            host = null;
            restTimer = 0;
            if (task == Task.EATING) task = Task.TO_LEAVES;
        }
        return hurt;
    }

    /** Выпрыгивает к цели (из песка). */
    public void leapAt(LivingEntity target) {
        setTarget(target);
        Vec3 to = target.position().subtract(position());
        Vec3 flat = new Vec3(to.x, 0.0, to.z);
        flat = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(0.25) : Vec3.ZERO;
        setDeltaMovement(flat.x, 0.4, flat.z);
        airborne = 12;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {}

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SILVERFISH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SILVERFISH_DEATH;
    }

    // ---------------------------------------------------------------- клиент

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) clientTick();
    }

    private void clientTick() {
        upO = up;
        fwdO = fwd;
        phaseO = phase;
        Vec3 normal = Vec3.atLowerCornerOf(attach().getNormal());
        Vec3 wantUp = normal.scale(-1.0);
        Vec3 delta = position().subtract(xo, yo, zo);
        double len = delta.length();
        moveSpeed = (float) Mth.lerp(0.4, moveSpeed, len);
        Vec3 tangent = delta.subtract(normal.scale(delta.dot(normal)));
        Vec3 wantFwd = fwd;
        if (tangent.lengthSqr() > 1.0E-6) wantFwd = tangent.normalize();
        up = lerpDir(up, wantUp, 0.35);
        Vec3 f = fwd.add(wantFwd.subtract(fwd).scale(0.35));
        // вперёд — всегда в плоскости «брюха»
        f = f.subtract(up.scale(f.dot(up)));
        fwd = f.lengthSqr() > 1.0E-6 ? f.normalize() : fwd;
        // шаги идут, пока жук движется: у обычного жука вдвое медленнее — анимация в 10 раз медленнее, чем у убийцы
        double threshold = isKiller() ? 0.02 : 0.004;
        if (moveSpeed > threshold) phase += isKiller() ? 0.1F : 0.01F;
    }

    private static Vec3 lerpDir(Vec3 from, Vec3 to, double t) {
        Vec3 v = from.add(to.subtract(from).scale(t));
        return v.lengthSqr() > 1.0E-6 ? v.normalize() : to;
    }

    // ---------------------------------------------------------------- движение (сервер)

    @Override
    public void travel(Vec3 input) {
        if (level().isClientSide || isNoAi() || !isAlive()) return;
        crawl();
    }

    private static Vec3 vec(Direction d) {
        return Vec3.atLowerCornerOf(d.getNormal());
    }

    private static double coord(Vec3 v, Direction.Axis axis) {
        return axis.choose(v.x, v.y, v.z);
    }

    private static Vec3 withCoord(Vec3 v, Direction.Axis axis, double value) {
        return switch (axis) {
            case X -> new Vec3(value, v.y, v.z);
            case Y -> new Vec3(v.x, value, v.z);
            case Z -> new Vec3(v.x, v.y, value);
        };
    }

    /** Поворот вектора вокруг оси (единичной) на угол, радианы. */
    private static Vec3 rotateAround(Vec3 v, Vec3 axis, double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return v.scale(cos).add(axis.cross(v).scale(sin)).add(axis.scale(axis.dot(v) * (1.0 - cos)));
    }

    /** Что держит жука на стороне {@code a} от точки {@code center}: коробка блока или существа (иначе null). */
    private AABB supportBox(Vec3 center, Direction a) {
        Vec3 probeCenter = center.add(vec(a).scale(HALF + 0.06));
        AABB probe = new AABB(probeCenter, probeCenter).inflate(0.1).inflate(
                a.getAxis() == Direction.Axis.X ? -0.02 : 0.0,
                a.getAxis() == Direction.Axis.Y ? -0.02 : 0.0,
                a.getAxis() == Direction.Axis.Z ? -0.02 : 0.0);
        supportEntity = null;
        for (VoxelShape shape : level().getBlockCollisions(this, probe)) {
            if (!shape.isEmpty()) return shape.bounds();
        }
        List<LivingEntity> others = level().getEntitiesOfClass(LivingEntity.class, probe, e -> e != this && e.isAlive() && !(e instanceof Beetle));
        if (others.isEmpty()) return null;
        supportEntity = others.get(0);
        return supportEntity.getBoundingBox();
    }

    private LivingEntity livingIn(AABB box) {
        List<LivingEntity> others = level().getEntitiesOfClass(LivingEntity.class, box, e -> e != this && e.isAlive() && !(e instanceof Beetle));
        return others.isEmpty() ? null : others.get(0);
    }

    private void crawl() {
        if (airborne > 0) {
            airborne--;
            host = null;
            fall();
            return;
        }
        if (host != null) {
            if (!host.isAlive() || --stickTimer <= 0) {
                host = null;
            } else {
                Vec3 d = host.position().subtract(hostLast);
                hostLast = host.position();
                setPos(getX() + d.x, getY() + d.y, getZ() + d.z); // едет вместе с существом
            }
        }
        Direction a = attach();
        Vec3 pos = position().add(0.0, HALF, 0.0); // центр коробки
        AABB support = supportBox(pos, a);
        Entity supporter = supportEntity;
        if (support == null) {
            for (Direction d : Direction.values()) {
                if (d != a && supportBox(pos, d) != null) {
                    attachTo(d);
                    return;
                }
            }
            fall();
            return;
        }
        setDeltaMovement(Vec3.ZERO);
        if (supporter != null && supporter != host) stick(supporter);
        if (attackCooldown > 0) attackCooldown--;
        if (restTimer > 0) {
            restTimer--;
            if (task == Task.EATING) {
                if (restTimer % 10 == 0 && level() instanceof net.minecraft.server.level.ServerLevel server) {
                    server.sendParticles(ParticleTypes.COMPOSTER, getX(), getY() + 0.3, getZ(), 2, 0.15, 0.1, 0.15, 0.0);
                }
                if (restTimer == 0) finishEating();
            }
            return;
        }
        steer(pos, a);
        if (isRemoved() || restTimer > 0) return;
        double speed = isKiller() ? KILLER_SPEED : PEACEFUL_SPEED;
        Vec3 step = heading.scale(speed);

        // край поверхности: обходим его кругом, брюхо поворачивается на боковую грань
        if (supportBox(pos.add(step), a) == null) {
            wrap(pos, a, support, step);
            return;
        }
        // существо на пути: взбираемся на его хитбокс (убийца при этом кусает)
        LivingEntity ahead = livingIn(getBoundingBox().move(step).inflate(0.02));
        if (ahead != null && !ahead.getBoundingBox().equals(support)) { // на котором уже ползём, не считается
            Direction wall = dominantTangent(a, heading);
            if (wall != null) {
                bite(ahead);
                climbOnto(ahead, a, wall);
                return;
            }
        }
        Vec3 before = position();
        move(MoverType.SELF, step.add(vec(a).scale(0.02)));
        Vec3 moved = position().subtract(before);
        // уткнулись в стену (по оси, которая не нормаль поверхности): ползём по ней вверх
        Direction blocked = null;
        double worst = 0.0;
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (axis == a.getAxis()) continue;
            double want = coord(step, axis);
            double got = coord(moved, axis);
            if (Math.abs(want) > 0.003 && Math.abs(got) < Math.abs(want) * 0.5 && Math.abs(want) > worst) {
                worst = Math.abs(want);
                blocked = Direction.fromAxisAndDirection(axis, want > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
            }
        }
        if (blocked != null) {
            heading = vec(a).scale(-1.0);
            attachTo(blocked);
            turnTimer = 20 + random.nextInt(60);
        } else if (isKiller() && attackCooldown <= 0 && tickCount % 5 == 0) {
            LivingEntity touching = livingIn(getBoundingBox().inflate(0.08));
            if (touching != null) bite(touching);
        }
    }

    private void attachTo(Direction d) {
        entityData.set(ATTACH, d);
        Vec3 n = vec(d);
        Vec3 h = heading.subtract(n.scale(heading.dot(n)));
        if (h.lengthSqr() < 1.0E-4) {
            h = d.getAxis() == Direction.Axis.Y ? new Vec3(0.0, 0.0, -1.0) : new Vec3(0.0, 1.0, 0.0);
            h = h.subtract(n.scale(h.dot(n)));
        }
        heading = h.normalize();
    }

    private void fall() {
        entityData.set(ATTACH, Direction.DOWN);
        Vec3 d = getDeltaMovement();
        d = new Vec3(d.x * 0.9, (d.y - 0.04) * 0.98, d.z * 0.9);
        move(MoverType.SELF, d);
        setDeltaMovement(d);
        if (verticalCollision) setDeltaMovement(d.x, 0.0, d.z);
    }

    /** Самая сильная из двух осей движения в плоскости поверхности как направление (null, если стоит на месте). */
    private static Direction dominantTangent(Direction a, Vec3 h) {
        Direction best = null;
        double bestValue = 0.0;
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (axis == a.getAxis()) continue;
            double value = coord(h, axis);
            if (Math.abs(value) > bestValue) {
                bestValue = Math.abs(value);
                best = Direction.fromAxisAndDirection(axis, value > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
            }
        }
        return best;
    }

    /** Обход края: жук оказывается на боковой грани и ползёт вниз (по прежней нормали), вдоль которой был прижат. */
    private void wrap(Vec3 center, Direction a, AABB support, Vec3 step) {
        Direction out = null;
        // какая из осей теряет опору — по ней и поворачиваем; если обе по отдельности держат, берём сильнейшую
        double best = 0.0;
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (axis == a.getAxis()) continue;
            double c = coord(heading, axis);
            if (Math.abs(c) < 0.1) continue;
            Direction d = Direction.fromAxisAndDirection(axis, c > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
            boolean lost = supportBox(center.add(vec(d).scale(step.length())), a) == null;
            double score = Math.abs(c) + (lost ? 10.0 : 0.0);
            if (score > best) {
                best = score;
                out = d;
            }
        }
        if (out == null) out = dominantTangent(a, heading);
        if (out == null) {
            // стоит на месте и опора пропала (блок убрали): ищем соседнюю поверхность в следующий тик
            entityData.set(ATTACH, Direction.DOWN);
            return;
        }
        double edge = out.getAxisDirection() == Direction.AxisDirection.POSITIVE ? support.max(out.getAxis()) : support.min(out.getAxis());
        double plane = a.getAxisDirection() == Direction.AxisDirection.POSITIVE ? support.min(a.getAxis()) : support.max(a.getAxis());
        Vec3 np = withCoord(center, out.getAxis(), edge + out.getAxisDirection().getStep() * (HALF + 0.01));
        np = withCoord(np, a.getAxis(), plane + a.getAxisDirection().getStep() * 0.05);
        Vec3 oldNormal = vec(a);
        setPos(np.x, np.y - HALF, np.z);
        heading = oldNormal;
        entityData.set(ATTACH, out.getOpposite());
        turnTimer = 20 + random.nextInt(60);
    }

    /** Взбирается на чужой хитбокс: прижимается к его боковой грани и ползёт вверх. */
    private void climbOnto(LivingEntity target, Direction a, Direction wall) {
        AABB box = target.getBoundingBox();
        Vec3 center = position().add(0.0, HALF, 0.0);
        double face = wall.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box.min(wall.getAxis()) : box.max(wall.getAxis());
        Vec3 np = withCoord(center, wall.getAxis(), face - wall.getAxisDirection().getStep() * (HALF + 0.01));
        setPos(np.x, np.y - HALF, np.z);
        heading = vec(a).scale(-1.0);
        entityData.set(ATTACH, wall);
        turnTimer = 20 + random.nextInt(60);
        stick(target);
    }

    /** Прилипает к существу: едет вместе с ним, отлипает сам через 5–20 секунд или от удара. */
    private void stick(Entity target) {
        host = target;
        hostLast = target.position();
        stickTimer = 100 + random.nextInt(300);
    }

    private void bite(LivingEntity target) {
        if (!isKiller() || attackCooldown > 0) return;
        attackCooldown = 20;
        target.hurt(damageSources().mobAttack(this), 1.0F);
    }

    /** Выбирает курс: убийца идёт на цель зигзагом; обычный жук занят делом (листва, дом, дерево) или бродит, останавливаясь отдохнуть. */
    private void steer(Vec3 center, Direction a) {
        Vec3 n = vec(a);
        LivingEntity target = isKiller() ? getTarget() : null;
        if (target != null && target.isAlive()) {
            Vec3 to = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0).subtract(center);
            Vec3 flat = to.subtract(n.scale(to.dot(n)));
            if (flat.lengthSqr() > 0.01) {
                double swing = ((tickCount / 5) % 2 == 0 ? 1.0 : -1.0) * 0.8; // петляет: ±45°
                heading = rotateAround(flat.normalize(), n.scale(-1.0), swing);
                return;
            }
        }
        if (task != Task.IDLE && goal != null) {
            Vec3 to = Vec3.atCenterOf(goal).subtract(center);
            if (to.length() < 1.5) {
                arrive();
                return;
            }
            if (++taskTicks > 3000) {
                task = Task.IDLE;
                goal = null;
                planTimer = 400;
            } else {
                Vec3 flat = to.subtract(n.scale(to.dot(n)));
                if (flat.lengthSqr() > 0.04) {
                    heading = flat.normalize();
                    return;
                }
            }
        } else if (!isKiller() && --planTimer <= 0) {
            plan();
        }
        if (--turnTimer > 0) return;
        if (isKiller()) {
            turnTimer = 8 + random.nextInt(14);
            if (random.nextFloat() < 0.15F) {
                restTimer = 20 + random.nextInt(60);
                if (a == Direction.DOWN && random.nextFloat() < 0.6F) burrow();
                return;
            }
            heading = rotateAround(heading, n, (random.nextDouble() - 0.5) * 2.2);
        } else {
            turnTimer = 20 + random.nextInt(60);
            if (random.nextFloat() < 0.5F) {
                restTimer = 40 + random.nextInt(160); // жуки не ползают без остановки
                return;
            }
            Vec3 wanted = null;
            if (a.getAxis() != Direction.Axis.Y) {
                if (random.nextFloat() < 0.7F) wanted = new Vec3(0.0, 1.0, 0.0); // на стене тянется к потолку
            } else if (a == Direction.DOWN && random.nextFloat() < 0.6F) {
                wanted = findWall(); // на полу ищет стену, чтобы забраться
            }
            heading = wanted != null ? wanted : rotateAround(heading, n, (random.nextDouble() - 0.5) * 3.2);
        }
        Vec3 flat = heading.subtract(n.scale(heading.dot(n)));
        heading = flat.lengthSqr() > 1.0E-6 ? flat.normalize() : heading;
    }

    /** Направление к ближайшей стене в пяти блоках по горизонтали (случайное из найденных) или null. */
    private Vec3 findWall() {
        List<Vec3> found = new ArrayList<>();
        BlockPos base = blockPosition();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 1; i <= 5; i++) {
                BlockPos p = base.relative(d, i);
                if (!level().getBlockState(p).getCollisionShape(level(), p).isEmpty()) {
                    found.add(vec(d));
                    break;
                }
            }
        }
        return found.isEmpty() ? null : found.get(random.nextInt(found.size()));
    }

    /** Жук-убийца зарывается в песок: песок под ним становится «подозрительным» (BuriedBeetleSandBlock), жук прячется в нём. */
    private void burrow() {
        BlockPos below = BlockPos.containing(getX(), getY() - 0.1, getZ());
        BlockState state = level().getBlockState(below);
        if (!(state.is(Blocks.SAND) || state.is(Blocks.RED_SAND)) || !(level() instanceof net.minecraft.server.level.ServerLevel server)) return;
        server.setBlock(below, ModBlocks.BURIED_BEETLE_SAND.get().defaultBlockState(), 3);
        discard();
    }

    // ---------------------------------------------------------------- жизненный цикл обычного жука

    private static boolean isLeaf(BlockState state) {
        return state.is(Blocks.OAK_LEAVES) || state.is(Blocks.ACACIA_LEAVES) || state.is(Blocks.JUNGLE_LEAVES);
    }

    private void startTask(Task newTask, BlockPos target) {
        task = newTask;
        goal = target;
        taskTicks = 0;
    }

    /** Раз в 5–10 секунд (пока жук свободен): без дома ищет дерево, с домом и голодный — листву, сытый — идёт домой. */
    private void plan() {
        planTimer = 100 + random.nextInt(100);
        if (level().dimension() != Level.OVERWORLD || !(level() instanceof net.minecraft.server.level.ServerLevel server)) return;
        if (home != null && server.hasChunkAt(home) && !(server.getBlockEntity(home) instanceof EatenLogBlockEntity)) {
            home = null; // бревно сломали
            trips = 0;
            fed = false;
        }
        if (home == null) {
            BlockPos tree = findNearest(blockPosition(), 12, 3, 6, EatenLogs::isNaturalLog);
            if (tree != null) startTask(Task.TO_TREE, tree);
        } else if (fed) {
            startTask(Task.TO_HOME, home);
        } else {
            BlockPos leaf = findNearest(home, 7, 3, 7, Beetle::isLeaf);
            if (leaf != null) startTask(Task.TO_LEAVES, leaf);
        }
    }

    /** Ближайший к жуку блок по условию в коробке вокруг точки (раз в несколько секунд, поэтому дёшево). */
    private BlockPos findNearest(BlockPos around, int radius, int down, int up, java.util.function.Predicate<BlockState> test) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(around.offset(-radius, -down, -radius), around.offset(radius, up, radius))) {
            if (!test.test(level().getBlockState(p))) continue;
            double d = p.distSqr(blockPosition());
            if (d < bestDist) {
                bestDist = d;
                best = p.immutable();
            }
        }
        return best;
    }

    private void arrive() {
        Task done = task;
        task = Task.IDLE;
        planTimer = 40;
        if (!(level() instanceof net.minecraft.server.level.ServerLevel server)) return;
        switch (done) {
            case TO_LEAVES -> {
                if (isLeaf(server.getBlockState(goal))) {
                    task = Task.EATING;
                    restTimer = 50; // ест листву
                }
            }
            case TO_HOME -> {
                if (home != null && server.getBlockEntity(home) instanceof EatenLogBlockEntity log) {
                    trips++;
                    boolean lay = trips >= 3;
                    if (lay) trips = 0; // третий заход: откладывает личинку
                    fed = false;
                    if (log.enter(this, lay)) discard();
                } else {
                    home = null;
                    trips = 0;
                    fed = false;
                }
            }
            case TO_TREE -> {
                if (EatenLogs.isNaturalLog(server.getBlockState(goal)) && EatenLogs.eatAt(server, goal, 3)) {
                    home = goal; // поселился: бревно стало выеденным
                    trips = 0;
                    fed = false;
                    server.sendParticles(ParticleTypes.COMPOSTER, goal.getX() + 0.5, goal.getY() + 0.5, goal.getZ() + 0.5, 8, 0.4, 0.4, 0.4, 0.0);
                }
            }
            default -> {}
        }
        goal = null;
    }

    private void finishEating() {
        fed = true;
        if (home != null) startTask(Task.TO_HOME, home);
        else task = Task.IDLE;
    }
}
