package com.sinscold.newfishing.entity;

import java.util.List;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.item.FishingScore;
import com.sinscold.newfishing.item.RodMods;
import com.sinscold.newfishing.registry.ModEntities;
import com.sinscold.newfishing.registry.ModItems;
import com.sinscold.newfishing.world.FishWaters;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Поплавок железной удочки с приводом: его выплёвывает раздатчик по сигналу редстоуна (IronRodDispenseBehavior).
 * Мини-игры нет: когда рыба клюнет и потянет поплавок, раздатчик сам вытаскивает его, а улов летит по дуге
 * в блок перед раздатчиком. Снова поплавок сам не забрасывается — нужен новый сигнал (сигнал при закинутом поплавке сматывает его).
 * Ловит только с механическим поплавком: в воде Верхнего мира и Края и в пустоте Края (там нужна фантомная леска).
 * В Незере не ловит (раздатчик там удочку не забрасывает), в лаве поплавок сгорает.
 * Удочка остаётся в раздатчике (слот запоминается); раз в 20 тиков проверяется, что раздатчик и удочка на месте.
 */
public class AutoFishingHook extends Entity {
    /** Раздатчик и его направление: от его лицевой грани рисуется леска. */
    private static final EntityDataAccessor<BlockPos> SOURCE =
            SynchedEntityData.defineId(AutoFishingHook.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Integer> FACING =
            SynchedEntityData.defineId(AutoFishingHook.class, EntityDataSerializers.INT);
    /** Вид лески для цвета: 0 обычная, 1 незеритовая, 2 фантомная. */
    private static final EntityDataAccessor<Integer> LINE_KIND =
            SynchedEntityData.defineId(AutoFishingHook.class, EntityDataSerializers.INT);

    /** Дальше этого от раздатчика леска не тянется: поплавок сматывается. */
    public static final double MAX_LINE = 32.0;
    /** Ожидание поклёвки втрое дольше, чем у обычной удочки (решение человека). */
    private static final int WATER_LURE_MIN = 300;
    private static final int WATER_LURE_MAX = 1800;
    private static final int VOID_LURE_MIN = 900;
    private static final int VOID_LURE_MAX = 3000;
    private static final int HOOKED_MIN = 20;
    private static final int HOOKED_MAX = 80;
    /** Сколько тиков рыба тянет поплавок перед тем, как раздатчик его вытащит. */
    private static final int PULL_TICKS = 10;
    /** Пачка сигарет из воды у раздатчика: 0,5% (в лаве у игрока вес 0,5 из 100). */
    private static final float BAIT_USE_CHANCE = 1.0F / 3.0F;
    /** Проверка раздатчика, удочки и наживки — не каждый тик. */
    private static final int CHECK_INTERVAL = 20;

    private int slot = -1;
    /** Сила рыбалки удочки; прикормка в месте поплавка добавляется отдельно, см. FishWaters.feedPower. */
    private double score;
    private boolean baitWorks;
    private boolean phantomLine;
    private boolean flying = true;
    private int timeUntilLured;
    private int timeUntilHooked;
    private int pullTicks;
    /** Рукотворный водоём под поплавком уже проверен (раз за заброс). */
    private boolean waterChecked;

    /** Идёт поклёвка (сигнальный поплавок «активен»): синхронизируется для текстуры поплавка. */
    private static final EntityDataAccessor<Boolean> BITING =
            SynchedEntityData.defineId(AutoFishingHook.class, EntityDataSerializers.BOOLEAN);

    public boolean isBiting() {
        return this.getEntityData().get(BITING);
    }
    private float fishAngle;
    private ResourceKey<LootTable> biteTable;

    public AutoFishingHook(EntityType<? extends AutoFishingHook> type, Level level) {
        super(type, level);
        this.noCulling = true; // леска видна, даже если сам поплавок вне экрана
    }

    /** Раздатчик забрасывает поплавок: из центра лицевой грани по направлению раздатчика, горизонтально — с дугой вверх. */
    public static AutoFishingHook launch(ServerLevel level, BlockPos source, Direction facing, int slot, ItemStack rod) {
        AutoFishingHook hook = new AutoFishingHook(ModEntities.AUTO_FISHING_HOOK.get(), level);
        RodMods mods = RodMods.get(rod);
        hook.slot = slot;
        hook.getEntityData().set(SOURCE, source);
        hook.getEntityData().set(FACING, facing.get3DDataValue());
        hook.getEntityData().set(LINE_KIND, mods.hasPhantomLine() ? 2 : mods.hasNetheriteLine() ? 1 : 0);
        hook.readRod(rod);
        Vec3 start = Vec3.atCenterOf(source).add(facing.getStepX() * 0.7, facing.getStepY() * 0.7 - 0.125, facing.getStepZ() * 0.7);
        hook.moveTo(start.x, start.y, start.z, 0.0F, 0.0F);
        Vec3 motion = facing.getAxis().isHorizontal()
                ? new Vec3(facing.getStepX() * 0.65, 0.3, facing.getStepZ() * 0.65)
                : new Vec3(0.0, facing.getStepY() > 0 ? 0.8 : -0.2, 0.0);
        motion = motion.add(level.random.triangle(0.0, 0.03), level.random.triangle(0.0, 0.03), level.random.triangle(0.0, 0.03));
        hook.setDeltaMovement(motion);
        return hook;
    }

    /** Очки рыбалки и наживка из удочки (при забросе и при периодической проверке). Встроенная сумка даёт +1 очко. */
    private void readRod(ItemStack rod) {
        RodMods mods = RodMods.get(rod);
        this.score = FishingScore.score(null, rod, true) + FishingScore.weatherPower(this.level(), this.blockPosition());
        this.baitWorks = FishingScore.baitWorks(mods.bait(), this.level());
        this.phantomLine = mods.hasPhantomLine();
    }

    public BlockPos source() {
        return this.getEntityData().get(SOURCE);
    }

    public Direction facing() {
        return Direction.from3DDataValue(this.getEntityData().get(FACING));
    }

    public int lineColorKind() {
        return this.getEntityData().get(LINE_KIND);
    }

    /** Точка, откуда идёт леска: центр лицевой грани раздатчика. */
    public Vec3 lineStart() {
        Direction facing = this.facing();
        // на 1 пиксель (1/16 блока) ниже центра грани
        return Vec3.atCenterOf(this.source()).add(facing.getStepX() * 0.5, facing.getStepY() * 0.5 - 1.0 / 16.0, facing.getStepZ() * 0.5);
    }

    /** Поплавок, заброшенный этим раздатчиком, или null. Ищется только по сигналу редстоуна. */
    public static AutoFishingHook find(ServerLevel level, BlockPos source) {
        List<AutoFishingHook> hooks = level.getEntitiesOfClass(AutoFishingHook.class, new AABB(source).inflate(MAX_LINE + 8.0),
                hook -> hook.source().equals(source) && !hook.isRemoved());
        return hooks.isEmpty() ? null : hooks.get(0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SOURCE, BlockPos.ZERO);
        builder.define(FACING, Direction.NORTH.get3DDataValue());
        builder.define(LINE_KIND, 0);
        builder.define(BITING, false);
    }

    /** Удочка в запомненном слоте раздатчика, если раздатчик и удочка на месте и в ней механический поплавок и леска. */
    private ItemStack rodInDispenser() {
        BlockPos source = this.source();
        if (!this.level().isLoaded(source) || !(this.level().getBlockState(source).getBlock() instanceof DispenserBlock)) return ItemStack.EMPTY;
        if (!(this.level().getBlockEntity(source) instanceof DispenserBlockEntity dispenser)) return ItemStack.EMPTY;
        if (this.slot < 0 || this.slot >= dispenser.getContainerSize()) return ItemStack.EMPTY;
        ItemStack rod = dispenser.getItem(this.slot);
        return rod.is(ModItems.IRON_FISHING_ROD.get()) && RodMods.get(rod).canAutoFish() ? rod : ItemStack.EMPTY;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return; // положение приходит с сервера каждый тик
        }
        if (this.tickCount % CHECK_INTERVAL == 0) {
            ItemStack rod = this.rodInDispenser();
            if (rod.isEmpty() || this.position().distanceTo(this.lineStart()) > MAX_LINE) {
                this.discard(); // раздатчик сломали, удочку забрали или поплавок унесло слишком далеко
                return;
            }
            this.readRod(rod); // наживку могли подложить во время рыбалки
        }

        BlockPos pos = this.blockPosition();
        FluidState fluid = this.level().getFluidState(pos);
        boolean inFluid = !fluid.isEmpty();
        // механический поплавок сделан из эндер-поплавка: в пустоте Края он тоже повисает
        boolean inVoid = !inFluid && this.level().dimension() == Level.END && this.getY() <= NetheriteFishingHook.VOID_MAX_Y;
        boolean floating = inFluid || inVoid;

        if (inFluid && fluid.is(FluidTags.LAVA)) {
            // механический поплавок лаву не выдерживает
            ServerLevel server = (ServerLevel) this.level();
            server.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.2, this.getZ(), 6, 0.1, 0.1, 0.1, 0.0);
            this.playSound(SoundEvents.LAVA_EXTINGUISH, 0.6F, 1.0F);
            this.discard();
            return;
        }

