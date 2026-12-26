package com.sinscold.newfishing.entity;

import java.util.List;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.item.LineBreak;
import com.sinscold.newfishing.item.RodMods;
import com.sinscold.newfishing.registry.ModSounds;
import com.sinscold.newfishing.registry.ModEntities;
import com.sinscold.newfishing.registry.ModTags;
import com.sinscold.newfishing.world.FishWaters;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Особый поплавок: плавает на любой жидкости (вода, лава, модовые), цепляет существ, а в Крае плавает в «зоне пустоты».
 * Используется для любого заброса (наживка и очки рыбалки, см. FishingScore). В лаве выдерживает только полный незеритовый комплект
 * (иначе леска или поплавок сгорают и рыбалка отменяется).
 * Клюёт только в жидкости, для которой есть таблица лута:
 * вода — ванильная {@code gameplay/fishing}; лава — {@code newfishing:gameplay/lava_fishing} (только в Незере и только на
 * незеритовой леске); другая жидкость {@code ns:path} — {@code ns:gameplay/fishing/path} (если такая таблица есть).
 * Для пустоты (Край, Y от 10 до 50) нужны фантомная леска и эндер-поплавок (остальные поплавки тонут): ловит по таблице {@code newfishing:gameplay/void_fishing}.
 * После поклёвки начинается мини-игра вытаскивания (FishFight, клиент — FishingFightClient): выдохшуюся рыбу подтягивают
 * до твёрдого блока; обычная леска рвётся от натяжения или расстояния, незеритовая и фантомная нет. На незеритовом крючке рыба втрое дольше не срывается с ослабленной лески.
 * Наследует FishingHook, чтобы игрок (player.fishing) и рендерер работали как с обычным.
 */
public class NetheriteFishingHook extends FishingHook {
    public static final ResourceKey<LootTable> LAVA_FISHING = lootKey(NewFishing.MODID, "gameplay/lava_fishing");
    public static final ResourceKey<LootTable> VOID_FISHING = lootKey(NewFishing.MODID, "gameplay/void_fishing");
    /** Зона пустоты в Крае: поплавок «застревает» на любой высоте в этом диапазоне. */
    public static final double VOID_MIN_Y = 10.0;
    public static final double VOID_MAX_Y = 50.0;
    /** Дальше этого расстояния от игрока (по горизонтали) поплавок в пустоте разворачивается к нему; вдвое дальше — леска обрывается. */
    private static final double VOID_LEASH = 40.0;

    // Время ожидания (в тиках). Вода — как в ваниле, лава быстрее. Подбирается на глаз.
    private static final int LAVA_LURE_MIN = 300;
    private static final int LAVA_LURE_MAX = 1200;
    private static final int WATER_LURE_MIN = 100;
    private static final int WATER_LURE_MAX = 600;
    private static final int VOID_LURE_MIN = 300;
    private static final int VOID_LURE_MAX = 1000;
    private static final int HOOKED_MIN = 20;
    private static final int HOOKED_MAX = 80;
    private static final int BITE_MIN = 20;
    private static final int BITE_MAX = 40;
    /** Во сколько раз дольше держится добыча на незеритовом крючке. */
    private static final int BITE_MULTIPLIER = 3;

