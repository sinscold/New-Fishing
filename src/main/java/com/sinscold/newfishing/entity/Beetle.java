package com.sinscold.newfishing.entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

import com.sinscold.newfishing.Config;
import com.sinscold.newfishing.network.BeetlePathPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.function.BiPredicate;

import com.sinscold.newfishing.registry.ModEntities;

import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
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
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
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
    public static final float HALF = 0.1875F;
    /** Размер хитбокса (скрытый куб «hitbox» модели: 6×6 пикселей в сечении). */
    public static final float SIZE = 0.375F;
    /** Дальше этого от своего бревна жук его бросает. */
    private static final double FAR_HOME = 48.0;
    /** Выеденное бревно жук делает не ближе к земле, чем на столько брёвен ствола под ним. */
    private static final int MIN_LOG_HEIGHT = 3;
    private static final int EAT_TICKS = 100;
    private static final int BUILD_TICKS = 200;
    private static final double PEACEFUL_SPEED = 0.02;
    private static final double KILLER_SPEED = 0.2;

    /** Куда ползёт (единичный вектор в плоскости поверхности); только на сервере, клиент выводит из движения. */
    /** Тиков свободного падения подряд: в падении жук цепляется за грань только в первые 2 тика (чтобы не липнуть к стволу на лету). */
    private int fallTicks;
    /** Жук едет на хитбоксе другого существа (в том числе жука): на такого другие жуки не взбираются, кучи не растут. */
    private boolean riding;
    private Vec3 heading = new Vec3(0.0, 0.0, -1.0);
    /** Куда хочет повернуть: курс подтягивается к нему понемногу (жуки не разворачиваются на месте и не ходят задом). */
    private Vec3 desired = new Vec3(0.0, 0.0, -1.0);
    /** Пока > 0, не прилипает к существам. */
    private int noStick;
    private int jumpCooldown;
    private Vec3 stuckPos;
    private int stuckCount;
    private Vec3 stepLast;
    private double stepDist;
    private int noWallUntil;
    /** Пока на этом жуке ползёт другой жук (игровое время до), сам он на чужие хитбоксы не взбирается. */
    private long climbedUntil;
    /** Бревно, до которого не получилось добраться (пропускается при поиске). */
    private BlockPos failed;
    /** Пока > 0, жук обходит опасное место и не смотрит на цель/дело. */
    private int detour;
    /** Пока > 0, жук убегает от кошки по fleeDir. */
    private int fleeTicks;
    private Vec3 fleeDir = Vec3.ZERO;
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
    private enum Task { IDLE, TO_LEAVES, EATING, TO_HOME, TO_TREE, BUILDING, TO_SAND, BURROWING, TO_FOOD, TO_CHEST, TO_HIVE, RAIDING, TO_MATE }
    private Task task = Task.IDLE;
    private BlockPos goal;
    private int taskTicks;
    private int planTimer;
    /** Маршрут по поверхностям (см. {@link #route}): цепочка состояний «клетка + сторона опоры», цель маршрута и время расчёта. */
    private List<Surf> path = new ArrayList<>();
    private BlockPos pathGoal;
    private int pathTick = -1000;
    /** Точки маршрута: центры клеток и углы блоков на стыках граней; {@code wpOwner} — номер шага пути, которому точка принадлежит. */
    private List<Vec3> wps = new ArrayList<>();
    private List<Integer> wpKind = new ArrayList<>();
    private List<Integer> wpOwner = new ArrayList<>();
    /** Сторона опоры, с которой жук идёт к точке маршрута; {@code wpIndex} — следующая непройденная точка (точки проходятся по порядку). */
    private List<Direction> wpAttach = new ArrayList<>();
    private int wpIndex;
    /** Когда жук в последний раз шёл по маршруту: пока идёт, спрыгивания «от кругов» и «правило полблока» не действуют. */
    private int routeTick = -1000;
    /** Последний расчёт маршрута не дошёл до цели (пути нет или только к ближайшей доступной грани). */
    private boolean pathFailed;
    /** Блоки-цели, до которых не нашёлся маршрут: время, до которого их не выбирать. */
    private final Map<BlockPos, Integer> unreachable = new java.util.LinkedHashMap<>();
    /** Цель, замурованная блоками со всех сторон: жук-убийца её бросает и до {@code sealedUntil} не выбирает. */
    private LivingEntity sealedTarget;
    private int sealedUntil;
    private int wrapCount;
    /** Смена грани: где и когда жук перешёл на новую грань. Пока он не прошёл по ней полблока, курс не меняется и маршрут не строится. */
    private Vec3 faceEntry = Vec3.ZERO;
    private int faceTick = -1000;
    private Direction faceAttach = Direction.DOWN;
    private int wrapStart;
    private LivingEntity lastTarget;
    private int lastTargetSeen;
    /** Путь по земле, как у чешуйницы и эндермита (ванильная навигация): по полу жук идёт по нему, по стенам и потолкам — по своему маршруту. */
    private net.minecraft.world.level.pathfinder.Path groundPath;
    private BlockPos groundGoal;
    private int groundTick = -1000;
    /** В этом тике жук идёт по земному пути; {@code groundNext} — следующая точка пути (ноги). */
    private boolean groundMode;
    private Vec3 groundNext;
    /** Средняя дистанция до сородичей: идёт к ним, если дальше {@code MATE_FAR}, останавливается ближе {@code MATE_NEAR}. */
    private static final double MATE_FAR = 7.0;
    private static final double MATE_NEAR = 4.5;
    private BlockPos home;

    /** Дом жука (выеденное бревно), например для жука, вышедшего из природного бревна. */
    public void setHome(BlockPos pos) {
        this.home = pos;
    }
    private int trips;
    private boolean fed;
    /** До какого времени мира жук-убийца сыт и еду не ищет (минута после еды). */
    private long fullUntil;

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
                .add(Attributes.FOLLOW_RANGE, killer ? 40.0 : 16.0) // цель не теряется на 16 блоках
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
            // выбирает цель не дальше 16 блоков (дальность слежения 40 только для уже взятой цели)
            targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, false, false,
                    e -> isPrey(e) && e.distanceToSqr(this) < 16.0 * 16.0 && !isSealedOff(e)));
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("Attach", (byte) attach().get3DDataValue());
        if (home != null) tag.putLong("Home", home.asLong());
        tag.putInt("Trips", trips);
        tag.putBoolean("Fed", fed);
        tag.putLong("FullUntil", fullUntil);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Attach")) entityData.set(ATTACH, Direction.from3DDataValue(tag.getByte("Attach")));
        home = tag.contains("Home") ? BlockPos.of(tag.getLong("Home")) : null;
        trips = tag.getInt("Trips");
        fed = tag.getBoolean("Fed");
        fullUntil = tag.getLong("FullUntil");
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    private int loneTries;
    private int loneStart;

    /**
     * Сколько попыток пересечь грань даётся перед спрыгиванием: чем меньше грань опоры (в плоскости ползания), тем больше попыток
     * ({@code base} у целого блока, до 4×{@code base} у столба забора и тоньше).
     */
    private static int tries(AABB support, Direction a, int base) {
        if (support == null) return base;
        double w = a.getAxis() == Direction.Axis.X ? support.getYsize() : support.getXsize();
        double h = a.getAxis() == Direction.Axis.Z ? support.getYsize() : support.getZsize();
        double size = Math.max(0.0625, Math.min(w, h));
        return Mth.clamp((int) Math.ceil(base / size), base, base * 4);
    }

    /** Блок-опора одинокий: рядом с ним в плоскости ползания нет других твёрдых блоков. */
    private boolean onLoneBlock(Direction a) {
        BlockPos base = supportPos(a);
        if (level().getBlockState(base).getCollisionShape(level(), base, net.minecraft.world.phys.shapes.CollisionContext.of(this)).isEmpty()) return false;
        for (Direction d : Direction.values()) {
            if (d.getAxis() == a.getAxis()) continue;
            BlockPos n = base.relative(d);
            if (!level().getBlockState(n).getCollisionShape(level(), n, net.minecraft.world.phys.shapes.CollisionContext.of(this)).isEmpty()) return false;
        }
        return true;
    }

    /** Кого жук-убийца считает добычей: не жуков и не нейтральных к нему скелетов, пауков, кадавров (хасков) и криперов; не тех, кто в воде или лаве. */
    public static boolean isPrey(LivingEntity target) {
        if (target instanceof net.minecraft.world.entity.player.Player p && (p.isCreative() || p.isSpectator())) return false;
        if (target instanceof Beetle || target instanceof AbstractSkeleton || target instanceof Spider || target instanceof Husk || target instanceof Creeper) return false;
        return !target.isInWater() && !target.isInLava();
    }

    /** Еда жуков-убийц: кожа, кроличья шкурка и лапка, любое мясо, гнилая плоть, любая рыба, мясо мидии, мякоть ежа, жирная личинка, спрут и его мясо. */
    public static boolean isFood(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(Items.LEATHER) || stack.is(Items.RABBIT_HIDE) || stack.is(Items.RABBIT_FOOT) || stack.is(Items.ROTTEN_FLESH)
                || stack.is(ItemTags.MEAT) || stack.is(ItemTags.FISHES) || stack.is(com.sinscold.newfishing.registry.ModTags.NETHER_FISH)
                || stack.is(com.sinscold.newfishing.registry.ModTags.VOID_FISH) || stack.is(com.sinscold.newfishing.registry.ModItems.MUSSEL_MEAT.get())
                || stack.is(com.sinscold.newfishing.registry.ModItems.URCHIN_PULP.get()) || stack.is(com.sinscold.newfishing.registry.ModItems.FAT_GRUB.get())
                || stack.is(com.sinscold.newfishing.registry.ModItems.SEA_URCHIN.get()) || stack.is(com.sinscold.newfishing.registry.ModItems.SQUID.get())
                || stack.is(com.sinscold.newfishing.registry.ModItems.SQUID_MEAT.get()) || stack.is(com.sinscold.newfishing.registry.ModItems.COOKED_SQUID_MEAT.get()));
    }

    private static boolean hasFood(Container container) {
        for (int i = 0; i < container.getContainerSize(); i++) {
            if (isFood(container.getItem(i))) return true;
        }
        return false;
    }

    /** Кактус жуку не страшен. */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.CACTUS) || super.isInvulnerableTo(source);
    }

    /** Жук не толкает других своим хитбоксом. */
    @Override
    protected void doPush(Entity entity) {}

    @Override
    protected void pushEntities() {}

    /** Удар отбрасывает жука и отлепляет его от существа (урон без нападающего, вроде утопления, не отбрасывает). */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide) {
            if (source.getEntity() != null || source.getDirectEntity() != null) {
                airborne = 12;
                host = null;
                noStick = 60;
            }
            restTimer = 0;
            if (task == Task.EATING) task = Task.TO_LEAVES;
            if (task == Task.BUILDING || task == Task.BURROWING) task = Task.IDLE;
        }
        return hurt;
    }

    @Override
    public void setTarget(@javax.annotation.Nullable LivingEntity target) {
        if (target != null && isKiller() && (!isPrey(target) || isSealedOff(target))) target = null; // креатив, наблюдатель, жуки и т. д. целью не бывают
        LivingEntity old = getTarget();
        super.setTarget(target);
        if (target != null && target != old && isKiller() && !alerting && !level().isClientSide) { // стая: сородичи рядом нападают вместе
            alerting = true;
            try {
                for (Beetle mate : level().getEntitiesOfClass(Beetle.class, getBoundingBox().inflate(16.0), b -> b != this && b.isKiller() && b.isAlive())) {
                    if (mate.getTarget() == null && !mate.foodTask()) mate.setTarget(target);
                }
            } finally {
                alerting = false;
            }
        }
    }

    private static boolean alerting;
    private int foodCheck;

    /** Жук-убийца занят едой или мёдом: это важнее цели (приоритеты: еда и мёд → убить → закопаться). */
    private boolean foodTask() {
        if (isKiller() && level().getGameTime() < fullUntil && (task == Task.TO_FOOD || task == Task.TO_CHEST || task == Task.TO_HIVE)) {
            task = Task.IDLE; // сытый: еда выбывает из приоритетов, пока не проголодается
            goal = null;
        }
        return isKiller() && (task == Task.TO_FOOD || task == Task.TO_CHEST || task == Task.TO_HIVE || task == Task.RAIDING);
    }

    /** Сколько не выбирать цель, до которой не дойти: рядом (4 блока) — полминуты, дальше — 3 секунды (может стать доступной с другого места). */
    private int retryDelay(Vec3 where) {
        return position().distanceToSqr(where) <= 4.0 * 4.0 ? 600 : 60;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return super.canAttack(target) && (!isKiller() || isPrey(target));
    }

    /** Выпрыгивает к цели (из песка). */
    public void leapAt(LivingEntity target) {
        if (isKiller() && !isPrey(target)) return;
        setTarget(target);
        Vec3 to = target.position().subtract(position());
        Vec3 flat = new Vec3(to.x, 0.0, to.z);
        flat = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(0.25) : Vec3.ZERO;
        setDeltaMovement(flat.x, 0.4, flat.z);
        airborne = 12;
    }

    /**
     * Удочка подтягивает зацепленного жука, как других мобов: жук отрывается от поверхности (или от существа, на котором ехал)
     * и летит по обычной физике. Своё движение жук ведёт сам и скорость без этого не применяется.
     */
    public void yank(Vec3 pull) {
        if (level().isClientSide) return;
        host = null;
        noStick = 60;
        airborne = 20;
        restTimer = 0;
        if (task == Task.EATING || task == Task.BUILDING || task == Task.BURROWING) task = Task.IDLE;
        setDeltaMovement(getDeltaMovement().add(pull.x, Math.max(pull.y, 0.0) + 0.2, pull.z));
        hasImpulse = true;
    }

    /** Игрок подпрыгнул: жуки на его хитбоксе слетают. */
    public void shakeOff(Entity from) {
        if (host != from || level().isClientSide) return;
        Vec3 away = position().subtract(from.position());
        away = new Vec3(away.x, 0.0, away.z);
        away = away.lengthSqr() > 1.0E-4 ? away.normalize().scale(0.2) : new Vec3(0.2, 0.0, 0.0);
        host = null;
        noStick = 100;
        airborne = 14;
        restTimer = 0;
        setDeltaMovement(away.x, 0.3, away.z);
    }

    /**
     * Ставит жука на грань блока: брюхом к блоку, в точку hit на грани (она сдвигается так, чтобы хитбокс не залез в соседние блоки).
     * Так жук появляется при выпуске, из яйца и из бревна.
     */
    public void placeOnFace(BlockPos block, Direction face, Vec3 hit) {
        Vec3 c = hit;
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (axis == face.getAxis()) continue;
            double lo = coord(Vec3.atLowerCornerOf(block), axis) + HALF;
            c = withCoord(c, axis, Mth.clamp(coord(c, axis), lo, lo + 1.0 - 2.0 * HALF));
        }
        c = c.add(vec(face).scale(HALF + 0.01));
        moveTo(c.x, c.y - HALF, c.z, random.nextFloat() * 360.0F, 0.0F);
        entityData.set(ATTACH, face.getOpposite());
        Vec3 n = vec(face.getOpposite());
        heading = rotateAround(anyTangent(n), n, random.nextDouble() * Math.PI * 2.0);
        desired = heading;
        setDeltaMovement(Vec3.ZERO);
        airborne = 0;
        host = null;
        noStick = 40;
    }

    private static Vec3 anyTangent(Vec3 n) {
        Vec3 h = Math.abs(n.y) > 0.9 ? new Vec3(0.0, 0.0, -1.0) : new Vec3(0.0, 1.0, 0.0);
        return h.subtract(n.scale(h.dot(n))).normalize();
    }

    // ---------------------------------------------------------------- кормление

    private static boolean isLeafItem(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && isLeaf(item.getBlock().defaultBlockState());
    }

    /** Игрок кормит жука листвой (дуб, акация, тропическое дерево): жук наедается и уходит в своё бревно. */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!isKiller() && !fed && task != Task.EATING && isLeafItem(stack)) {
            if (!level().isClientSide) {
                if (!player.getAbilities().instabuild) stack.shrink(1);
                startEating(40);
                playSound(SoundEvents.GENERIC_EAT, 0.6F, 1.3F);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    private void startEating(int ticks) {
        task = Task.EATING;
        goal = null;
        restTimer = ticks;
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

    /** Существо, которое для жука «твёрдое»: живое, не наблюдатель и не игрок в творческом режиме. */
    private boolean solidForBeetle(Entity e) {
        if (e == this || !e.isAlive() || !(e instanceof LivingEntity) || e.isSpectator()) return false;
        return !(e instanceof Player p && p.isCreative());
    }

    /**
     * Что держит жука на стороне {@code a} от точки {@code center}: коробка блока или существа (иначе null).
     * Нижние грани существ не годятся (на потолок существа не залезть), поэтому на стороне UP существа не ищутся.
     */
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
        if (a == Direction.UP) return null;
        List<LivingEntity> others = level().getEntitiesOfClass(LivingEntity.class, probe, this::solidForBeetle);
        if (others.isEmpty()) return null;
        supportEntity = others.get(0);
        return supportEntity.getBoundingBox();
    }

    private LivingEntity livingIn(AABB box) {
        List<LivingEntity> others = level().getEntitiesOfClass(LivingEntity.class, box, this::solidForBeetle);
        return others.isEmpty() ? null : others.get(0);
    }

    /** Блок под брюхом (на стороне {@code a}). */
    private BlockPos supportPos(Direction a) {
        return BlockPos.containing(position().add(0.0, HALF, 0.0).add(vec(a).scale(HALF + 0.06)));
    }

    /** Влезет ли хитбокс жука, если поставить ноги в точку: сквозь твёрдые блоки жук не ходит. */
    private boolean canPlaceAt(Vec3 feet) {
        return level().noCollision(this, getBoundingBox().move(feet.subtract(position())));
    }

    private void crawl() {
        if (noStick > 0) noStick--;
        if (isKiller()) { // шаги убийцы: ускоренный звук ходьбы паука раз в ~0,7 блока пути
            Vec3 now = position();
            if (stepLast != null) stepDist += now.distanceTo(stepLast);
            stepLast = now;
            if (stepDist > 0.7) {
                stepDist = 0.0;
                if (airborne <= 0) playSound(SoundEvents.SPIDER_STEP, 0.2F, 1.8F + random.nextFloat() * 0.4F);
            }
        }
        boolean inFluid = isInWater() || isInLava();
        if (inFluid && isInWater() && tickCount % 25 == 0) super.hurt(damageSources().drown(), 1.0F); // в воде задыхается
        if (airborne > 0) {
            airborne--;
            host = null;
            fall();
            if (isKiller()) { // в прыжке кусает того, кого задел
                if (attackCooldown > 0) attackCooldown--;
                LivingEntity touching = attackCooldown <= 0 ? livingIn(getBoundingBox().inflate(0.15)) : null;
                if (touching != null) bite(touching);
            }
            return;
        }
        Vec3 pos = position().add(0.0, HALF, 0.0); // центр коробки
        Direction a = attach();
        if (inFluid && !(a != Direction.DOWN && supportBox(pos, a) != null) && !climbOutOfFluid(pos)) {
            floatInFluid();
            return;
        }
        a = attach();
        pos = position().add(0.0, HALF, 0.0);
        if (host != null) {
            if (!host.isAlive() || --stickTimer <= 0) {
                Entity old = host;
                host = null;
                noStick = 200;
                if (old.isAlive()) { // отлипает сам: спрыгивает
                    Vec3 away = position().subtract(old.position());
                    away = new Vec3(away.x, 0.0, away.z);
                    away = away.lengthSqr() > 1.0E-4 ? away.normalize().scale(0.15) : Vec3.ZERO;
                    setDeltaMovement(away.x, 0.2, away.z);
                    airborne = 10;
                    return;
                }
            } else if (!host.getBoundingBox().inflate(0.35).intersects(getBoundingBox())) {
                host = null; // слез с существа: больше не едет вместе с ним
                noStick = 100;
            } else {
                Vec3 d = host.position().subtract(hostLast);
                hostLast = host.position();
                if (d.lengthSqr() > 1.0E-8) {
                    move(MoverType.SELF, d); // едет вместе с существом (но не сквозь блоки)
                    pos = position().add(0.0, HALF, 0.0);
                }
            }
        }
        AABB support = supportBox(pos, a);
        Entity supporter = supportEntity;
        riding = support != null && supporter != null;
        if (support != null) fallTicks = 0;
        if (support == null) {
            for (Direction d : Direction.values()) {
                if (fallTicks > 2) break; // падает: сбоку ни за что не цепляется, пока не приземлится
                if (d != a && supportBox(pos, d) != null) {
                    attachTo(d);
                    return;
                }
            }
            fall();
            return;
        }
        setDeltaMovement(Vec3.ZERO);
        double press = 0.02;
        if (supporter != null) {
            // на хитбоксе существа жук закреплён относительно него: брюхом к грани, едет вместе с существом
            press = 0.0;
            if (supporter instanceof Beetle under) under.climbedUntil = level().getGameTime() + 10;
            if (!(supporter instanceof Beetle) && supporter != host && noStick <= 0) stick(supporter);
            double face = a.getAxisDirection() == Direction.AxisDirection.POSITIVE ? support.min(a.getAxis()) : support.max(a.getAxis());
            double want = face - a.getAxisDirection().getStep() * (HALF + 0.005);
            double diff = want - coord(pos, a.getAxis());
            if (Math.abs(diff) > 0.015 && Math.abs(diff) < 0.4) {
                move(MoverType.SELF, withCoord(Vec3.ZERO, a.getAxis(), diff));
                pos = position().add(0.0, HALF, 0.0);
            }
        }
        if (attackCooldown > 0) attackCooldown--;
        if (tickCount % 10 == 0) scanCats();
        if (restTimer > 0) {
            restTimer--;
            onRest();
            return;
        }
        steer(pos, a);
        if (isRemoved() || restTimer > 0) {
            stuckPos = null;
            return;
        }
        Vec3 n = vec(a);
        if (tickCount % 20 == 0) { // раз в секунду: если почти не сдвинулся с места, хотя идёт, — застрял в петле
            Vec3 here = position();
            double expected = (isKiller() ? KILLER_SPEED : PEACEFUL_SPEED) * 20.0 * 0.2;
            if (stuckPos != null && here.distanceToSqr(stuckPos) < expected * expected && host == null) {
                if (++stuckCount >= 2) {
                    stuckCount = 0;
                    stuckPos = null;
                    Vec3 dir = rotateAround(heading, n, (random.nextDouble() - 0.5) * 3.0);
                    Vec3 hop = n.scale(-0.28).add(dir.scale(0.12));
                    setDeltaMovement(hop);
                    airborne = 12;
                    noWallUntil = tickCount + 200;
                    desired = dir;
                    heading = dir;
                    return;
                }
            } else {
                stuckCount = 0;
            }
            stuckPos = here;
        }
        turnHeading(n);
        double speed = (isKiller() ? KILLER_SPEED : PEACEFUL_SPEED) * (fleeTicks > 0 ? 1.5 : 1.0);
        Vec3 step = heading.scale(speed);

        // вода, лава, огонь и магма на пути: жук их обходит (поворачивает заранее, у самой кромки стоит и разворачивается)
        if (!inFluid) {
            double side = random.nextBoolean() ? 1.0 : -1.0;
            if (hazardAhead(pos, a, HALF + 0.12)) {
                if (detour <= 0) {
                    desired = rotateAround(heading, n, side * (1.6 + random.nextDouble()));
                    detour = 20;
                }
                return;
            }
            if (detour <= 0 && hazardAhead(pos, a, HALF + 0.45)) {
                desired = rotateAround(heading, n, side * (1.0 + random.nextDouble() * 0.8));
                detour = 20;
            }
        }

        // край поверхности: обходим его кругом, брюхо поворачивается на боковую грань
        if (supportBox(pos.add(step), a) == null) {
            if (groundMode && a == Direction.DOWN && supporter == null && groundNext != null && groundNext.y < getY() - 0.5) {
                // по земле путь идёт вниз: спрыгивает, как чешуйница, а не сползает по боковой грани
                move(MoverType.SELF, step);
                setDeltaMovement(step.x, 0.0, step.z);
                fallTicks = 3;
                return;
            }
            if (tickCount - loneStart > 200) {
                loneStart = tickCount;
                loneTries = 0;
            }
            if (supporter == null && !following() && onLoneBlock(a) && ++loneTries >= tries(support, a, 2)) { // путь идёт по одному блоку: после нескольких попыток спрыгивает
                loneTries = 0;
                Vec3 off = vec(a).scale(-0.2).add(heading.scale(0.12));
                setDeltaMovement(off);
                airborne = 10;
                return;
            }
            wrap(pos, a, support, supporter, step);
            return;
        }
        // существо на пути: взбираемся на его хитбокс (убийца при этом кусает), на нижние грани не лезем
        LivingEntity ahead = livingIn(getBoundingBox().move(step).inflate(0.02));
        if (ahead != null && !ahead.getBoundingBox().equals(support)) { // на котором уже ползём, не считается
            Direction wall = dominantTangent(a, heading);
            if (wall == Direction.UP) {
                desired = rotateAround(heading, n, (random.nextBoolean() ? 1.0 : -1.0) * (1.2 + random.nextDouble()));
                return;
            }
            if (wall != null && ahead instanceof Beetle other && (other.riding || other.attach() != Direction.DOWN || a != Direction.DOWN)) { // куч из жуков не строим: на жука, который сам на стене или на ком-то, не лезем
                desired = rotateAround(heading, n, (random.nextBoolean() ? 1.0 : -1.0) * (1.2 + random.nextDouble()));
                return;
            }
            if (wall != null && level().getGameTime() < climbedUntil) { // на нас уже залезли: сами не лезем, обходим
                desired = rotateAround(heading, n, (random.nextBoolean() ? 1.0 : -1.0) * (1.2 + random.nextDouble()));
                return;
            }
            if (wall != null) {
                if (!(ahead instanceof Beetle)) bite(ahead);
                climbOnto(ahead, a, wall);
                return;
            }
        }
        // низкий уступ (тропинка рядом с травой, снег, ковёр: до двух пикселей) жук просто переступает, а не считает стеной
        if (supporter == null && !level().noCollision(this, getBoundingBox().move(step))) {
            for (double lift : new double[] {0.07, 0.13}) {
                Vec3 up = vec(a).scale(-lift);
                AABB raised = getBoundingBox().move(up);
                if (level().noCollision(this, raised) && level().noCollision(this, raised.move(step))) {
                    setPos(getX() + up.x, getY() + up.y, getZ() + up.z);
                    break;
                }
            }
        }
        Vec3 before = position();
        move(MoverType.SELF, step.add(vec(a).scale(press)));
        Vec3 moved = position().subtract(before);
        Vec3 along = moved.subtract(n.scale(moved.dot(n)));
        if (along.lengthSqr() > 1.6E-5 && along.dot(heading) < 0.0) { // сдвинуло назад (вытолкнуло из блока): курс по факту, чтобы не шёл задом
            heading = along.normalize();
            desired = heading;
        }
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
        if (blocked != null && groundMode && a == Direction.DOWN && supporter == null && groundNext != null && groundNext.y > getY() + 0.5
                && level().noCollision(this, getBoundingBox().move(0.0, 1.05, 0.0))) {
            // по земле путь идёт на блок выше: запрыгивает, как чешуйница
            setDeltaMovement(heading.x * 0.12, 0.42, heading.z * 0.12);
            airborne = 10;
            return;
        }
        if (blocked != null) {
            if (tickCount - wrapStart > 120) {
                wrapStart = tickCount;
                wrapCount = 0;
            }
            if (++wrapCount >= tries(support, a, 6) && supporter == null && !following()) { // мечется между стеной и полом: отпрыгивает от стены и не ищет стены 20 секунд
                wrapCount = 0;
                noWallUntil = tickCount + 400;
                Vec3 off = vec(a).scale(-0.12).add(vec(blocked).scale(-0.12));
                setDeltaMovement(off.x, 0.3, off.z);
                airborne = 12;
                return;
            }
            heading = vec(a).scale(-1.0);
            attachTo(blocked);
            turnTimer = 20 + random.nextInt(60);
        } else if (isKiller() && attackCooldown <= 0 && tickCount % 5 == 0) {
            LivingEntity touching = livingIn(getBoundingBox().inflate(0.08));
            if (touching != null) bite(touching);
        }
    }

    private boolean hazardAt(Vec3 p) {
        BlockPos bp = BlockPos.containing(p);
        if (!level().getFluidState(bp).isEmpty()) return true;
        BlockState state = level().getBlockState(bp);
        return state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.MAGMA_BLOCK);
    }

    /** Опасное место на расстоянии dist по курсу: в клетке впереди или в опоре под ней. */
    private boolean hazardAhead(Vec3 pos, Direction a, double dist) {
        Vec3 p = pos.add(heading.scale(dist));
        return hazardAt(p) || hazardAt(p.add(vec(a).scale(HALF + 0.1)));
    }

    /** Кошки рядом: жук убегает от ближайшей. */
    private void scanCats() {
        if (isKiller() && getTarget() != null) return; // убийца с целью кошек не боится
        List<Cat> cats = level().getEntitiesOfClass(Cat.class, getBoundingBox().inflate(7.0));
        if (cats.isEmpty()) return;
        Cat nearest = cats.get(0);
        for (Cat c : cats) {
            if (c.distanceToSqr(this) < nearest.distanceToSqr(this)) nearest = c;
        }
        fleeDir = position().subtract(nearest.position());
        fleeTicks = 40;
        restTimer = 0;
        if (task == Task.EATING || task == Task.BUILDING || task == Task.BURROWING || task == Task.RAIDING) task = Task.IDLE;
    }

    /** В воде и лаве жук плещется у поверхности (в лаве горит как обычно). */
    private void floatInFluid() {
        host = null;
        if (attach() != Direction.DOWN) entityData.set(ATTACH, Direction.DOWN);
        Vec3 n = new Vec3(0.0, 1.0, 0.0);
        if (tickCount % 20 == 0) {
            heading = rotateAround(Math.abs(heading.y) > 0.9 ? new Vec3(0.0, 0.0, -1.0) : new Vec3(heading.x, 0.0, heading.z).normalize(), n, (random.nextDouble() - 0.5) * 3.0);
            desired = heading;
        }
        double h = getFluidHeight(isInLava() ? FluidTags.LAVA : FluidTags.WATER);
        Vec3 d = getDeltaMovement();
        double dy = h > 0.15 ? Math.min(d.y + 0.04, 0.08) : d.y * 0.5 - 0.008;
        Vec3 drift = new Vec3(heading.x, 0.0, heading.z).scale(0.02);
        d = new Vec3(d.x * 0.8 + drift.x, dy, d.z * 0.8 + drift.z);
        move(MoverType.SELF, d);
        setDeltaMovement(d);
        if (isInWater() && tickCount % 4 == 0 && level() instanceof net.minecraft.server.level.ServerLevel server) {
            server.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.15, getZ(), 3, 0.12, 0.02, 0.12, 0.0);
        }
    }

    /** Из воды жук выбирается по ближайшей стене рядом (берег, стенка): прижимается к ней и ползёт вверх. */
    private boolean climbOutOfFluid(Vec3 pos) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (supportBox(pos, d) != null) {
                attachTo(d);
                heading = new Vec3(0.0, 1.0, 0.0);
                desired = heading;
                return true;
            }
        }
        return false;
    }

    /** Подтягивает курс к желаемому: жук может развернуться на месте. */
    private void turnHeading(Vec3 n) {
        Vec3 h = heading.subtract(n.scale(heading.dot(n)));
        heading = h.lengthSqr() > 1.0E-6 ? h.normalize() : anyTangent(n);
        Vec3 d = desired.subtract(n.scale(desired.dot(n)));
        if (d.lengthSqr() < 1.0E-6) return;
        d = d.normalize();
        double angle = Math.atan2(n.dot(heading.cross(d)), heading.dot(d));
        double max = isKiller() ? 0.9 : 0.6; // разворачивается на месте, без дуг (быстро, но не мгновенно)
        heading = rotateAround(heading, n, Mth.clamp(angle, -max, max));
    }

    /** Запоминает смену грани: следующие полблока жук идёт прямо вдоль новой грани (см. {@link #settling}). */
    private void markFace(Direction newAttach) {
        faceEntry = position();
        faceTick = tickCount;
        faceAttach = newAttach;
    }

    /** Жук только что перешёл на грань и ещё не прошёл по ней полблока (не дольше 2 секунд): курс не трогаем, маршрут не строим. */
    private boolean settling(Direction a) {
        return a == faceAttach && tickCount - faceTick < 40 && position().distanceToSqr(faceEntry) < 0.25;
    }

    private void attachTo(Direction d) {
        entityData.set(ATTACH, d);
        Vec3 n = vec(d);
        Vec3 h = heading.subtract(n.scale(heading.dot(n)));
        heading = h.lengthSqr() < 1.0E-4 ? anyTangent(n) : h.normalize();
        desired = heading;
        markFace(d);
        desired = heading;
    }

    private void fall() {
        fallTicks++;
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
    private void wrap(Vec3 center, Direction a, AABB support, Entity supporter, Vec3 step) {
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
        if (supporter != null && out == Direction.DOWN) {
            // нижняя грань существа: на неё не заходим, жук соскальзывает
            host = null;
            noStick = 100;
            airborne = 10;
            return;
        }
        double edge = out.getAxisDirection() == Direction.AxisDirection.POSITIVE ? support.max(out.getAxis()) : support.min(out.getAxis());
        double plane = a.getAxisDirection() == Direction.AxisDirection.POSITIVE ? support.min(a.getAxis()) : support.max(a.getAxis());
        Vec3 np = withCoord(center, out.getAxis(), edge + out.getAxisDirection().getStep() * (HALF + 0.01));
        np = withCoord(np, a.getAxis(), plane + a.getAxisDirection().getStep() * 0.05);
        Vec3 feet = new Vec3(np.x, np.y - HALF, np.z);
        if (!canPlaceAt(feet)) { // за краем твёрдый блок: сквозь него не пройти, разворачиваемся дугой
            desired = rotateAround(heading, vec(a), (random.nextBoolean() ? 1.0 : -1.0) * 2.0);
            return;
        }
        if (tickCount - wrapStart > 120) {
            wrapStart = tickCount;
            wrapCount = 0;
        }
        if (++wrapCount >= tries(support, a, 4) && supporter == null && !following()) { // ходит кругами с грани на грань: спрыгивает в сторону дела
            wrapCount = 0;
            Vec3 toward = heading;
            LivingEntity t = getTarget();
            if (t != null) toward = t.position().subtract(position());
            else if (goal != null) toward = Vec3.atCenterOf(goal).subtract(position());
            toward = new Vec3(toward.x, 0.0, toward.z);
            toward = toward.lengthSqr() > 1.0E-4 ? toward.normalize().scale(0.18) : Vec3.ZERO;
            setDeltaMovement(toward.x, 0.3, toward.z);
            airborne = 12;
            return;
        }
        Vec3 oldNormal = vec(a);
        setPos(feet.x, feet.y, feet.z);
        heading = oldNormal;
        desired = heading;
        entityData.set(ATTACH, out.getOpposite());
        markFace(out.getOpposite());
        turnTimer = 20 + random.nextInt(60);
    }

    /** Взбирается на чужой хитбокс: прижимается к его боковой грани (или верху) и ползёт вверх. Цепляется только за не-жуков. */
    private void climbOnto(LivingEntity target, Direction a, Direction wall) {
        AABB box = target.getBoundingBox();
        Vec3 center = position().add(0.0, HALF, 0.0);
        double face = wall.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box.min(wall.getAxis()) : box.max(wall.getAxis());
        Vec3 np = withCoord(center, wall.getAxis(), face - wall.getAxisDirection().getStep() * (HALF + 0.01));
        Vec3 feet = new Vec3(np.x, np.y - HALF, np.z);
        if (!canPlaceAt(feet)) { // за существом твёрдый блок: взбираться некуда
            desired = rotateAround(heading, vec(a), (random.nextBoolean() ? 1.0 : -1.0) * 1.5);
            return;
        }
        if (target instanceof Beetle under) under.climbedUntil = level().getGameTime() + 10;
        setPos(feet.x, feet.y, feet.z);
        heading = vec(a).scale(-1.0);
        desired = heading;
        entityData.set(ATTACH, wall);
        turnTimer = 20 + random.nextInt(60);
        if (!(target instanceof Beetle) && noStick <= 0) stick(target);
    }

    /** Прилипает к существу: едет вместе с ним, отлипает сам через 5–20 секунд, от удара или от прыжка игрока. */
    private void stick(Entity target) {
        host = target;
        hostLast = target.position();
        stickTimer = 100 + random.nextInt(300);
    }

    private void bite(LivingEntity target) {
        if (!isKiller() || attackCooldown > 0 || !isPrey(target)) return;
        attackCooldown = 20;
        Vec3 motion = target.getDeltaMovement();
        target.hurt(damageSources().mobAttack(this), 1.0F);
        target.setDeltaMovement(motion); // укус не отбрасывает
        target.hurtMarked = false;
        playSound(SoundEvents.FOX_BITE, 0.7F, 1.9F); // быстрый укус
    }

    // ---------------------------------------------------------------- дела на месте (ест, строит, зарывается)

    /** Раз в тик, пока жук стоит на месте. */
    private void onRest() {
        if (!(level() instanceof net.minecraft.server.level.ServerLevel server)) return;
        switch (task) {
            case EATING -> {
                if (restTimer % 10 == 0) {
                    BlockState leaf = server.getBlockState(supportPos(attach()));
                    if (!isLeaf(leaf)) leaf = Blocks.OAK_LEAVES.defaultBlockState();
                    server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, leaf), getX(), getY() + 0.15, getZ(), 5, 0.1, 0.05, 0.1, 0.03);
                    playSound(SoundEvents.GENERIC_EAT, 0.5F, 1.1F + random.nextFloat() * 0.3F); // чавкает
                }
                if (restTimer == 0) finishEating();
            }
            case BUILDING -> {
                BlockState log = goal == null ? Blocks.AIR.defaultBlockState() : server.getBlockState(goal);
                if (!EatenLogs.isNaturalLog(log)) { // бревно убрали
                    task = Task.IDLE;
                    goal = null;
                    restTimer = 0;
                    return;
                }
                if (restTimer % 20 == 0) {
                    server.playSound(null, getX(), getY(), getZ(), log.getSoundType().getHitSound(), SoundSource.BLOCKS, 0.8F, 0.8F + random.nextFloat() * 0.4F);
                }
                if (restTimer % 5 == 0) {
                    server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, log), getX(), getY() + 0.1, getZ(), 4, 0.1, 0.1, 0.1, 0.02);
                }
                if (restTimer == 0) finishBuilding(server);
            }
            case RAIDING -> {
                if (restTimer == 0) raidPulse(server);
            }
            case BURROWING -> {
                if (restTimer == 0) {
                    task = Task.IDLE;
                    if (getTarget() == null) burrow();
                }
            }
            default -> {}
        }
    }

    /** Выбирает курс: убийца идёт на цель зигзагом; обычный жук занят делом (листва, дом, дерево) или бродит, останавливаясь отдохнуть. */
    private void steer(Vec3 center, Direction a) {
        Vec3 n = vec(a);
        groundMode = false;
        if (tickCount % 10 == 0 && task != Task.IDLE && goal != null && !goalStillValid()) {
            // цель дела исчезла или поменялась (песок заняли, листву сломали, еду подобрали…): бросаем её и сразу ищем новую
            task = Task.IDLE;
            goal = null;
            groundPath = null;
            wps.clear();
            path = new ArrayList<>();
            pathGoal = null;
            planTimer = 1;
            return;
        }
        if (settling(a) && !following()) return; // после смены грани идёт прямо, пока не пройдёт полблока (предложение Синса)
        if (fleeTicks > 0) {
            fleeTicks--;
            Vec3 away = fleeDir.subtract(n.scale(fleeDir.dot(n)));
            if (away.lengthSqr() > 1.0E-4) desired = away.normalize();
            return;
        }
        if (detour > 0) {
            detour--;
            return;
        }
        LivingEntity target = isKiller() ? getTarget() : null;
        if (isKiller()) {
            if (target != null) {
                lastTarget = target;
                lastTargetSeen = tickCount;
            } else if (lastTarget != null) { // цель потеряна проверками целей: помним её ещё 10 секунд
                if (lastTarget.isAlive() && isPrey(lastTarget) && tickCount - lastTargetSeen < 200 && distanceToSqr(lastTarget) < 40.0 * 40.0) {
                    setTarget(lastTarget);
                    target = lastTarget;
                } else {
                    lastTarget = null;
                }
            }
        }
        if (target != null && isKiller() && !isPrey(target)) { // цель стала неподходящей (режим игры сменили и т. п.)
            setTarget(null);
            lastTarget = null;
            target = null;
        }
        if (target != null && isKiller() && task == Task.IDLE && --foodCheck <= 0) { // и с целью раз в 2 секунды смотрит, нет ли еды или мёда
            foodCheck = 40;
            planFood();
        }
        if (foodTask()) target = null; // еда и мёд важнее цели: цель не сбрасывается, но жук сначала идёт есть
        if (jumpCooldown > 0) jumpCooldown--;
        if (target != null && isKiller() && a == Direction.DOWN && jumpCooldown <= 0 && airborne <= 0) {
            double up = target.getY() - getY();
            double dx = target.getX() - getX();
            double dz = target.getZ() - getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (up > 0.9 && up < 6.0 && dist < 4.0) { // цель в воздухе над жуком (пчела): прыгает за ней
                double vy = Mth.clamp(Math.sqrt(0.08 * (up + 0.6)) * 1.1, 0.3, 0.65);
                double vh = Math.min(0.35, dist * 0.1 + 0.03);
                Vec3 flatDir = dist > 1.0E-3 ? new Vec3(dx / dist, 0.0, dz / dist) : Vec3.ZERO;
                setDeltaMovement(flatDir.x * vh, vy, flatDir.z * vh);
                airborne = 26;
                jumpCooldown = 30;
                return;
            }
        }
        if (target != null && (target.isInWater() || target.isInLava())) { // цель в воде или лаве: теряет её
            setTarget(null);
            lastTarget = null;
            target = null;
        }
        if (target != null && target.isAlive()) {
            Vec3 head = target.getEyePosition();
            Vec3 to = head.subtract(center);
            Vec3 ground = groundRoute(center, a, target.blockPosition());
            if (ground != null) { // по земле — как чешуйница: ванильный путь
                desired = ground;
                return;
            }
            { // идёт по рассчитанному маршруту (на стене, потолке и полу), а не «напрямую» (иначе мечется между плоскостями)
                Vec3 routed = route(center, a, BlockPos.containing(head)); // курс на голову цели
                boolean failed = pathFailed;
                pathFailed = false; // проверка замурованности — один раз на каждый неудачный расчёт маршрута
                if (failed && isSealed(target)) { // цель замурована со всех сторон: меняет цель
                    sealedTarget = target;
                    sealedUntil = tickCount + retryDelay(target.position());
                    setTarget(null);
                    lastTarget = null;
                    return;
                }
                if (routed != null) {
                    desired = routed;
                    return;
                }
            }
            Vec3 flat = to.subtract(n.scale(to.dot(n)));
            if (flat.lengthSqr() > 0.01) {
                double swing = ((tickCount / 5) % 2 == 0 ? 1.0 : -1.0) * 0.8; // петляет: ±45°
                desired = rotateAround(flat.normalize(), n.scale(-1.0), swing);
                return;
            }
            return; // цель прямо над или под жуком: ждёт, а не уходит бродить
        }
        // дела: листва (нужно оказаться на ней), бревно для дома (на нём), своё бревно, песок
        if (task == Task.TO_LEAVES && isLeaf(level().getBlockState(supportPos(a)))) {
            startEating(EAT_TICKS);
            return;
        }
        if (task == Task.TO_TREE) {
            BlockPos under = supportPos(a);
            if (EatenLogs.isNaturalLog(level().getBlockState(under)) && logHeight(under) >= MIN_LOG_HEIGHT) {
                task = Task.BUILDING;
                goal = under;
                restTimer = BUILD_TICKS;
                return;
            }
        }
        if (task == Task.TO_MATE && goal != null && (center.distanceToSqr(Vec3.atCenterOf(goal)) < MATE_NEAR * MATE_NEAR || taskTicks > 300)) {
            task = Task.IDLE;
            goal = null;
            planTimer = 20;
            return;
        }
        if (task == Task.TO_SAND && onSand() && supportPos(a).equals(goal)) { // зарывается только в выбранный песок, а не в любой по пути
            task = Task.BURROWING;
            restTimer = 20 + random.nextInt(40);
            return;
        }
        if (task == Task.TO_HOME && goal != null && supportPos(a).equals(goal)) {
            // на грани своего бревна: заходит, только когда доберётся до середины грани
            Vec3 faceCenter = Vec3.atCenterOf(goal).add(vec(a.getOpposite()).scale(0.5));
            Vec3 toCenter = faceCenter.subtract(center);
            Vec3 flatC = toCenter.subtract(n.scale(toCenter.dot(n)));
            if (flatC.length() < 0.08) {
                arrive();
                return;
            }
            desired = flatC.normalize();
            if (flatC.length() < 0.3) heading = desired; // вблизи не кружит
            return;
        }
        if (task == Task.TO_FOOD && eatNearbyFood()) return;
        if (task == Task.TO_CHEST && goal != null && supportPos(a).equals(goal)) {
            enterChest();
            return;
        }
        if (task == Task.TO_HIVE && goal != null && (supportPos(a).equals(goal) || center.distanceTo(Vec3.atCenterOf(goal)) < 1.0)) {
            task = Task.RAIDING;
            restTimer = 20;
            return;
        }
        if (task != Task.IDLE && goal != null) {
            Vec3 to = Vec3.atCenterOf(goal).subtract(center);
            if (++taskTicks > 3000) {
                if (task == Task.TO_TREE) failed = goal;
                task = Task.IDLE;
                goal = null;
                planTimer = 400;
            } else {
                Vec3 ground = task == Task.TO_MATE || !isLogLike(goal) ? groundRoute(center, a, goal) : null;
                if (ground != null) { // по земле — как чешуйница: ванильный путь, лазанье только у самой цели
                    desired = ground;
                    return;
                }
                Vec3 routed = route(center, a, goal);
                boolean failedGoal = pathFailed;
                pathFailed = false;
                if (failedGoal) { // и для любых дел (еда, сородич): та же задержка перед повторной попыткой // до грани блока-цели не дойти (закрыт или открытая часть не на нашем пути): ищем другую цель
                    markUnreachable(goal);
                    if (task == Task.TO_TREE) failed = goal;
                    task = Task.IDLE;
                    goal = null;
                    planTimer = 20;
                    return;
                }
                if (routed != null) {
                    desired = routed;
                    return;
                }
                Vec3 flat = to.subtract(n.scale(to.dot(n)));
                if (task == Task.TO_FOOD && flat.lengthSqr() < 0.09) { // добрался, а еды уже нет
                    task = Task.IDLE;
                    goal = null;
                } else if (flat.lengthSqr() > 0.01) {
                    desired = flat.normalize();
                    return;
                }
            }
        } else if (task == Task.IDLE && --planTimer <= 0) {
            plan();
            if (restTimer > 0) return;
        }
        if (--turnTimer > 0) return;
        if (isKiller()) {
            turnTimer = 8 + random.nextInt(14);
            if (random.nextFloat() < 0.4F) {
                restTimer = 30 + random.nextInt(120); // убийца тоже умеет стоять на месте
                return;
            }
            desired = rotateAround(heading, n, (random.nextDouble() - 0.5) * 2.2);
        } else {
            turnTimer = 20 + random.nextInt(60);
            if (random.nextFloat() < 0.5F) {
                restTimer = 40 + random.nextInt(160); // жуки не ползают без остановки
                return;
            }
            Vec3 wanted = null;
            if (a.getAxis() != Direction.Axis.Y) {
                if (random.nextFloat() < 0.7F) wanted = new Vec3(0.0, 1.0, 0.0); // на стене тянется к потолку
            } else if (a == Direction.DOWN && tickCount >= noWallUntil && random.nextFloat() < 0.6F) {
                wanted = findWall(); // на полу ищет стену, чтобы забраться
            }
            desired = wanted != null ? wanted : rotateAround(heading, n, (random.nextDouble() - 0.5) * 3.2);
            if (a.getAxis() != Direction.Axis.Y && desired.y < -0.3) desired = new Vec3(desired.x, -desired.y, desired.z).normalize(); // со стены вниз не спускается
        }
    }

    // ---------------------------------------------------------------- маршрут по поверхностям (несколько точек вместо «напрямую»)

    /** Состояние жука для поиска пути: клетка воздуха, в которой лежит жук, и сторона, куда прижато брюхо (опора — соседний блок на этой стороне). */
    private record Surf(BlockPos cell, Direction a) {
        BlockPos support() {
            return cell.relative(a);
        }
    }

    private boolean solidAt(BlockPos p) {
        return !level().getBlockState(p).getCollisionShape(level(), p, net.minecraft.world.phys.shapes.CollisionContext.of(this)).isEmpty();
    }

    /** В клетке жук поместится: загружена, пуста, без жидкости и огня. */
    private boolean freeAt(BlockPos p) {
        if (!level().hasChunkAt(p)) return false;
        BlockState state = level().getBlockState(p);
        return state.getCollisionShape(level(), p, net.minecraft.world.phys.shapes.CollisionContext.of(this)).isEmpty() && state.getFluidState().isEmpty() && !state.is(BlockTags.FIRE);
    }

    /** Опорой подходит твёрдый блок без магмы. */
    private boolean supportAt(BlockPos p) {
        return level().hasChunkAt(p) && solidAt(p) && !level().getBlockState(p).is(Blocks.MAGMA_BLOCK);
    }

    private void addNeighbours(Surf s, List<Surf> out) {
        for (Direction t : Direction.values()) {
            if (t.getAxis() == s.a().getAxis()) continue;
            BlockPos next = s.cell().relative(t);
            if (solidAt(next)) {
                // стена впереди: переходим на неё (брюхо к стене), клетка та же
                if (supportAt(next)) out.add(new Surf(s.cell(), t));
            } else if (freeAt(next)) {
                if (supportAt(next.relative(s.a()))) {
                    out.add(new Surf(next, s.a())); // ровная поверхность дальше
                } else {
                    // край: огибаем его, брюхо поворачивается на боковую грань блока под нами
                    BlockPos around = next.relative(s.a());
                    if (freeAt(around)) out.add(new Surf(around, t.getOpposite()));
                }
            }
        }
    }

    /** Нужно ли считать цель достигнутой в состоянии {@code s}: опора — сам блок цели или клетка жука рядом с ней. */
    private boolean atGoal(Surf s, BlockPos goal) {
        if (s.support().equals(goal)) return true;
        if (solidAt(goal)) return false; // цель — блок: дойти значит встать на его грань, «рядом» не считается
        return Math.max(Math.abs(s.cell().getX() - goal.getX()), Math.max(Math.abs(s.cell().getY() - goal.getY()), Math.abs(s.cell().getZ() - goal.getZ()))) <= 1;
    }

    /** A* по состояниям поверхности: до 1500 раскрытых состояний. Пустой список — пути нет. */
    private List<Surf> findPath(Surf start, BlockPos goal) {
        record Entry(Surf s, int g, int f) {}
        PriorityQueue<Entry> open = new PriorityQueue<>((x, y) -> Integer.compare(x.f(), y.f()));
        Map<Surf, Surf> from = new HashMap<>();
        Map<Surf, Integer> best = new HashMap<>();
        best.put(start, 0);
        open.add(new Entry(start, 0, start.cell().distManhattan(goal)));
        List<Surf> nb = new ArrayList<>(8);
        int expanded = 0;
        Surf closest = start; // ближайшая к цели достижимая поверхность: если до самой цели пути нет, идём к ней
        int closestH = start.cell().distManhattan(goal);
        while (!open.isEmpty() && expanded++ < 1500) {
            Entry e = open.poll();
            if (e.g() > best.getOrDefault(e.s(), Integer.MAX_VALUE)) continue;
            if (atGoal(e.s(), goal)) return unwind(from, e.s());
            int h = e.s().cell().distManhattan(goal);
            if (h < closestH) {
                closestH = h;
                closest = e.s();
            }
            nb.clear();
            addNeighbours(e.s(), nb);
            for (Surf n : nb) {
                int g = e.g() + 1;
                if (g < best.getOrDefault(n, Integer.MAX_VALUE)) {
                    best.put(n, g);
                    from.put(n, e.s());
                    open.add(new Entry(n, g, g + n.cell().distManhattan(goal)));
                }
            }
        }
        // нужная грань недоступна: другая подходящая — ближайшая к цели из достижимых (если она ближе, чем сам жук)
        return closest.equals(start) ? List.of() : unwind(from, closest);
    }

    private static List<Surf> unwind(Map<Surf, Surf> from, Surf end) {
        List<Surf> result = new ArrayList<>();
        for (Surf at = end; at != null; at = from.get(at)) result.add(at);
        Collections.reverse(result);
        return result;
    }

    /**
     * Курс к цели по маршруту из нескольких точек: жук на стене или потолке идёт по цепочке поверхностей (вверх по стволу, через край, по
     * кроне), а не «напрямую» по текущей плоскости, где лучший курс в каждой плоскости свой и жук мечется (идея другого разработчика).
     * Маршрут считается редко (не чаще раза в 10 тиков, при смене цели или раз в 5 секунд) и хранится. Возвращает null, если пути нет
     * или цель уже рядом: тогда остаётся прежнее поведение.
     */
    private Vec3 route(Vec3 center, Direction a, BlockPos goalPos) {
        boolean replan = pathGoal == null || pathGoal.distManhattan(goalPos) > 2 || wps.isEmpty();
        if (!replan) {
            // точки проходятся строго по порядку: следующая берётся, только когда жук дошёл до текущей (или уже перешёл на её грань дальше)
            while (wpIndex < wps.size() && wpKind.get(wpIndex) != 2) {
                Vec3 wp = wps.get(wpIndex);
                double d2 = center.distanceToSqr(wp);
                if (d2 < 0.04 || d2 < 0.25 && passed(center, wpIndex)) {
                    wpIndex++;
                    continue;
                }
                if (wpAttach.get(wpIndex) != a) {
                    Direction before = wpIndex > 0 ? wpAttach.get(wpIndex - 1) : path.get(wpOwner.get(wpIndex)).a();
                    if (before == a) break; // точка уже на следующей грани: жук ещё не перешёл, ведём его к стыку (см. ниже)
                    int skip = -1; // грань сменилась раньше точки (угол обошёл чуть в стороне): берём точку на новой грани
                    for (int j = wpIndex + 1; j < Math.min(wps.size(), wpIndex + 3); j++) {
                        if (wpKind.get(j) != 2 && wpAttach.get(j) == a) {
                            skip = j;
                            break;
                        }
                    }
                    if (skip < 0) {
                        replan = true; // сошёл с маршрута на чужую грань
                        break;
                    }
                    wpIndex = skip;
                    continue;
                }
                break;
            }
            if (!replan && wpIndex < wps.size() && wpKind.get(wpIndex) != 2) {
                int owner = wpOwner.get(wpIndex);
                if (owner + 1 < path.size()) { // грань пути стала недоступна (блок сломали или поставили): ищем путь заново
                    Surf step = path.get(owner + 1);
                    if (!freeAt(step.cell()) || !supportAt(step.support())) {
                        replan = true;
                        pathTick = Math.min(pathTick, tickCount - 10);
                    }
                }
                if (center.distanceToSqr(wps.get(wpIndex)) > 3.0 * 3.0) replan = true; // унесло далеко от маршрута
            }
            if (!replan && (wpIndex >= wps.size() || wpKind.get(wpIndex) == 2)
                    && (path.isEmpty() || !atGoal(path.get(path.size() - 1), goalPos) || center.distanceToSqr(Vec3.atCenterOf(goalPos)) > 3.0 * 3.0)) {
                replan = true; // дошли до конца запасного пути, а цели нет (или ушли от неё): ищем дальше
            }
        }
        if (replan && tickCount - pathTick >= 10) {
            Surf cur = new Surf(BlockPos.containing(center), a);
            pathTick = tickCount;
            pathGoal = goalPos.immutable();
            path = supportAt(cur.support()) ? findPath(cur, goalPos) : List.of();
            pathFailed = path.isEmpty() || !atGoal(path.get(path.size() - 1), goalPos);
            if (path.isEmpty()) pathTick = tickCount + 30; // пути нет: следующая попытка не раньше чем через 40 тиков
            buildWaypoints(goalPos);
            wpIndex = 0;
            if (Config.debugBeetlePaths() && !level().isClientSide) sendPath(center);
        } else if (replan) {
            return null;
        }
        if (wpIndex >= wps.size() || wpKind.get(wpIndex) == 2) return null; // маршрут пройден: дальше прямо к цели
        Vec3 n = vec(a);
        if (wpAttach.get(wpIndex) != a) {
            // переход на другую грань ещё не случился: идём прямо в стену (у внутреннего угла) или за край (у внешнего), пока жук не перейдёт
            int owner = wpOwner.get(wpIndex);
            if (owner + 1 < path.size()) {
                Surf from = path.get(owner);
                Surf to = path.get(owner + 1);
                Vec3 t = to.cell().equals(from.cell()) ? vec(to.a()) : vec(to.a()).scale(-1.0);
                t = t.subtract(n.scale(t.dot(n)));
                if (t.lengthSqr() > 1.0E-4) {
                    routeTick = tickCount;
                    return t.normalize();
                }
            }
        }
        Vec3 d = wps.get(wpIndex).subtract(center);
        d = d.subtract(n.scale(d.dot(n)));
        if (d.lengthSqr() < 1.0E-4) return null;
        routeTick = tickCount;
        return d.normalize();
    }

    /** Жук уже прошёл точку {@code i} вдоль отрезка от предыдущей точки (не кружит вокруг неё, если чуть промахнулся). */
    private boolean passed(Vec3 center, int i) {
        Vec3 from = i > 0 ? wps.get(i - 1) : position();
        Vec3 seg = wps.get(i).subtract(from);
        return seg.lengthSqr() > 1.0E-4 && center.subtract(wps.get(i)).dot(seg) > 0.0;
    }

    /** Жук сейчас идёт по маршруту. */
    private boolean following() {
        return tickCount - routeTick <= 2;
    }

    private boolean isSealedOff(LivingEntity e) {
        return e == sealedTarget && tickCount < sealedUntil;
    }

    /**
     * Цель замурована блоками со всех сторон: заливка по свободным клеткам от ног цели упирается в стены (не больше 64 клеток), и жука в
     * этом пространстве нет. Считается только когда маршрут до цели не нашёлся.
     */
    private boolean isSealed(LivingEntity target) {
        BlockPos startPos = target.blockPosition();
        if (!freeAt(startPos)) startPos = BlockPos.containing(target.getEyePosition());
        if (!freeAt(startPos)) return true;
        BlockPos me = blockPosition();
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
        seen.add(startPos);
        queue.add(startPos);
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            if (p.equals(me)) return false;
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                if (seen.contains(q) || !freeAt(q)) continue;
                if (seen.size() >= 64) return false; // пространство большое: не замурована
                seen.add(q);
                queue.add(q);
            }
        }
        return true;
    }

    /** Центр жука, прижатого брюхом к опоре состояния {@code s}. */
    private static Vec3 bellyCenter(Surf s) {
        return Vec3.atCenterOf(s.cell()).add(vec(s.a()).scale(0.5 - HALF));
    }

    /**
     * Строит точки маршрута: центр клетки каждого следующего состояния и, на стыках граней, угол блока (край, который надо огибать,
     * или линия стыка со стеной). Углы уточняют путь: жук идёт к самому краю, а не срезает его.
     */
    private void buildWaypoints(BlockPos goalPos) {
        wps = new ArrayList<>();
        wpKind = new ArrayList<>();
        wpOwner = new ArrayList<>();
        wpAttach = new ArrayList<>();
        for (int i = 0; i + 1 < path.size(); i++) {
            Surf cur = path.get(i);
            Surf next = path.get(i + 1);
            if (next.a() != cur.a()) {
                Vec3 c = bellyCenter(cur);
                Direction t = next.cell().equals(cur.cell()) ? next.a() : next.a().getOpposite();
                // угол на равном расстоянии (HALF) от плоскостей обеих граней: у внутреннего угла со стеной внутрь, у края блока наружу
                wps.add(c.add(vec(t).scale(next.cell().equals(cur.cell()) ? 0.5 - HALF : 0.5 + HALF)));
                wpKind.add(1);
                wpOwner.add(i);
                wpAttach.add(cur.a());
            }
            wps.add(bellyCenter(next));
            wpKind.add(0);
            wpOwner.add(i);
            wpAttach.add(next.a());
        }
        if (!path.isEmpty()) {
            // цель-блок: точка на его грани, где жук окажется (а не в середине блока); иначе центр клетки цели
            wps.add(solidAt(goalPos) ? bellyCenter(path.get(path.size() - 1)) : Vec3.atCenterOf(goalPos));
            wpKind.add(2);
            wpOwner.add(path.size() - 1);
            wpAttach.add(path.get(path.size() - 1).a());
        }
    }

    /** Отладка: отправляет точки маршрута игрокам рядом (рисует {@code client/BeetlePathDebug}, включается настройкой). */
    private void sendPath(Vec3 center) {
        List<Float> xyz = new ArrayList<>((wps.size() + 1) * 3);
        List<Integer> kinds = new ArrayList<>(wps.size() + 1);
        xyz.add((float) center.x);
        xyz.add((float) center.y);
        xyz.add((float) center.z);
        kinds.add(0);
        for (int i = 0; i < wps.size(); i++) {
            Vec3 p = wps.get(i);
            xyz.add((float) p.x);
            xyz.add((float) p.y);
            xyz.add((float) p.z);
            kinds.add(wpKind.get(i));
        }
        PacketDistributor.sendToPlayersTrackingEntity(this, new BeetlePathPayload(getId(), xyz, kinds));
    }

    /** Направление к ближайшей стене в пяти блоках по горизонтали (случайное из найденных) или null. */
    private Vec3 findWall() {
        List<Vec3> found = new ArrayList<>();
        BlockPos base = blockPosition();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 1; i <= 5; i++) {
                BlockPos p = base.relative(d, i);
                if (!level().getBlockState(p).getCollisionShape(level(), p, net.minecraft.world.phys.shapes.CollisionContext.of(this)).isEmpty()) {
                    found.add(vec(d));
                    break;
                }
            }
        }
        return found.isEmpty() ? null : found.get(random.nextInt(found.size()));
    }

    private static boolean isSand(BlockState state) {
        return state.is(Blocks.SAND) || state.is(Blocks.RED_SAND);
    }

    private boolean onSand() {
        return host == null && isSand(level().getBlockState(supportPos(attach()))); // любая грань блока песка
    }

    /** Жук-убийца зарывается в песок: песок под ним становится «подозрительным» (BuriedBeetleSandBlock), жук прячется в нём. */
    private void burrow() {
        BlockPos below = supportPos(attach());
        BlockState state = level().getBlockState(below);
        if (!isSand(state) || !(level() instanceof net.minecraft.server.level.ServerLevel server)) {
            planTimer = 1; // песок уже заняли: сразу ищет другой
            return;
        }
        server.setBlock(below, (state.is(Blocks.RED_SAND) ? ModBlocks.BURIED_BEETLE_RED_SAND : ModBlocks.BURIED_BEETLE_SAND).get().defaultBlockState(), 3);
        com.sinscold.newfishing.block.BuriedBeetleSandBlock.burst(server, below);
        discard();
    }

    // ---------------------------------------------------------------- жизненный цикл

    private static boolean isLeaf(BlockState state) {
        return state.is(Blocks.OAK_LEAVES) || state.is(Blocks.ACACIA_LEAVES) || state.is(Blocks.JUNGLE_LEAVES);
    }

    private void startTask(Task newTask, BlockPos target) {
        task = newTask;
        goal = target;
        taskTicks = 0;
    }

    /** Сколько брёвен ствола под этим бревном (высота над землёй). */
    private int logHeight(BlockPos pos) {
        int h = 0;
        BlockPos p = pos;
        while (h < 16 && level().getBlockState(p.below()).is(BlockTags.LOGS)) {
            p = p.below();
            h++;
        }
        return h;
    }

    private void abandonHome() {
        home = null;
        trips = 0;
        fed = false;
    }

    /** Раз в 5–10 секунд (пока жук свободен): без дома ищет дерево, с домом и голодный — листву, сытый — идёт домой; убийца без цели ищет песок. */
    /** Еда для жука-убийцы: предметы на земле, сундук с едой (пока не сыт), улей с мёдом. Нашлась — задача начата. */
    private boolean planFood() {
        if (level().getGameTime() < fullUntil) return false;
        List<ItemEntity> items = level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(12.0, 4.0, 12.0),
                e -> isFood(e.getItem()) && !isUnreachable(e.blockPosition()));
        if (!items.isEmpty()) {
            ItemEntity nearestItem = items.get(0);
            for (ItemEntity e : items) {
                if (e.distanceToSqr(this) < nearestItem.distanceToSqr(this)) nearestItem = e;
            }
            startTask(Task.TO_FOOD, nearestItem.blockPosition());
            return true;
        }
        BlockPos chest = findNearest(blockPosition(), 12, 4, 4, (p, st) -> (st.is(Blocks.CHEST) || st.is(Blocks.TRAPPED_CHEST))
                && level().getBlockEntity(p) instanceof ChestBlockEntity c && hasFood(c));
        if (chest != null) {
            startTask(Task.TO_CHEST, chest);
            return true;
        }
        BlockPos hive = findNearest(blockPosition(), 16, 6, 6, (p, st) -> st.is(BlockTags.BEEHIVES) && st.hasProperty(BeehiveBlock.HONEY_LEVEL)
                && st.getValue(BeehiveBlock.HONEY_LEVEL) > 0);
        if (hive != null) {
            startTask(Task.TO_HIVE, hive);
            return true;
        }
        return false;
    }

    /** Песок, рядом с которым (или на котором) растёт кактус или мёртвый куст: туда жуки-убийцы закапываются охотнее всего. */
    private boolean sandByPlant(BlockPos p, BlockState st) {
        if (!isSand(st)) return false;
        BlockState above = level().getBlockState(p.above());
        if (above.is(Blocks.DEAD_BUSH)) return true;
        if (!above.isAir()) return false;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState plant = level().getBlockState(p.relative(d).above());
            if (plant.is(Blocks.CACTUS) || plant.is(Blocks.DEAD_BUSH)) return true;
        }
        return false;
    }

    private void plan() {
        planTimer = 100 + random.nextInt(100);
        if (!(level() instanceof net.minecraft.server.level.ServerLevel server)) return;
        if (isKiller()) {
            if (planFood()) return; // приоритет 1: еда и мёд
            if (getTarget() != null) return; // приоритет 2: цель
            // приоритет 3: закопаться (на месте, только если здесь песок не хуже лучшего рядом)
            // без цели жуки-убийцы держатся вместе: идут к ближайшему сородичу, потом ищут песок рядом с ним, под мёртвым кустом им нравится больше
            BlockPos around = blockPosition();
            double bestMate = Double.MAX_VALUE;
            for (Beetle mate : level().getEntitiesOfClass(Beetle.class, getBoundingBox().inflate(24.0), b -> b != this && b.isKiller() && b.isAlive())) {
                double d = mate.distanceToSqr(this);
                if (d < bestMate) {
                    bestMate = d;
                    around = mate.blockPosition();
                }
            }
            if (bestMate != Double.MAX_VALUE && bestMate > MATE_FAR * MATE_FAR) {
                startTask(Task.TO_MATE, around);
                planTimer = 60;
                return;
            }
            // закопавшихся сородичей (песок с жуком) тоже считаем: те, кто не нашёл куста, зарываются рядом с ними
            BlockPos buriedMate = findNearest(blockPosition(), 16, 4, 4, (p, st) -> st.getBlock() instanceof com.sinscold.newfishing.block.BuriedBeetleSandBlock);
            if (buriedMate != null && (bestMate == Double.MAX_VALUE || buriedMate.distSqr(blockPosition()) < bestMate)) around = buriedMate;
            BlockPos sand = findNearest(around, 12, 4, 4, this::sandByPlant);
            if (sand == null && buriedMate != null) {
                BlockPos mate = buriedMate;
                sand = findNearest(mate, 3, 2, 2, (p, st) -> isSand(st) && level().getBlockState(p.above()).isAir() && !p.equals(mate));
            }
            BlockPos here = supportPos(attach());
            if (onSand() && (sand == null || here.equals(sand) || sandByPlant(here, level().getBlockState(here)))) {
                task = Task.BURROWING;
                restTimer = 20 + random.nextInt(40);
                return;
            }
            if (sand == null) sand = findNearest(around, 12, 4, 4, (p, st) -> isSand(st) && level().getBlockState(p.above()).isAir());
            if (sand != null && onSand() && here.equals(sand)) {
                task = Task.BURROWING;
                restTimer = 20 + random.nextInt(40);
                return;
            }
            if (sand != null) startTask(Task.TO_SAND, sand);
            return;
        }
        if (level().dimension() != Level.OVERWORLD) return;
        if (home != null) {
            if (home.distSqr(blockPosition()) > FAR_HOME * FAR_HOME) {
                abandonHome(); // унесли слишком далеко: старое бревно брошено
            } else if (server.hasChunkAt(home) && !(server.getBlockEntity(home) instanceof EatenLogBlockEntity)) {
                abandonHome(); // бревно сломали
            }
        }
        if (home != null && fed && server.getBlockEntity(home) instanceof EatenLogBlockEntity own && own.isOccupied()) {
            relocate(home); // своё бревно занято: селится рядом
            return;
        }
        if (home == null) {
            // без дома: сначала свободное выеденное бревно рядом (поселиться), иначе своё строит из обычного
            BlockPos free = findFreeLog();
            if (free != null) {
                home = free;
                trips = 0;
                startTask(Task.TO_HOME, free);
                return;
            }
            // все выеденные брёвна рядом заняты: строит новое по соседству с занятым (так жуки выедают лес)
            BlockPos busy = findNearest(blockPosition(), 12, 3, 8, (p, s) -> s.getBlock() instanceof com.sinscold.newfishing.block.EatenLogBlock
                    && level().getBlockEntity(p) instanceof EatenLogBlockEntity log && log.isOccupied());
            BlockPos next = busy == null ? null : findNeighborLog(busy);
            if (next != null) {
                startTask(Task.TO_TREE, next);
                return;
            }
            BlockPos tree = findNearest(blockPosition(), 12, 3, 8, (p, s) -> EatenLogs.isNaturalLog(s) && !p.equals(failed) && logHeight(p) >= MIN_LOG_HEIGHT);
            if (tree != null) {
                startTask(Task.TO_TREE, tree);
                return;
            }
        } else if (fed) {
            startTask(Task.TO_HOME, home);
            return;
        } else {
            BlockPos leaf = findNearest(home, 7, 3, 7, (p, s) -> isLeaf(s));
            if (leaf != null) {
                startTask(Task.TO_LEAVES, leaf);
                return;
            }
        }
        if (fed) return; // сытый стремится только домой (или строить дом)
        // делать нечего: держится на средней дистанции от сородичей
        Beetle mate = null;
        double bestMate = Double.MAX_VALUE;
        for (Beetle b : level().getEntitiesOfClass(Beetle.class, getBoundingBox().inflate(16.0), b -> b != this && !b.isKiller() && b.isAlive())) {
            double d = b.distanceToSqr(this);
            if (d < bestMate) {
                bestMate = d;
                mate = b;
            }
        }
        if (mate != null && bestMate > MATE_FAR * MATE_FAR) {
            startTask(Task.TO_MATE, mate.blockPosition());
            planTimer = 60;
        }
    }

    /**
     * Цель дела всё ещё годится (проверяется раз в 10 тиков): песок не занят другим жуком и над ним свободно, листва и бревно на месте,
     * в сундуке осталась еда, в улье мёд, еда ещё лежит. Для уже начатых дел (едят, строят, роют, разоряют) — всегда да.
     */
    private boolean goalStillValid() {
        if (!level().isLoaded(goal)) return true;
        BlockState st = level().getBlockState(goal);
        return switch (task) {
            case TO_SAND -> isSand(st) && !solidAt(goal.above());
            case TO_LEAVES -> isLeaf(st);
            case TO_TREE -> EatenLogs.isNaturalLog(st);
            case TO_HOME -> level().getBlockEntity(goal) instanceof EatenLogBlockEntity log && !log.isOccupied(); // заняли: селится рядом
            case TO_CHEST -> level().getBlockEntity(goal) instanceof ChestBlockEntity c && hasFood(c);
            case TO_HIVE -> st.is(BlockTags.BEEHIVES) && st.hasProperty(BeehiveBlock.HONEY_LEVEL) && st.getValue(BeehiveBlock.HONEY_LEVEL) > 0;
            case TO_FOOD -> !level().getEntitiesOfClass(ItemEntity.class, new AABB(goal).inflate(1.5), e -> isFood(e.getItem())).isEmpty();
            case TO_MATE -> !level().getEntitiesOfClass(Beetle.class, new AABB(goal).inflate(2.0), b -> b != this && b.isAlive() && b.isKiller() == isKiller()).isEmpty(); // сородич ушёл: ищем, где он теперь
            default -> true;
        };
    }

    /**
     * Бревно {@code busy} занято: другое свободное выеденное бревно рядом, иначе новое строится из обычного бревна по соседству с занятым
     * (то же дерево или соседнее), иначе обычный поиск дерева.
     */
    private void relocate(BlockPos busy) {
        trips = 0;
        BlockPos free = findFreeLog();
        if (free != null) {
            home = free;
            startTask(Task.TO_HOME, free);
            return;
        }
        home = null;
        BlockPos next = findNeighborLog(busy);
        if (next != null) {
            startTask(Task.TO_TREE, next);
        } else {
            task = Task.IDLE;
            goal = null;
            planTimer = 1;
        }
    }

    /** Обычное бревно дуба/акации/тропического дерева в 2 блоках от выеденного (высота над землёй не важна). */
    private BlockPos findNeighborLog(BlockPos around) {
        BlockPos near = findNearest(around, 1, 1, 1, (p, s) -> EatenLogs.isNaturalLog(s) && !p.equals(failed));
        return near != null ? near : findNearest(around, 2, 2, 2, (p, s) -> EatenLogs.isNaturalLog(s) && !p.equals(failed));
    }

    /** Выеденное бревно рядом, в котором сейчас никто не сидит (поселиться в нём вместо постройки своего). */
    private BlockPos findFreeLog() {
        return findNearest(blockPosition(), 12, 3, 8, (p, s) -> s.getBlock() instanceof com.sinscold.newfishing.block.EatenLogBlock
                && level().getBlockEntity(p) instanceof EatenLogBlockEntity log && !log.isOccupied() && !p.equals(home));
    }

    private boolean isLogLike(BlockPos p) {
        if (p == null) return false;
        BlockState st = level().getBlockState(p);
        return st.is(BlockTags.LOGS) || st.is(BlockTags.LEAVES); // на деревьях: только лазанье
    }

    /**
     * Путь по земле, как у чешуйницы и эндермита: ванильная навигация (обходит препятствия, запрыгивает на блок, спрыгивает вниз).
     * Работает, только пока жук на полу и цель достижима по земле; у самой цели (2 блока) и для целей на деревьях и стенах — null,
     * тогда жук идёт своим маршрутом по граням (лазанье).
     */
    private Vec3 groundRoute(Vec3 center, Direction a, BlockPos goalPos) {
        if (a != Direction.DOWN || supportEntity != null || host != null || goalPos == null) {
            groundPath = null;
            return null;
        }
        double gdx = goalPos.getX() + 0.5 - getX();
        double gdz = goalPos.getZ() + 0.5 - getZ();
        if (gdx * gdx + gdz * gdz < 4.0 && Math.abs(goalPos.getY() - getY()) < 2.5) { // рядом с целью: дальше свой маршрут
            groundPath = null;
            return null;
        }
        boolean stale = groundPath == null || groundGoal == null || groundGoal.distManhattan(goalPos) > 2 || groundPath.isDone();
        if (stale && tickCount - groundTick >= 20) { // пересчёт не чаще раза в секунду
            groundTick = tickCount;
            groundGoal = goalPos.immutable();
            groundPath = getNavigation().createPath(goalPos, 1);
            if (groundPath != null && !groundPath.canReach()) groundPath = null; // по земле не дойти: лазанье
        } else if (stale) {
            groundPath = null;
        }
        if (groundPath == null) return null;
        while (!groundPath.isDone()) {
            BlockPos node = groundPath.getNextNodePos();
            double dx = node.getX() + 0.5 - getX();
            double dz = node.getZ() + 0.5 - getZ();
            if (dx * dx + dz * dz < 0.09 && Math.abs(node.getY() - getY()) < 1.0) groundPath.advance();
            else break;
        }
        if (groundPath.isDone()) {
            groundPath = null;
            return null;
        }
        BlockPos node = groundPath.getNextNodePos();
        groundNext = new Vec3(node.getX() + 0.5, node.getY(), node.getZ() + 0.5);
        Vec3 d = new Vec3(groundNext.x - getX(), 0.0, groundNext.z - getZ());
        if (d.lengthSqr() < 1.0E-4) return null;
        groundMode = true;
        routeTick = tickCount; // идёт по маршруту: спрыгивания «от кругов» не действуют
        return d.normalize();
    }

    /** Ближайший к жуку блок по условию в коробке вокруг точки (раз в несколько секунд, поэтому дёшево). */
    /** У блока есть хотя бы одна открытая грань (соседняя клетка свободна). */
    private boolean hasOpenFace(BlockPos p) {
        for (Direction d : Direction.values()) {
            if (freeAt(p.relative(d))) return true;
        }
        return false;
    }

    private boolean isUnreachable(BlockPos p) {
        Integer until = unreachable.get(p);
        return until != null && tickCount < until;
    }

    /** Запоминает блок, до грани которого маршрут не нашёлся: не выбирает его полминуты (рядом) или 3 секунды (не больше 16 блоков). */
    private void markUnreachable(BlockPos p) {
        unreachable.entrySet().removeIf(e -> tickCount >= e.getValue());
        if (unreachable.size() >= 16) unreachable.remove(unreachable.keySet().iterator().next());
        unreachable.put(p.immutable(), tickCount + retryDelay(Vec3.atCenterOf(p)));
    }

    private BlockPos findNearest(BlockPos around, int radius, int down, int up, BiPredicate<BlockPos, BlockState> test) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        if (!level().hasChunksAt(around.offset(-radius, -down, -radius), around.offset(radius, up, radius))) return null; // чанки не загружены: не грузим их ради поиска
        for (BlockPos p : BlockPos.betweenClosed(around.offset(-radius, -down, -radius), around.offset(radius, up, radius))) {
            if (!test.test(p, level().getBlockState(p))) continue;
            if (isUnreachable(p) || solidAt(p) && !hasOpenFace(p)) continue; // блок закрыт со всех сторон или до него не дойти
            double d = p.distSqr(blockPosition());
            if (d < bestDist) {
                bestDist = d;
                best = p.immutable();
            }
        }
        return best;
    }

    /** Дошёл до своего бревна: заходит внутрь (на третий заход откладывает личинку). */
    private void arrive() {
        Task done = task;
        task = Task.IDLE;
        planTimer = 40;
        if (!(level() instanceof net.minecraft.server.level.ServerLevel server)) return;
        if (done == Task.TO_HOME) {
            if (home != null && server.getBlockEntity(home) instanceof EatenLogBlockEntity log && log.isOccupied()) {
                // своё бревно занято другим жуком: селится в другое свободное, иначе строит новое по соседству
                relocate(home);
                return;
            }
            if (home != null && server.getBlockEntity(home) instanceof EatenLogBlockEntity log) {
                trips++;
                boolean lay = trips >= 3;
                if (lay) trips = 0; // третий заход: откладывает личинку
                fed = false;
                if (log.enter(this, lay)) {
                    server.playSound(null, home, SoundEvents.BEEHIVE_ENTER, SoundSource.NEUTRAL, 1.0F, 1.0F);
                    discard();
                }
            } else {
                abandonHome();
            }
        }
        goal = null;
    }

    /** Съедает кусок еды, лежащей рядом. */
    private boolean eatNearbyFood() {
        List<ItemEntity> items = level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(0.6), e -> isFood(e.getItem()));
        if (items.isEmpty()) return false;
        ItemEntity entity = items.get(0);
        ItemStack eaten = entity.getItem().copy();
        ItemStack rest = eaten.copy();
        rest.shrink(1);
        if (rest.isEmpty()) entity.discard();
        else entity.setItem(rest);
        playSound(SoundEvents.GENERIC_EAT, 0.6F, 1.7F);
        heal(1.0F);
        fullUntil = level().getGameTime() + 1200;
        if (level() instanceof net.minecraft.server.level.ServerLevel server) {
            server.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, eaten), getX(), getY() + 0.15, getZ(), 5, 0.1, 0.05, 0.1, 0.03);
        }
        sparkle();
        task = Task.IDLE;
        goal = null;
        restTimer = 30;
        return true;
    }

    /** Забирается в сундук с едой: съедает одну штуку своей еды, а сам остаётся внутри пойманным (при открытии сундука выйдет). */
    private void enterChest() {
        BlockPos pos = goal;
        task = Task.IDLE;
        goal = null;
        if (pos == null || !(level() instanceof net.minecraft.server.level.ServerLevel server) || !(server.getBlockEntity(pos) instanceof ChestBlockEntity chest)) return;
        boolean ate = false;
        for (int i = 0; i < chest.getContainerSize(); i++) {
            if (isFood(chest.getItem(i))) {
                chest.getItem(i).shrink(1);
                ate = true;
                break;
            }
        }
        if (!ate) return;
        ItemStack me = com.sinscold.newfishing.item.CapturedMobs.plain(ModEntities.KILLER_BEETLE.get(), null);
        for (int i = 0; i < chest.getContainerSize() && !me.isEmpty(); i++) {
            ItemStack in = chest.getItem(i);
            if (!in.isEmpty() && ItemStack.isSameItemSameComponents(in, me) && in.getCount() < in.getMaxStackSize()) {
                in.grow(1);
                me = ItemStack.EMPTY;
            }
        }
        for (int i = 0; i < chest.getContainerSize() && !me.isEmpty(); i++) {
            if (chest.getItem(i).isEmpty()) {
                chest.setItem(i, me);
                me = ItemStack.EMPTY;
            }
        }
        chest.setChanged();
        playSound(SoundEvents.GENERIC_EAT, 0.6F, 1.5F);
        discard();
    }

    /** Разоряет улей: выпускает пчёл (их жук-убийца кусает сам) и снижает уровень мёда на 1 раз в 2 секунды, пока мёд не кончится. */
    private void raidPulse(net.minecraft.server.level.ServerLevel server) {
        BlockPos hive = goal;
        BlockState state = hive == null ? Blocks.AIR.defaultBlockState() : server.getBlockState(hive);
        if (!state.is(BlockTags.BEEHIVES) || !state.hasProperty(BeehiveBlock.HONEY_LEVEL)) {
            task = Task.IDLE;
            goal = null;
            return;
        }
        if (server.getBlockEntity(hive) instanceof BeehiveBlockEntity be && !be.isEmpty()) {
            be.emptyAllLivingFromHive(null, state, BeehiveBlockEntity.BeeReleaseStatus.EMERGENCY);
        }
        int honey = state.getValue(BeehiveBlock.HONEY_LEVEL);
        if (honey > 0) {
            server.setBlock(hive, state.setValue(BeehiveBlock.HONEY_LEVEL, honey - 1), 3);
            server.sendParticles(ParticleTypes.DRIPPING_HONEY, getX(), getY() + 0.2, getZ(), 6, 0.2, 0.1, 0.2, 0.0);
            restTimer = 40;
        } else {
            task = Task.IDLE;
            goal = null;
            fullUntil = level().getGameTime() + 1200; // наелся мёда
            sparkle();
        }
    }

    /** Десять секунд простучав бревно, жук превращает его в выеденное и сразу забирается внутрь. */
    private void finishBuilding(net.minecraft.server.level.ServerLevel server) {
        BlockPos log = goal;
        task = Task.IDLE;
        goal = null;
        if (log == null || !EatenLogs.isNaturalLog(server.getBlockState(log)) || !EatenLogs.eatAt(server, log, 3)) return;
        home = log;
        trips = 0;
        fed = false;
        if (server.getBlockEntity(log) instanceof EatenLogBlockEntity be && be.enter(this, false)) {
            server.playSound(null, log, SoundEvents.BEEHIVE_ENTER, SoundSource.NEUTRAL, 1.0F, 1.0F);
            discard();
        }
    }

    private void finishEating() {
        fed = true;
        sparkle();
        if (home != null) {
            startTask(Task.TO_HOME, home);
        } else { // сытый без дома: сразу ищет, где поселиться (или строит бревно)
            task = Task.IDLE;
            planTimer = 1;
        }
    }

    /** Частицы после еды: зелёные искры, как у довольного крестьянина. */
    private void sparkle() {
        if (level() instanceof net.minecraft.server.level.ServerLevel server) {
            server.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 0.3, getZ(), 5, 0.2, 0.15, 0.2, 0.0);
        }
    }
}