        Vec3 motion = this.getDeltaMovement();
        if (this.flying) {
            if (floating) {
                this.setDeltaMovement(motion.multiply(0.3, 0.2, 0.3));
                this.flying = false;
            }
        } else if (inVoid) {
            this.setDeltaMovement(motion.x * 0.8, motion.y * 0.6, motion.z * 0.8);
        } else if (inFluid) {
            // плавучесть: держимся у поверхности жидкости
            int topY = pos.getY();
            while (topY - pos.getY() < 16 && this.level().getFluidState(new BlockPos(pos.getX(), topY + 1, pos.getZ())).getType().isSame(fluid.getType())) {
                topY++;
            }
            BlockPos topPos = new BlockPos(pos.getX(), topY, pos.getZ());
            double surface = topY + this.level().getFluidState(topPos).getHeight(this.level(), topPos);
            double d0 = this.getY() + motion.y - surface;
            if (Math.abs(d0) < 0.01) d0 += Math.signum(d0) * 0.1;
            double vy = motion.y - d0 * this.random.nextFloat() * 0.2;
            if (d0 < -0.3) vy += Math.min(0.08, -d0 * 0.1);
            this.setDeltaMovement(motion.x * 0.9, vy, motion.z * 0.9);
        } else {
            this.setDeltaMovement(motion.x * 0.9, motion.y, motion.z * 0.9);
        }