    /** Какие детали удочки установлены (биты), синхронизируется с клиентом: от этого зависит и физика поплавка, и вид. */
    private static final EntityDataAccessor<Integer> PARTS =
            SynchedEntityData.defineId(NetheriteFishingHook.class, EntityDataSerializers.INT);
    private static final int PART_NETHERITE_LINE = 1;
    private static final int PART_PHANTOM_LINE = 2;
    private static final int PART_NETHERITE_HOOK = 4;
    private static final int PART_ENDER_HOOK = 8;
    private static final EntityDataAccessor<Boolean> BITING =
            SynchedEntityData.defineId(NetheriteFishingHook.class, EntityDataSerializers.BOOLEAN);
    /** Мини-игра вытаскивания (FishFight): идёт ли бой и натяжение лески 0…1 — для управления и звука натяжения на клиенте. */
    private static final EntityDataAccessor<Boolean> FIGHTING =
            SynchedEntityData.defineId(NetheriteFishingHook.class, EntityDataSerializers.BOOLEAN);
    /** Куда нужно вести удочку против рывка рыбы (единичный вектор на экране, (0, 0) — рыба отдыхает); для тяжёлого хода удочки в FishingFightClient. */
    /** Сложность рыбы (вода 1, лава 1,4, пустота 1,6): клиент от неё зависит дрожание прицела. */
    private static final EntityDataAccessor<Float> FISH_DIFFICULTY =
            SynchedEntityData.defineId(NetheriteFishingHook.class, EntityDataSerializers.FLOAT);
    /** Силы рыбы (0…1) для полоски «Сила рыбы». */
    private static final EntityDataAccessor<Float> FISH_STAMINA =
            SynchedEntityData.defineId(NetheriteFishingHook.class, EntityDataSerializers.FLOAT);
    /** Фаза боя для интерфейса: 0 спокойная, 1 рывок, 2 выдохлась. */
    private static final EntityDataAccessor<Integer> FISH_PHASE =
            SynchedEntityData.defineId(NetheriteFishingHook.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> FISH_REQ_X =
            SynchedEntityData.defineId(NetheriteFishingHook.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> FISH_REQ_Y =
            SynchedEntityData.defineId(NetheriteFishingHook.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> TENSION =
            SynchedEntityData.defineId(NetheriteFishingHook.class, EntityDataSerializers.FLOAT);
    /** Предопределённый улов для зелья сонара: первый предмет (название рисуется только владельцу с эффектом). */
    private static final EntityDataAccessor<ItemStack> CATCH =
            SynchedEntityData.defineId(NetheriteFishingHook.class, EntityDataSerializers.ITEM_STACK);
    /** Сколько тиков сонар показывает улов после поклёвки. */
    public static final int SONAR_SHOW_TICKS = 60;
    /** Клиент: тик, когда пришёл улов поклёвки (от него отсчитываются 3 секунды показа сонара). */
    private int catchShownTick = Integer.MIN_VALUE / 2;

    private int outOfFluidTime;
    private int nibble;
    /** Уже сказали, что рыбы здесь нет и попадётся только мусор (раз за заброс). */
    private boolean noFishHint;
    private int timeUntilLured;
    private int timeUntilHooked;
    private float fishAngle;
    /** Удача лута и множитель ожидания рыбы из очков рыбалки (FishingScore), считаются при забросе. */
    /** Сила рыбалки при забросе; прикормка в месте поплавка добавляется отдельно, см. FishWaters.feedPower. */
    private double score;
    /** Наживка: 0 подходит, 1 нет наживки, 2 наживка не для этого измерения. Обновляется раз в 10 тиков. */
    private int baitState = 1;
    /** Где клюнуло: рыба убывает из этого чанка, даже если в бою уплыла в соседний. */
    private BlockPos bitePos = BlockPos.ZERO;
    /** Рукотворный водоём под поплавком уже проверен (раз за заброс). */
    private boolean waterChecked;
    private boolean noFish;
    /** Сколько тиков поплавок ждёт в жидкости без подходящей наживки (подсказка через 5 секунд, один раз). */
    private int noBaitTicks;
    private static final int NO_BAIT_HINT_TICKS = 100;
    /** Шанс, что наживка потратится после улова. */
    private static final float BAIT_USE_CHANCE = 1.0F / 3.0F;
    private boolean flying = true;
    private ResourceKey<LootTable> biteTable;
    private boolean biteInVoid;
    /**
     * Предопределённый дроп: улов тянется из таблицы в момент поклёвки (rollLoot), а не в момент вытаскивания. По нему решается,
     * какая будет мини-игра (рыба — бой, мусор и сокровище — просто намотать), и его же получит игрок. Пригодится и дальше
     * (подсказки по улову, сонар и т.п.).
     */
    private List<ItemStack> predictedLoot;
    private boolean predictedFish;
    /** Тик начала боя: берег засчитывается не сразу, а через 10 тиков. */
    private int fightStartTick;
    private Vec3 voidAnchor;
    private int jerkCooldown;
    private int dashTicks;
    private int dashDuration;
    private double dashDistance;
    private Vec3 dashDir = Vec3.ZERO;
    private boolean dashFast;
    /** Состояние боя с рыбой (только на сервере); null — боя нет. */
    private FishFight fight;

    public NetheriteFishingHook(EntityType<NetheriteFishingHook> type, Level level) {
        super(type, level);
    }

    private static ResourceKey<LootTable> lootKey(String namespace, String path) {
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    /** Создаёт поплавок и «бросает» его от игрока (повторяет бросок ванильного). */
    public static NetheriteFishingHook cast(Player player, Level level, double score, boolean netheriteLine, boolean phantomLine, boolean netheriteHook, boolean enderHook) {
        NetheriteFishingHook hook = new NetheriteFishingHook(ModEntities.NETHERITE_FISHING_HOOK.get(), level);
        hook.score = score;
        hook.baitState = baitStateOf(player, level);
        hook.getEntityData().set(PARTS, (netheriteLine ? PART_NETHERITE_LINE : 0) | (phantomLine ? PART_PHANTOM_LINE : 0)
                | (netheriteHook ? PART_NETHERITE_HOOK : 0) | (enderHook ? PART_ENDER_HOOK : 0));
        hook.setOwner(player);
        player.fishing = hook;

        float xRot = player.getXRot();
        float yRot = player.getYRot();
        float f2 = Mth.cos(-yRot * ((float) Math.PI / 180F) - (float) Math.PI);
        float f3 = Mth.sin(-yRot * ((float) Math.PI / 180F) - (float) Math.PI);
        float f4 = -Mth.cos(-xRot * ((float) Math.PI / 180F));
        float f5 = Mth.sin(-xRot * ((float) Math.PI / 180F));
        double x = player.getX() - (double) f3 * 0.3;
        double y = player.getEyeY();
        double z = player.getZ() - (double) f2 * 0.3;
        hook.moveTo(x, y, z, yRot, xRot);
        Vec3 motion = new Vec3(-f3, Mth.clamp(-(f5 / f4), -5.0F, 5.0F), -f2);
        double length = motion.length();
        motion = motion.multiply(
                0.6 / length + level.random.triangle(0.5, 0.0103365),
                0.6 / length + level.random.triangle(0.5, 0.0103365),
                0.6 / length + level.random.triangle(0.5, 0.0103365));
        hook.setDeltaMovement(motion);
        hook.setYRot((float) (Mth.atan2(motion.x, motion.z) * 180.0F / (float) Math.PI));
        hook.setXRot((float) (Mth.atan2(motion.y, motion.horizontalDistance()) * 180.0F / (float) Math.PI));
        hook.yRotO = hook.getYRot();
        hook.xRotO = hook.getXRot();
        return hook;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BITING, false);
        builder.define(PARTS, 0);
        builder.define(FIGHTING, false);
        builder.define(TENSION, 0.0F);
        builder.define(FISH_DIFFICULTY, 1.0F);
        builder.define(FISH_PHASE, 0);
        builder.define(FISH_STAMINA, 1.0F);
        builder.define(FISH_REQ_X, 0.0F);
        builder.define(FISH_REQ_Y, 0.0F);
        builder.define(CATCH, ItemStack.EMPTY);
    }

    /** Для рендерера: рисовать поплавок с текстурой незеритового крючка. */
    public boolean hasNetheriteHookTexture() {
        return this.hasNetheriteHook();
    }

    /** Для рендерера: поплавок с текстурой эндер-крючка. */
    public boolean hasEnderHookTexture() {
        return this.hasEnderHook();
    }

    /** Цвет лески для рендерера: 0 обычная, 1 незеритовая, 2 фантомная. */
    public int lineColorKind() {
        return this.hasPhantomLine() ? 2 : this.hasNetheriteLine() ? 1 : this.isGarland() ? 3 : 0;
    }

    /** Идёт мини-игра вытаскивания (клиент: камера на поплавке, мышь водит удочку, ЛКМ тянет, ПКМ отпускает). */
    public boolean isFighting() {
        return this.getEntityData().get(FIGHTING);
    }

    /** Рыба выдохлась: её можно тянуть на берег (подсказка в интерфейсе). */
    public boolean fightExhausted() {
        return this.getEntityData().get(FISH_PHASE) == 2;
    }

    public float fightDifficulty() {
        return this.getEntityData().get(FISH_DIFFICULTY);
    }

    public float fightReqX() {
        return this.getEntityData().get(FISH_REQ_X);
    }

    public float fightReqY() {
        return this.getEntityData().get(FISH_REQ_Y);
    }

    public float fightStamina() {
        return this.getEntityData().get(FISH_STAMINA);
    }

    public float fightTension() {
        return this.getEntityData().get(TENSION);
    }

    /** Леска не рвётся от натяжения (незеритовая и фантомная): на пределе бой просто затягивается. */
    public boolean hasUnbreakableLine() {
        return this.hasNetheriteLine() || this.hasPhantomLine();
    }

    /** Ввод игрока из пакета FightInputPayload (сервер): action 0 ничего, 1 тянуть; rodX, rodY −1…1 — положение удочки на экране. */
    public void setFightInput(int action, float rodX, float rodY) {
        if (this.fight != null) {
            this.fight.input = Mth.clamp(action, 0, 2);
            this.fight.rodX = Mth.clamp(rodX, -1.0F, 1.0F);
            this.fight.rodY = Mth.clamp(rodY, -1.0F, 1.0F);
        }
    }

    private boolean hasNetheriteLine() {
        return (this.getEntityData().get(PARTS) & PART_NETHERITE_LINE) != 0;
    }

    private boolean hasPhantomLine() {
        return (this.getEntityData().get(PARTS) & PART_PHANTOM_LINE) != 0;
    }

    /** Перламутровый крючок: вид поплавка (0 белый, 1 чёрный, 2 розовый), −1 если крючок другой. Биты 16/32/64 в PARTS. */
    public void setPearl(int pearl) {
        if (pearl < 0 || pearl > 2) return;
        this.getEntityData().set(PARTS, this.getEntityData().get(PARTS) | (16 << pearl));
    }

    /** Ёлочная игрушка (рескин обычного крючка): бит 128 в PARTS. */
    public void setOrnament(boolean ornament) {
        if (ornament) this.getEntityData().set(PARTS, this.getEntityData().get(PARTS) | 128);
    }

    /** Гирляндовая леска (рескин обычной): бит 256 в PARTS, леска рисуется зелёной с огоньками. */
    public void setGarland(boolean garland) {
        if (garland) this.getEntityData().set(PARTS, this.getEntityData().get(PARTS) | 256);
    }

    public boolean isGarland() {
        return (this.getEntityData().get(PARTS) & 256) != 0;
    }

    public boolean isOrnament() {
        return (this.getEntityData().get(PARTS) & 128) != 0;
    }

    public int pearlKind() {
        int parts = this.getEntityData().get(PARTS);
        for (int i = 0; i < 3; i++) {
            if ((parts & (16 << i)) != 0) return i;
        }
        return -1;
    }

    private boolean hasNetheriteHook() {
        return (this.getEntityData().get(PARTS) & PART_NETHERITE_HOOK) != 0;
    }

    private boolean hasEnderHook() {
        return (this.getEntityData().get(PARTS) & PART_ENDER_HOOK) != 0;
    }

    private boolean isBiting() {
        return this.getEntityData().get(BITING);
    }

    private void setBiting(boolean biting) {
        this.getEntityData().set(BITING, biting);
    }

    private boolean shouldStop(Player player) {
        // леска не ограничивает дальность; но другое измерение, убранная удочка или вытащенная из неё леска/крючок прекращают рыбалку
        if (player.isRemoved() || !player.isAlive() || player.level() != this.level()) return true;
        // осмотр удочки дорогой по сравнению с остальным, поэтому раз в 10 тиков; мгновенная отмена идёт по событию извлечения детали
        if (this.tickCount % 10 != 0) return false;
        if (!RodMods.holdsFishableRod(player)) return true;
        this.baitState = baitStateOf(player, this.level()); // наживку могли насадить уже во время рыбалки
        return false;
    }

    private static int baitStateOf(Player player, Level level) {
        ItemStack bait = RodMods.get(RodMods.heldRod(player)).bait();
        if (bait.isEmpty()) return 1;
        return com.sinscold.newfishing.item.FishingScore.baitWorks(bait, level) ? 0 : 2;
    }

    /** Таблица лута для жидкости в этой точке или null, если здесь не клюёт. */
    private ResourceKey<LootTable> tableFor(FluidState state, boolean inVoid) {
        if (inVoid) {
            return this.hasPhantomLine() ? VOID_FISHING : null; // inVoid бывает только у эндер-поплавка
        }
        if (state.is(FluidTags.LAVA)) {
            // клёв и анимации в лаве везде (на незеритовой леске), а улов только в Незере (см. retrieve)
            return this.hasNetheriteLine() ? LAVA_FISHING : null;
        }
        if (state.is(FluidTags.WATER)) {
            return BuiltInLootTables.FISHING;
        }
        Fluid fluid = state.getType() instanceof FlowingFluid flowing ? flowing.getSource() : state.getType();
        ResourceLocation id = BuiltInRegistries.FLUID.getKey(fluid);
        ResourceKey<LootTable> key = lootKey(id.getNamespace(), "gameplay/fishing/" + id.getPath());
        LootTable table = this.level().getServer() == null ? LootTable.EMPTY
                : this.level().getServer().reloadableRegistries().getLootTable(key);
        return table == LootTable.EMPTY ? null : key;
    }

    @Override
    public void tick() {
        Player player = this.getPlayerOwner();
        if (player == null) {
            this.discard();
            return;
        }
        if (!this.level().isClientSide && this.shouldStop(player)) {
            this.discard();
            return;
        }
        if (player.fishing == null) {
            player.fishing = this;
        }

        this.baseTick();

        // зацепили существо: висим на нём
        Entity hooked = this.getHookedIn();
        if (hooked != null) {
            if (hooked.isRemoved() || hooked.level().dimension() != this.level().dimension()) {
                this.discard();
                return;
            }
            this.setDeltaMovement(Vec3.ZERO);
            this.setPos(hooked.getX(), hooked.getY(0.8), hooked.getZ());
            return;
        }

        BlockPos pos = this.blockPosition();
        FluidState fluid = this.level().getFluidState(pos);
        boolean inFluid = !fluid.isEmpty();
                // в пустоте парит только эндер-поплавок; остальные поплавки тонут (падают в бездну)
        boolean inVoid = this.hasEnderHook() && !inFluid && this.level().dimension() == Level.END && this.getY() <= VOID_MAX_Y;
        // след за поплавком в бою: частицы создаются на клиенте по его реальному (отрисованному) положению, а не по серверному,
        // иначе из-за интерполяции они не совпадают с поплавком; пока он движется, на жидкости остаются частицы ParticleTypes.FISHING
        // (та же анимация, что у подплывающей рыбы), в лаве — LAVA, в пустоте — PORTAL
        if (this.level().isClientSide && this.isFighting() && (inFluid || inVoid)
                && Math.hypot(this.getX() - this.xo, this.getZ() - this.zo) > 0.02) {
            if (inVoid) {
                this.level().addParticle(ParticleTypes.PORTAL, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
            } else if (fluid.is(FluidTags.LAVA)) {
                this.level().addParticle(ParticleTypes.LAVA, this.getX(), this.getY() + 0.1, this.getZ(), 0.0, 0.0, 0.0);
            } else {
                this.level().addParticle(ParticleTypes.FISHING, this.getX(), this.getY() + 0.1, this.getZ(), 0.0, 0.0, 0.0);
            }
        }
        boolean floating = inFluid || inVoid;
        float height = inFluid ? fluid.getHeight(this.level(), pos) : 0.0F;

        // в лаве выдерживает только полный незеритовый комплект: любая другая леска сгорает сразу, обычный крючок тоже
        if (inFluid && fluid.is(FluidTags.LAVA) && !(this.hasNetheriteLine() && this.hasNetheriteHook())) {
            if (!this.level().isClientSide) {
                LineBreak.burn(player, this, !this.hasNetheriteLine());
            }
            return;
        }

        if (this.flying) {
            if (floating) {
                if (!this.level().isClientSide && inFluid && fluid.is(FluidTags.LAVA)) {
                    this.playSound(ModSounds.LAVA_BLOP.get(), 1.0F, 1.0F);
                }
                this.setDeltaMovement(this.getDeltaMovement().multiply(0.3, 0.2, 0.3));
                this.flying = false;
                return;
            }
            if (!this.level().isClientSide) {
                HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
                if (hit.getType() != HitResult.Type.MISS) {
                    this.onHit(hit);
                }
            }
        } else {
            Vec3 motion = this.getDeltaMovement();
            if (inVoid) {
                // в пустоте нет поверхности: поплавок повисает и дёргается рывками на небольшое расстояние
                this.setDeltaMovement(motion.x * 0.9, motion.y * 0.6, motion.z * 0.9);
                if (!this.level().isClientSide && this.fight == null) {
                    this.voidTick();
                }
            } else if (!inFluid) {
                // над жидкостью плавучести нет: только затухание по горизонтали, вертикаль даёт гравитация
                this.setDeltaMovement(motion.x * 0.9, motion.y, motion.z * 0.9);
            } else {
                // поверхность жидкости: поднимаемся вверх по столбцу, пока жидкость того же вида
                int topY = pos.getY();
                while (topY - pos.getY() < 16
                        && this.level().getFluidState(new BlockPos(pos.getX(), topY + 1, pos.getZ())).getType().isSame(fluid.getType())) {
                    topY++;
                }
                BlockPos topPos = new BlockPos(pos.getX(), topY, pos.getZ());
                double surface = topY + this.level().getFluidState(topPos).getHeight(this.level(), topPos);
                double d0 = this.getY() + motion.y - surface;
                if (Math.abs(d0) < 0.01) {
                    d0 += Math.signum(d0) * 0.1;
                }
                double vy = motion.y - d0 * this.random.nextFloat() * 0.2;
                if (d0 < -0.3) {
                    vy += Math.min(0.08, -d0 * 0.1); // ушёл глубоко: дополнительно выталкиваем к поверхности
                }
                this.setDeltaMovement(motion.x * 0.9, vy, motion.z * 0.9);
            }
            if (this.fight != null && !this.level().isClientSide) {
                // идёт бой: рыба водит поплавок, игрок тянет или отпускает (FishFight)
                if (this.isBiting()) {
                    this.setDeltaMovement(this.getDeltaMovement().add(0.0, -0.1 * this.random.nextFloat() * this.random.nextFloat(), 0.0));
                }
                if (!this.fightTick(player, inFluid, inVoid, fluid)) {
                    return;
                }
            } else if (floating) {
                this.outOfFluidTime = Math.max(0, this.outOfFluidTime - 1);
                if (this.isBiting()) {
                    this.setDeltaMovement(this.getDeltaMovement().add(0.0, -0.1 * this.random.nextFloat() * this.random.nextFloat(), 0.0));
                }
                if (!this.level().isClientSide) {
                    ResourceKey<LootTable> table = this.tableFor(fluid, inVoid);
                    if (table != null) {
                        this.catchingFish(pos, fluid, inVoid, table);
                    }
                }
            } else {
                this.outOfFluidTime = Math.min(10, this.outOfFluidTime + 1);
            }
        }

        if (!floating) {
            this.setDeltaMovement(this.getDeltaMovement().add(0.0, -0.03, 0.0));
        }
        this.move(MoverType.SELF, this.getDeltaMovement());
        if (this.fight != null && !this.level().isClientSide) {
            this.landFishIfAshore(player);
            if (this.isRemoved()) return;
        }
        this.updateRotation();
        if (this.flying && (this.onGround() || this.horizontalCollision)) {
            this.setDeltaMovement(Vec3.ZERO);
        }
        this.setDeltaMovement(this.getDeltaMovement().scale(0.92));
        this.reapplyPosition();
        // зона пустоты по высоте ограничена жёстко: ниже нижней границы поплавок поднимается обратно
        if (inVoid && !this.flying && this.getY() < VOID_MIN_Y + 0.5) {
            this.setPos(this.getX(), VOID_MIN_Y + 0.5, this.getZ());
            this.setDeltaMovement(this.getDeltaMovement().x, Math.max(0.0, this.getDeltaMovement().y), this.getDeltaMovement().z);
        }
    }

    /**
     * Рывок в случайную сторону на distance блоков за duration тиков. Обычный рывок: разгон и плавное замедление
     * (скорость ~ 6u(1−u)); при поклёвке (fast): резкий старт и быстрое затухание. Если поплавок ушёл далеко от места
     * остановки, рывок направлен обратно.
     */
    private void startDash(double distance, int duration, boolean fast) {
        Player owner = this.getPlayerOwner();
        double ownerDistance = owner == null ? 0.0 : Math.hypot(owner.getX() - this.getX(), owner.getZ() - this.getZ());
        if (owner != null && ownerDistance > VOID_LEASH) {
            // слишком далеко от игрока: рывок в его сторону
            this.dashDir = new Vec3(owner.getX() - this.getX(), (owner.getY() + 20.0 - this.getY()) * 0.2, owner.getZ() - this.getZ()).normalize();
        } else if (this.voidAnchor != null && this.position().distanceTo(this.voidAnchor) > 40.0) {
            this.dashDir = this.voidAnchor.subtract(this.position()).normalize();
        } else {
            double angle = this.random.nextDouble() * Math.PI * 2.0;
            this.dashDir = new Vec3(Math.cos(angle), (this.random.nextDouble() - 0.5) * 0.1, Math.sin(angle)).normalize();
        }
        // не выходить за границы зоны по высоте
        if (this.getY() > VOID_MAX_Y - 3.0) {
            this.dashDir = new Vec3(this.dashDir.x, -0.3, this.dashDir.z).normalize();
        } else if (this.getY() < VOID_MIN_Y + 3.0) {
            this.dashDir = new Vec3(this.dashDir.x, 0.3, this.dashDir.z).normalize();
        }
        this.dashDistance = distance;
        this.dashDuration = duration;
        this.dashTicks = duration;
        this.dashFast = fast;
    }

    /** Поведение поплавка в зоне пустоты: рывки на 1–3 блока и одиночные частицы эндер-жемчуга из поплавка. */
    private void voidTick() {
        if (this.voidAnchor == null) {
            this.voidAnchor = this.position();
            NewFishing.LOGGER.info("Поплавок в зоне пустоты на высоте Y={} (зона {}…{})", this.getY(), VOID_MIN_Y, VOID_MAX_Y);
        }
        Player leashOwner = this.getPlayerOwner();
        if (leashOwner != null && Math.hypot(leashOwner.getX() - this.getX(), leashOwner.getZ() - this.getZ()) > VOID_LEASH * 2.0) {
            this.discard(); // леска оборвалась от слишком большого расстояния
            return;
        }
        if (this.dashTicks > 0) {
            double u = ((double) (this.dashDuration - this.dashTicks) + 0.5) / (double) this.dashDuration;
            double profile = this.dashFast ? 3.0 * (1.0 - u) * (1.0 - u) : 6.0 * u * (1.0 - u);
            this.setDeltaMovement(this.dashDir.scale(this.dashDistance * profile / (double) this.dashDuration));
            this.dashTicks--;
            // одиночная частица, вылетающая из поплавка
            ((ServerLevel) this.level()).sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 0.1, this.getZ(), 0,
                    (this.random.nextDouble() - 0.5) * 2.0, this.random.nextDouble() - 0.3, (this.random.nextDouble() - 0.5) * 2.0, 0.5);
        } else if (this.jerkCooldown-- <= 0) {
            this.jerkCooldown = 20 + this.random.nextInt(50);
            double distance = 2.0 + this.random.nextDouble() * 3.0; // 2–5 блоков, средняя скорость 0,15 блока/тик
            this.startDash(distance, (int) Math.ceil(distance / 0.15), false);
        }
    }

    private void catchingFish(BlockPos pos, FluidState fluid, boolean inVoid, ResourceKey<LootTable> table) {
        ServerLevel serverLevel = (ServerLevel) this.level();
        boolean lava = !inVoid && fluid.is(FluidTags.LAVA);
        if (this.nibble > 0) {
            this.nibble--;
            if (inVoid && this.nibble % 6 == 0) {
                // пока клюёт в пустоте, из поплавка идёт мерцание: видно, что пора вытаскивать
                serverLevel.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.3, this.getZ(), 3, 0.15, 0.2, 0.15, 0.03);
            }
            if (this.nibble <= 0) {
                this.timeUntilLured = 0;
                this.timeUntilHooked = 0;
                this.setBiting(false);
                this.clearPrediction(); // не подсекли: рыба ушла, со следующей поклёвкой будет другой улов
            }
        } else if (this.timeUntilHooked > 0) {
            this.timeUntilHooked--;
            if (this.timeUntilHooked > 0) {
                this.fishAngle += (float) this.random.triangle(0.0, 9.188);
                float angle = this.fishAngle * ((float) Math.PI / 180F);
                float sin = Mth.sin(angle);
                float cos = Mth.cos(angle);
                double px = this.getX() + (double) (sin * (float) this.timeUntilHooked * 0.1F);
                double py = (double) ((float) Mth.floor(this.getY()) + 1.0F);
                double pz = this.getZ() + (double) (cos * (float) this.timeUntilHooked * 0.1F);
                // ванильная анимация подплывающей рыбы одна для воды, лавы и пустоты: рыба кружит и подплывает,
                // за ней тянутся две полоски частиц (в пустоте поверхности нет, поэтому берём высоту поплавка)
                if (inVoid) {
                    py = this.getY();
                }
                if (inVoid || !serverLevel.getFluidState(BlockPos.containing(px, py - 1.0, pz)).isEmpty()) {
                    if (!inVoid && !lava && this.random.nextFloat() < 0.15F) {
                        serverLevel.sendParticles(ParticleTypes.BUBBLE, px, py - 0.1, pz, 1, sin, 0.1, cos, 0.0);
                    }
                    float dx = sin * 0.04F;
                    float dz = cos * 0.04F;
                    // частицы подплывающей рыбы берутся от жидкости: вода, лава, пустота (портальные частицы)
                    if (lava) {
                        serverLevel.sendParticles(ParticleTypes.LAVA, px, py, pz, 1, 0.05, 0.0, 0.05, 0.0);
                        serverLevel.sendParticles(ParticleTypes.LAVA, px, py, pz, 1, 0.05, 0.0, 0.05, 0.0);
                    } else {
                        net.minecraft.core.particles.SimpleParticleType trail = inVoid ? ParticleTypes.PORTAL : ParticleTypes.FISHING;
                        serverLevel.sendParticles(trail, px, py, pz, 0, dz, 0.01, -dx, 1.0);
                        serverLevel.sendParticles(trail, px, py, pz, 0, -dz, 0.01, dx, 1.0);
                    }
                }
            } else {
                double y = this.getY() + 0.5;
                int count = (int) (1.0F + this.getBbWidth() * 20.0F);
                if (inVoid) {
                    this.playSound(SoundEvents.ENDER_EYE_DEATH, 1.0F, 1.0F); // звук разбивающегося глаза эндера: пора вытаскивать
                    this.playSound(SoundEvents.ENDERMAN_TELEPORT, 0.3F, 1.5F);
                    serverLevel.sendParticles(ParticleTypes.END_ROD, this.getX(), y, this.getZ(), 24, 0.3, 0.3, 0.3, 0.12);
                    this.startDash(6.0 + this.random.nextDouble() * 4.0, 12, true); // при поклёвке резко улетает в сторону
                    serverLevel.sendParticles(ParticleTypes.PORTAL, this.getX(), y, this.getZ(), count * 2, this.getBbWidth(), 0.0, this.getBbWidth(), 0.2);
                } else if (lava) {
                    this.playSound(ModSounds.LAVA_BULB.get(), 1.0F, 1.0F);
                    serverLevel.sendParticles(ParticleTypes.LAVA, this.getX(), y, this.getZ(), count, this.getBbWidth(), 0.0, this.getBbWidth(), 0.2);
                    serverLevel.sendParticles(ParticleTypes.FLAME, this.getX(), y, this.getZ(), count, this.getBbWidth(), 0.0, this.getBbWidth(), 0.2);
                } else {
                    this.playSound(SoundEvents.FISHING_BOBBER_SPLASH, 0.25F, 1.0F + (this.random.nextFloat() - this.random.nextFloat()) * 0.4F);
                    serverLevel.sendParticles(ParticleTypes.BUBBLE, this.getX(), y, this.getZ(), count, this.getBbWidth(), 0.0, this.getBbWidth(), 0.2);
                    serverLevel.sendParticles(ParticleTypes.FISHING, this.getX(), y, this.getZ(), count, this.getBbWidth(), 0.0, this.getBbWidth(), 0.2);
                }
                // поклёвка: окно, в которое нужно нажать ПКМ (подсечка, hookFish), иначе рыба уйдёт
                this.biteTable = table;
                this.bitePos = pos;
                this.biteInVoid = inVoid;
                if (table != LAVA_FISHING || this.level().dimension() == Level.NETHER) {
                    this.rollLoot();
                } else {
                    this.showPrediction(this.getPlayerOwner(), List.of()); // в лаве вне Незера улова нет: сонар так и скажет
                }
                this.nibble = Mth.nextInt(this.random, BITE_MIN, BITE_MAX) * BITE_MULTIPLIER;
                this.setBiting(true);
            }
        } else if (this.timeUntilLured > 0) {
            this.timeUntilLured--;
            if (this.timeUntilLured <= 0 && this.noFish) {
                this.noFish = false; // ждали не рыбу, а её возвращения: в следующий тик посмотрим снова
            } else if (this.timeUntilLured <= 0) {
                this.fishAngle = Mth.nextFloat(this.random, 0.0F, 360.0F);
                this.timeUntilHooked = Mth.nextInt(this.random, HOOKED_MIN, HOOKED_MAX);
            }
        } else if (this.baitState != 0) {
            // без подходящей наживки рыба к поплавку не плывёт; через 5 секунд подсказка (один раз за заброс)
            if (++this.noBaitTicks == NO_BAIT_HINT_TICKS && this.getPlayerOwner() != null) {
                this.getPlayerOwner().displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        this.baitState == 1 ? "message.newfishing.forgot_bait" : "message.newfishing.bait_wrong_dimension"), true);
            }
        } else {
            boolean water = table == BuiltInLootTables.FISHING;
            if (water && !this.waterChecked) {
                this.waterChecked = true;
                FishWaters.onCast(serverLevel, pos);
            }
            if (water && !FishWaters.hasCatch(serverLevel, pos)) {
                // выловили и рыбу, и мусор: никто не клюёт, проверим снова через 5 секунд
                this.timeUntilLured = 100;
                this.noFish = true;
                if (this.getPlayerOwner() != null) {
                    this.getPlayerOwner().displayClientMessage(net.minecraft.network.chat.Component.translatable("message.newfishing.no_fish_left"), true);
                }
                return;
            }
            if (water && !this.noFishHint && !FishWaters.hasFish(serverLevel, pos)) {
                this.noFishHint = true;
                if (this.getPlayerOwner() != null) {
                    this.getPlayerOwner().displayClientMessage(net.minecraft.network.chat.Component.translatable("message.newfishing.only_litter_left"), true);
                }
            }
            int min = inVoid ? VOID_LURE_MIN : lava ? LAVA_LURE_MIN : WATER_LURE_MIN;
            int max = inVoid ? VOID_LURE_MAX : lava ? LAVA_LURE_MAX : WATER_LURE_MAX;
            double power = this.score + (water ? FishWaters.feedPower(serverLevel, pos) : 0.0);
            this.timeUntilLured = Math.max(10, (int) (Mth.nextInt(this.random, min, max) * com.sinscold.newfishing.item.FishingScore.waitFactor(power) * (water ? FishWaters.waitFactor(serverLevel, pos) : 1.0)));
        }
    }

    @Override
    public int retrieve(ItemStack rod) {
        Player player = this.getPlayerOwner();
        if (this.level().isClientSide || player == null || this.shouldStop(player)) {
            return 0;
        }
        int damage = 0;
        Entity hooked = this.getHookedIn();
        if (hooked != null) {
            // подтягиваем зацепленное существо к игроку
            Vec3 pull = new Vec3(player.getX() - this.getX(), player.getY() - this.getY(), player.getZ() - this.getZ()).scale(0.1);
            if (hooked instanceof Beetle beetle) beetle.yank(pull); // жук сам ведёт своё движение: отрываем его от поверхности
            else hooked.setDeltaMovement(hooked.getDeltaMovement().add(pull));
            damage = 5;
        } else if (this.nibble > 0 && this.biteTable == LAVA_FISHING && this.level().dimension() != Level.NETHER) {
            // в лаве вне Незера рыба клюёт, но улова нет
        } else if (this.fight != null) {
            return 0; // во время боя вытащить рыбу можно только вымотав её (ПКМ заблокирован)
        } else if (this.nibble > 0 && this.biteTable != null) {
            this.hookFish(); // запасной путь: обычно подсечку делает RodModsEvents через hookFish
            return 0;
        }
        this.discard();
        return damage;
    }

    /**
     * Скорость, с которой брошенный предмет (гравитация 0,04, сопротивление 0,98 за тик) за T тиков долетит из точки from в точку to.
     * Вертикаль линейна по начальной скорости, поэтому решается по двум пробным расчётам.
     */
    public static Vec3 arcVelocity(Vec3 from, Vec3 to) {
        double dx = to.x - from.x;
        double dz = to.z - from.z;
        double dy = to.y - from.y;
        double flat = Math.sqrt(dx * dx + dz * dz);
        int ticks = (int) Mth.clamp(10.0 + flat * 1.2, 10.0, 30.0);
        double sumDrag = (1.0 - Math.pow(0.98, ticks)) / 0.02;
        double hx = dx / sumDrag;
        double hz = dz / sumDrag;
        double y0 = simulateHeight(0.0, ticks);
        double y1 = simulateHeight(1.0, ticks);
        double vy = (dy - y0) / (y1 - y0);
        return new Vec3(hx, vy, hz);
    }