        if (!this.flying && floating) {
            ResourceKey<LootTable> table = inVoid ? (this.phantomLine ? NetheriteFishingHook.VOID_FISHING : null)
                    : fluid.is(FluidTags.WATER) && this.level().dimension() != Level.NETHER ? BuiltInLootTables.FISHING : null;
            if (table != null && this.catchingFish(inVoid, table)) {
                return;
            }
        }

        if (!floating) {
            this.setDeltaMovement(this.getDeltaMovement().add(0.0, -0.03, 0.0));
        }
        this.move(MoverType.SELF, this.getDeltaMovement());
        if (this.flying && (this.onGround() || this.horizontalCollision)) {
            this.setDeltaMovement(Vec3.ZERO);
        }
        this.setDeltaMovement(this.getDeltaMovement().scale(0.92));
        if (inVoid && !this.flying && this.getY() < NetheriteFishingHook.VOID_MIN_Y + 0.5) {
            this.setPos(this.getX(), NetheriteFishingHook.VOID_MIN_Y + 0.5, this.getZ());
        }
    }

    /** Ожидание, подход рыбы, поклёвка и автоматическое вытаскивание. Возвращает true, если поплавок убран. */
    private boolean catchingFish(boolean inVoid, ResourceKey<LootTable> table) {
        ServerLevel level = (ServerLevel) this.level();
        if (this.pullTicks > 0) {
            // рыба тянет поплавок вниз; потом раздатчик подсекает сам
            this.setDeltaMovement(this.getDeltaMovement().add(0.0, -0.06, 0.0));
            if (--this.pullTicks <= 0) {
                this.landCatch();
                return true;
            }
        } else if (this.timeUntilHooked > 0) {
            this.timeUntilHooked--;
            if (this.timeUntilHooked > 0) {
                this.fishAngle += (float) this.random.triangle(0.0, 9.188);
                float angle = this.fishAngle * ((float) Math.PI / 180F);
                double px = this.getX() + Mth.sin(angle) * this.timeUntilHooked * 0.1F;
                double pz = this.getZ() + Mth.cos(angle) * this.timeUntilHooked * 0.1F;
                // ванильная анимация: рыба кружит и подплывает, за ней тянутся две полоски частиц (в пустоте поверхности нет — берём высоту поплавка)
                double py = Mth.floor(this.getY()) + 1.0;
                if (inVoid || !level.getFluidState(BlockPos.containing(px, py - 1.0, pz)).isEmpty()) {
                    float dx = Mth.sin(angle) * 0.04F;
                    float dz = Mth.cos(angle) * 0.04F;
                    if (!inVoid && this.random.nextFloat() < 0.15F) {
                        level.sendParticles(ParticleTypes.BUBBLE, px, py - 0.1, pz, 1, Mth.sin(angle), 0.1, Mth.cos(angle), 0.0);
                    }
                    net.minecraft.core.particles.SimpleParticleType trail = inVoid ? ParticleTypes.PORTAL : ParticleTypes.FISHING;
                    level.sendParticles(trail, px, py, pz, 0, dz, 0.01, -dx, 1.0);
                    level.sendParticles(trail, px, py, pz, 0, -dz, 0.01, dx, 1.0);
                }
            } else {
                // поклёвка
                double y = this.getY() + 0.5;
                if (inVoid) {
                    this.playSound(SoundEvents.ENDER_EYE_DEATH, 1.0F, 1.0F);
                    level.sendParticles(ParticleTypes.END_ROD, this.getX(), y, this.getZ(), 16, 0.3, 0.3, 0.3, 0.1);
                } else {
                    this.playSound(SoundEvents.FISHING_BOBBER_SPLASH, 0.25F, 1.0F + (this.random.nextFloat() - this.random.nextFloat()) * 0.4F);
                    level.sendParticles(ParticleTypes.BUBBLE, this.getX(), y, this.getZ(), 6, 0.25, 0.0, 0.25, 0.2);
                    level.sendParticles(ParticleTypes.FISHING, this.getX(), y, this.getZ(), 6, 0.25, 0.0, 0.25, 0.2);
                }
                this.biteTable = table;
                this.pullTicks = PULL_TICKS;
                this.getEntityData().set(BITING, true);
            }
        } else if (this.timeUntilLured > 0) {
            if (--this.timeUntilLured <= 0) {
                this.fishAngle = Mth.nextFloat(this.random, 0.0F, 360.0F);
                this.timeUntilHooked = Mth.nextInt(this.random, HOOKED_MIN, HOOKED_MAX);
            }
        } else if (this.baitWorks) {
            boolean water = table == BuiltInLootTables.FISHING && !inVoid;
            if (water && !this.waterChecked) {
                this.waterChecked = true;
                FishWaters.onCast(level, this.blockPosition());
            }
            if (water && this.tickCount % CHECK_INTERVAL != 0) return false;
            if (water && !FishWaters.hasCatch(level, this.blockPosition())) return false; // выловили и рыбу, и мусор
            // без подходящей наживки рыба не подплывает
            int min = inVoid ? VOID_LURE_MIN : WATER_LURE_MIN;
            int max = inVoid ? VOID_LURE_MAX : WATER_LURE_MAX;
            double power = this.score + (water ? FishWaters.feedPower(level, this.blockPosition()) : 0.0);
            this.timeUntilLured = Math.max(10, (int) (Mth.nextInt(this.random, min, max) * FishingScore.waitFactor(power) * (water ? FishWaters.waitFactor(level, this.blockPosition()) : 1.0)));
        }
        return false;
    }

    /** Удача улова: сила рыбалки, а в воде ещё и прикормка. */
    private float lootLuck(ServerLevel level) {
        return FishingScore.lootLuck(this.score + (this.biteTable == BuiltInLootTables.FISHING ? FishWaters.feedPower(level, this.blockPosition()) : 0.0));
    }

    /** Улов летит по дуге в блок перед раздатчиком, удочка теряет 1 прочность, наживка тратится с шансом 1 к 3. */
    private void landCatch() {
        ServerLevel level = (ServerLevel) this.level();
        ItemStack rod = this.rodInDispenser();
        if (rod.isEmpty() || this.biteTable == null) {
            this.discard();
            return;
        }
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, this.position())
                .withParameter(LootContextParams.TOOL, rod)
                .withParameter(LootContextParams.THIS_ENTITY, this)
                .withLuck(this.lootLuck(level))
                .create(LootContextParamSets.FISHING);
        LootTable table = level.getServer().reloadableRegistries().getLootTable(this.biteTable);
        List<ItemStack> items;
        if (this.biteTable == BuiltInLootTables.FISHING) {
            items = FishWaters.roll(level, this.blockPosition(), () -> {
                List<ItemStack> rolled = new java.util.ArrayList<>(table.getRandomItems(params));
                this.addWaterExtras(level, rolled, rod);
                return rolled;
            });
            FishWaters.take(level, this.blockPosition(), items);
        } else {
            items = new java.util.ArrayList<>(table.getRandomItems(params));
        }
        BlockPos front = this.source().relative(this.facing());
        Vec3 target = new Vec3(front.getX() + 0.5, front.getY() + 0.25, front.getZ() + 0.5);
        for (ItemStack stack : items) {
            ItemEntity item = new ItemEntity(level, this.getX(), this.getY() + 0.5, this.getZ(), stack);
            item.setDeltaMovement(throwVelocity(item.position(), target));
            level.addFreshEntity(item);
        }
        // опыта в мир не падает; с Create он копится в кусочках опыта внутри раздатчика
        if (level.getBlockEntity(this.source()) instanceof DispenserBlockEntity dispenser) {
            ItemStack nuggets = com.sinscold.newfishing.compat.CreateCompat.experienceNuggets(this.random.nextInt(6) + 1, this.random);
            if (!nuggets.isEmpty()) {
                ItemStack rest = net.minecraft.world.level.block.entity.HopperBlockEntity.addItem(null, dispenser, nuggets, null);
                if (!rest.isEmpty()) {
                    ItemEntity item = new ItemEntity(level, this.getX(), this.getY() + 0.5, this.getZ(), rest);
                    item.setDeltaMovement(throwVelocity(item.position(), target));
                    level.addFreshEntity(item);
                }
            }
        }
        NewFishing.LOGGER.debug("Автоудочка в {}: улов {}", this.source(), items);

        // наживка и прочность
        RodMods mods = RodMods.get(rod);
        if (mods.hasBait() && this.random.nextFloat() < BAIT_USE_CHANCE) {
            ItemStack bait = mods.bait().copy();
            bait.shrink(1);
            RodMods.set(rod, mods.withBait(bait));
        }
        if (level.getBlockEntity(this.source()) instanceof DispenserBlockEntity dispenser) {
            dispenser.setChanged();
        }
        Vec3 start = this.lineStart();
        level.playSound(null, start.x, start.y, start.z, SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.BLOCKS, 1.0F,
                0.4F / (this.random.nextFloat() * 0.4F + 0.8F));
        this.discard();
    }

    /**
     * Добавки к водному улову, которые у игрока дают поплавок и глобальный модификатор лута: сокровище (у раздатчика условие
     * ванильной таблицы «открытая вода» не выполняется, потому что поплавок не FishingHook), водяной ящик вместо него.
     */
    private void addWaterExtras(ServerLevel level, List<ItemStack> items, ItemStack rod) {
        // ящик пива и пачка сигарет — пасхалки только для рыбалки в руках: из улова раздатчика убираем
        items.removeIf(stack -> stack.is(ModItems.BEER_CRATE.get()) || stack.is(ModItems.CIGARETTE_PACK.get()));
        double luck = this.lootLuck(level);
        double treasure = Math.max(0.0, 5.0 + 2.0 * luck);
        double junk = Math.max(0.0, 10.0 - 2.0 * luck);
        double fish = Math.max(0.0, 85.0 - luck);
        if (this.isOpenWater() && this.random.nextDouble() < treasure / (treasure + junk + fish)) {
            items.clear();
            // сокровище заменяется запертым водяным ящиком с настраиваемым шансом, иначе пропадает (как у FishingModifier)
            if (this.random.nextDouble() < com.sinscold.newfishing.Config.waterCrateChance()) {
                items.add(new ItemStack(ModItems.LOCKED_WATER_CRATE.get()));
            }
        }
    }

    /** Открытая вода: вокруг поплавка 5×5 клеток воды под поверхностью и воздух над ней (упрощённо, как условие ванильной таблицы). */
    private boolean isOpenWater() {
        BlockPos pos = this.blockPosition();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos column = pos.offset(dx, 0, dz);
                if (!this.level().getFluidState(column.below()).is(FluidTags.WATER) || !this.level().getBlockState(column.above()).isAir()) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Начальная скорость предмета, чтобы он прилетел в target. Предмет каждый тик: скорость.y −= 0,04, сдвиг, скорость × 0,98.
     * За T тиков: по горизонтали сдвиг = v·S, по вертикали = v·S − 2·(T − 0,98·S), где S = (1 − 0,98^T) / 0,02.
     */
    private static Vec3 throwVelocity(Vec3 from, Vec3 target) {
        Vec3 delta = target.subtract(from);
        int ticks = Mth.clamp((int) (delta.horizontalDistance() * 1.2) + 10, 12, 50);
        double s = (1.0 - Math.pow(0.98, ticks)) / 0.02;
        double vy = (delta.y + 2.0 * (ticks - 0.98 * s)) / s;
        return new Vec3(delta.x / s, vy, delta.z / s);
    }

    /** Сигнал при закинутом поплавке: раздатчик сматывает его без улова. */
    public void reelIn() {
        Vec3 start = this.lineStart();
        this.level().playSound(null, start.x, start.y, start.z, SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.BLOCKS, 1.0F, 1.0F);
        this.discard();
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