    private static double simulateHeight(double vy, int ticks) {
        double y = 0.0;
        for (int i = 0; i < ticks; i++) {
            vy -= 0.04;
            y += vy;
            vy *= 0.98;
        }
        return y;
    }

    /** Выдаёт улов по таблице поклёвки (летит к игроку), тратит наживку. Возвращает урон удочке. */
    private int giveCatch(Player player, ItemStack rod) {
        if (this.predictedLoot == null) {
            this.rollLoot(); // запасной путь: поклёвка не успела предопределить дроп
        }
        List<ItemStack> items = new java.util.ArrayList<>(this.predictedLoot);
        if (this.biteTable == BuiltInLootTables.FISHING) {
            FishWaters.take((ServerLevel) this.level(), this.bitePos, items);
        }
        this.catchToBucket(player, rod, items); // вода в другой руке: рыба попадает прямо в ведро
        for (ItemStack stack : items) {
            ItemEntity itemEntity = new ItemEntity(this.level(), this.getX(), this.getY(), this.getZ(), stack);
            itemEntity.setInvulnerable(true);
            // улов летит по дуге на блок, на котором стоит игрок (центр блока под ногами)
            itemEntity.setDeltaMovement(arcVelocity(this.position(), new Vec3(player.getBlockX() + 0.5, player.getY() + 0.1, player.getBlockZ() + 0.5)));
            this.level().addFreshEntity(itemEntity);
            this.level().addFreshEntity(new ExperienceOrb(this.level(), player.getX(), player.getY() + 0.5, player.getZ() + 0.5, this.random.nextInt(6) + 1));
            if (isFishItem(stack)) {
                player.awardStat(Stats.FISH_CAUGHT, 1);
            }
        }
        int damage = this.onGround() ? 2 : 1;
        this.useBait(rod);
        com.sinscold.newfishing.item.BaitBag.refillRod(player, rod);
        return damage;
    }

    /**
     * Если в руке, свободной от удочки, ведро с водой, первая подходящая рыба из улова не падает предметом, а оказывается
     * в ведре (ведро с водой заменяется ведром с рыбой). Тропические рыбы получают случайные цвет и узор.
     */
    private void catchToBucket(Player player, ItemStack rod, List<ItemStack> items) {
        net.minecraft.world.InteractionHand rodHand = rod == player.getMainHandItem()
                ? net.minecraft.world.InteractionHand.MAIN_HAND : net.minecraft.world.InteractionHand.OFF_HAND;
        net.minecraft.world.InteractionHand other = rodHand == net.minecraft.world.InteractionHand.MAIN_HAND
                ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
        if (!player.getItemInHand(other).is(Items.WATER_BUCKET)) return;
        for (int i = 0; i < items.size(); i++) {
            ItemStack fish = items.get(i);
            ItemStack bucket = null;
            if (fish.is(Items.COD)) bucket = new ItemStack(Items.COD_BUCKET);
            else if (fish.is(Items.SALMON)) bucket = new ItemStack(Items.SALMON_BUCKET);
            else if (fish.is(Items.PUFFERFISH)) bucket = new ItemStack(Items.PUFFERFISH_BUCKET);
            else if (fish.is(Items.TROPICAL_FISH)) {
                bucket = new ItemStack(Items.TROPICAL_FISH_BUCKET);
                // упакованный вариант: узор (форма + номер) | цвет тела << 16 | цвет узора << 24
                int variant = this.random.nextInt(2) | (this.random.nextInt(6) << 8)
                        | (this.random.nextInt(16) << 16) | (this.random.nextInt(16) << 24);
                net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA,
                        bucket, tag -> tag.putInt("BucketVariantTag", variant));
            } else if (fish.is(Items.AXOLOTL_BUCKET)) {
                bucket = fish.copyWithCount(1); // аксолотль из лута мода или другого мода: случайный окрас
                int variant = this.random.nextInt(5);
                net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA,
                        bucket, tag -> tag.putInt("Variant", variant));
            }
            if (bucket == null) continue;
            fish.shrink(1);
            if (fish.isEmpty()) items.remove(i);
            player.setItemInHand(other, bucket);
            return;
        }
    }

    /** После улова наживка тратится с шансом 1 к 3. */
    private void useBait(ItemStack rod) {
        RodMods mods = RodMods.get(rod);
        if (!mods.hasBait() || this.random.nextFloat() >= BAIT_USE_CHANCE) return;
        ItemStack bait = mods.bait().copy();
        bait.shrink(1);
        RodMods.set(rod, mods.withBait(bait));
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        Player player = this.getPlayerOwner();
        if (player != null && player.fishing == this) {
            player.fishing = null;
        }
        super.remove(reason);
    }

    // ---------- мини-игра вытаскивания ----------

    /** Идёт ли окно поклёвки, в которое можно подсечь (синхронизируется с клиентом через BITING). */
    public boolean canSetHook() {
        return this.isBiting() && !this.isFighting();
    }

    /**
     * Подсечка: игрок нажал ПКМ во время поклёвки — рыба на крючке, начинается бой (сервер).
     * В лаве вне Незера улова нет: поплавок просто убирается.
     */
    public void hookFish() {
        if (this.level().isClientSide || this.fight != null || this.nibble <= 0 || this.biteTable == null) return;
        if (this.biteTable == LAVA_FISHING && this.level().dimension() != Level.NETHER) {
            this.discard();
            return;
        }
        this.nibble = 0;
        if (!com.sinscold.newfishing.Config.miniGameEnabled()) {
            // мини-игра выключена в настройках: рыба вытаскивается сразу, обычная леска рвётся 1 к 7
            Player owner = this.getPlayerOwner();
            if (owner == null) {
                this.discard();
            } else if (LineBreak.shouldSnap(owner)) {
                LineBreak.announce(owner, this);
                this.discard();
            } else {
                this.landFish(owner);
            }
            return;
        }
        if (this.predictedLoot == null) {
            this.rollLoot();
        }
        this.startFight(this.biteTable, this.biteInVoid);
    }

    /** Живой улов: рыба (в том числе рыбы мода и морской ёж). Всё остальное (мусор, сокровище, ящики) — неживой улов. */
    public static boolean isFishItem(ItemStack stack) {
        return stack.is(ItemTags.FISHES) || stack.is(ModTags.NETHER_FISH) || stack.is(ModTags.VOID_FISH)
                || stack.is(com.sinscold.newfishing.registry.ModItems.SEA_URCHIN.get())
                || stack.is(com.sinscold.newfishing.registry.ModItems.OYSTER.get());
    }

    /** Предопределённый улов (копия) или пустой список, если поклёвки ещё не было. */
    public List<ItemStack> predictedLoot() {
        return this.predictedLoot == null ? List.of() : this.predictedLoot.stream().map(ItemStack::copy).toList();
    }

    /** Для рендерера (сонар): первый предмет улова, но только первые 3 секунды после поклёвки; иначе пусто. */
    public ItemStack sonarCatch() {
        return this.tickCount - this.catchShownTick < SONAR_SHOW_TICKS ? this.getEntityData().get(CATCH) : ItemStack.EMPTY;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (CATCH.equals(key) && !this.getEntityData().get(CATCH).isEmpty()) {
            this.catchShownTick = this.tickCount; // поклёвка: время показа считает сам клиент, без проверок на сервере
        }
    }

    /** Сообщает предопределённый улов клиенту (для сонара). */
    private void showPrediction(Player owner, List<ItemStack> items) {
        List<ItemStack> shown = items.stream().filter(st -> !st.isEmpty()).toList();
        this.getEntityData().set(CATCH, shown.isEmpty() ? ItemStack.EMPTY : shown.get(0).copy());
    }

    /** Сонар: зелье сонара или эндер-крючок в удочке (с ним зелье не нужно). Для рендерера тоже. */
    public boolean hasSonar(Player owner) {
        return this.hasEnderHook() || owner.hasEffect(com.sinscold.newfishing.registry.ModEffects.SONAR);
    }

    /** «Треска, Лосось» (без количества). */
    public static net.minecraft.network.chat.Component describe(List<ItemStack> stacks) {
        net.minecraft.network.chat.MutableComponent text = net.minecraft.network.chat.Component.empty();
        for (int i = 0; i < stacks.size(); i++) {
            if (i > 0) text.append(", ");
            ItemStack stack = stacks.get(i);
            text.append(stack.getHoverName());
        }
        return text;
    }

    private void clearPrediction() {
        this.predictedLoot = null;
        this.predictedFish = false;
        this.getEntityData().set(CATCH, ItemStack.EMPTY);
    }

    /** Будет ли это рыба (то есть полноценный бой), по предопределённому дропу. */
    public boolean predictsFish() {
        return this.predictedFish;
    }

    /** Предопределение дропа: тянет улов из таблицы поклёвки (с лавовым ящиком) и запоминает, рыба это или нет. */
    private void rollLoot() {
        Player owner = this.getPlayerOwner();
        ItemStack rod = owner == null ? ItemStack.EMPTY : RodMods.heldRod(owner);
        double power = this.score + (this.biteTable == BuiltInLootTables.FISHING ? FishWaters.feedPower((ServerLevel) this.level(), this.bitePos) : 0.0);
        LootParams params = new LootParams.Builder((ServerLevel) this.level())
                .withParameter(LootContextParams.ORIGIN, this.position())
                .withParameter(LootContextParams.TOOL, rod)
                .withParameter(LootContextParams.THIS_ENTITY, this)
                .withParameter(LootContextParams.ATTACKING_ENTITY, this.getOwner())
                .withLuck(com.sinscold.newfishing.item.FishingScore.lootLuck(power))
                .create(LootContextParamSets.FISHING);
        LootTable table = this.level().getServer().reloadableRegistries().getLootTable(this.biteTable);
        java.util.function.Supplier<List<ItemStack>> roll = () -> new java.util.ArrayList<>(table.getRandomItems(params));
        List<ItemStack> items = this.biteTable == BuiltInLootTables.FISHING
                ? FishWaters.roll((ServerLevel) this.level(), this.bitePos, roll) : roll.get();
        int luck = com.sinscold.newfishing.loot.LuckBonus.level(owner);
        double luckMultiplier = com.sinscold.newfishing.loot.LuckBonus.fishingMultiplier(owner); // перламутровый крючок
        // лавовый ящик: отдельный настраиваемый шанс (Config.LAVA_CRATE_CHANCE) плюс бонус «Удачи», заменяет обычный улов
        if (this.biteTable == LAVA_FISHING && this.random.nextDouble() < com.sinscold.newfishing.Config.lavaCrateChance()
                + com.sinscold.newfishing.loot.LuckBonus.crateBonus(luck) * luckMultiplier) {
            items = new java.util.ArrayList<>(List.of(new ItemStack(com.sinscold.newfishing.registry.ModItems.LOCKED_LAVA_CRATE.get())));
        }
        // эффект «Удача»: рыба по 2–3 за раз
        com.sinscold.newfishing.loot.LuckBonus.multiplyFish(items, luck, luckMultiplier, this.random);
        this.predictedLoot = items;
        this.predictedFish = items.stream().anyMatch(NetheriteFishingHook::isFishItem);
        this.showPrediction(owner, items);
        NewFishing.LOGGER.info("Предопределён улов: {} ({})", items, this.predictedFish ? "рыба — будет бой" : "не рыба — просто намотать");
    }

    /** Бой: рыба на крючке. Сложность зависит от того, где ловим. */
    private void startFight(ResourceKey<LootTable> table, boolean inVoid) {
        float difficulty = inVoid ? 1.6F : table == LAVA_FISHING ? 1.4F : 1.0F;
        // не рыба (мусор, сокровище, ящик): без рывков и напряжения, предмет просто наматывается ЛКМ (сложность 0 — удочка не дрожит)
        boolean fish = this.predictedFish;
        this.fight = new FishFight(difficulty, inVoid ? FishFight.MAX_DISTANCE_VOID : FishFight.MAX_DISTANCE, !fish);
        this.fightStartTick = this.tickCount;
        this.getEntityData().set(FISH_DIFFICULTY, fish ? difficulty : 0.0F);
        this.playSound(SoundEvents.FISHING_BOBBER_SPLASH, 0.5F, 0.8F);
        NewFishing.LOGGER.info("Мини-игра: {} на крючке, бой начался (таблица {}, сложность {})", fish ? "рыба" : "предмет (без сопротивления)", table.location(), difficulty);
        this.getEntityData().set(FIGHTING, true);
        this.getEntityData().set(TENSION, 0.0F);
        this.setBiting(true);
    }

    /**
     * Один тик боя (сервер). Рыба мечется или отдыхает (FishFight), игрок тянет, отпускает и водит удочкой.
     * Возвращает false, если поплавок убран (обрыв, рыба сорвалась). Улов — в landFishIfAshore после движения.
     */
    private boolean fightTick(Player player, boolean inFluid, boolean inVoid, FluidState fluid) {
        FishFight f = this.fight;
        Vec3 toPlayer = new Vec3(player.getX() - this.getX(), 0.0, player.getZ() - this.getZ());
        double distance = toPlayer.length();
        Vec3 toPlayerDir = distance < 1.0E-3 ? Vec3.ZERO : toPlayer.scale(1.0 / distance);
        FishFight.Result result = f.tick(this.random, toPlayerDir, distance, this.hasUnbreakableLine());
        if (this.tickCount % 40 == 0) {
            NewFishing.LOGGER.info("Мини-игра: {}, до игрока {} блоков (по горизонтали), ЛКМ {}", f.debug(), String.format("%.1f", distance), f.input == FishFight.INPUT_PULL);
        }

        // рыба мечется — поплавок притапливается; выдохлась — успокаивается
        this.setBiting(f.thrashing());

        Vec3 move = f.velocity();
        Vec3 motion = this.getDeltaMovement();
        this.setDeltaMovement(move.x, motion.y, move.z);
        this.updateFightData(f);

        if (result != FishFight.Result.CONTINUE) {
            NewFishing.LOGGER.info("Мини-игра: бой окончен ({}) через {} тиков", result, this.tickCount);
        }
        switch (result) {
            case SNAPPED -> {
                LineBreak.announce(player, this); // натяжение или расстояние больше, чем выдерживает обычная леска
                this.discard();
                return false;
            }
            default -> {
                return true;
            }
        }
    }

    /** Улов: рыбу подтянули ближе чем на CATCH_DISTANCE блок до игрока. Вызывается после движения поплавка. */
    private static final double CATCH_DISTANCE = 1.5;

    private void landFishIfAshore(Player player) {
        if (this.fight == null) return;
        // расстояние до игрока считается каждый тик по его реальному положению (по горизонтали, до границы тела игрока)
        double dx = Math.max(0.0, Math.abs(this.getX() - player.getX()) - player.getBbWidth() * 0.5);
        double dz = Math.max(0.0, Math.abs(this.getZ() - player.getZ()) - player.getBbWidth() * 0.5);
        // закинутая под ноги рыба сразу уходит стартовым рывком (FishFight.isOpeningDash), поэтому улов проверяется в любой фазе
        if (!this.fight.canLand()) return; // идёт стартовый рывок
        // выдохшаяся рыба подтянута к игроку (по горизонтали, высота не важна: поплавок может быть далеко внизу под обрывом)
        // или упёрлась в берег (поплавок уткнулся в блок сбоку, двигаясь к игроку)
        boolean shore = this.horizontalCollision && this.fight.shoreCatchAllowed() && this.tickCount - this.fightStartTick > 10;
        if (!shore && Math.hypot(dx, dz) > CATCH_DISTANCE) return;
        NewFishing.LOGGER.info("Мини-игра: рыба вытащена ({}, фаза {}, поплавок в {} блоках от игрока) через {} тиков", shore ? "коснулась берега" : "подтянута", this.fight.phaseCode(), Math.hypot(dx, dz), this.tickCount);
        this.landFish(player);
    }

    /** Улов: предметы летят к игроку, удочка теряет прочность, поплавок убирается. */
    private void landFish(Player player) {
        ItemStack rod = RodMods.heldRod(player);
        int damage = this.giveCatch(player, rod);
        if (!rod.isEmpty() && damage > 0) {
            rod.hurtAndBreak(damage, player, rod == player.getMainHandItem()
                    ? net.minecraft.world.entity.EquipmentSlot.MAINHAND : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        }
        this.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FISHING_BOBBER_RETRIEVE,
                net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 0.4F / (this.random.nextFloat() * 0.4F + 0.8F));
        this.discard();
    }

    /** Синхронизирует натяжение с клиентом (для звука), только если значение заметно изменилось. */
    private void updateFightData(FishFight f) {
        if (this.getEntityData().get(FISH_PHASE) != f.phaseCode()) {
            this.getEntityData().set(FISH_PHASE, f.phaseCode());
        }
        if (this.getEntityData().get(FISH_REQ_X) != f.reqX()) {
            this.getEntityData().set(FISH_REQ_X, f.reqX());
        }
        if (this.getEntityData().get(FISH_REQ_Y) != f.reqY()) {
            this.getEntityData().set(FISH_REQ_Y, f.reqY());
        }
        if (Math.abs(this.getEntityData().get(FISH_STAMINA) - f.stamina) > 0.01F) {
            this.getEntityData().set(FISH_STAMINA, f.stamina);
        }
        if (Math.abs(this.getEntityData().get(TENSION) - f.tension) > 0.005F) {
            this.getEntityData().set(TENSION, f.tension);
        }
    }
}
