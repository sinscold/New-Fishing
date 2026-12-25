package com.sinscold.newfishing.world;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Рыба одного чанка (данные чанка, сохраняются вместе с ним). Ничего не тикает: всё, что произошло со времени прошлого
 * обращения (размножение, икра, восстановление), считается разом в {@link #update} по времени мира.
 */
public final class FishStock {
    public static final int DAY = 24000;
    /** Больше рыбы в чанке не бывает; меньше двух особей — популяции нет. */
    public static final int MAX = 30;
    public static final int MIN = 2;
    /** На одну рыбу нужно столько блоков воды: в бассейне из 80 блоков поместится 10 рыб, из 240 и больше — 30. */
    public static final int BLOCKS_PER_FISH = 8;
    /** Предел для выкопанного водоёма, который не бассейн (меньше, если он сам мал). */
    private static final int ARTIFICIAL = 10;
    /** Столько столбцов воды нужно при появлении чанка, чтобы считать его рекой, озером или морем. */
    public static final int NATURAL_COLUMNS = 16;

    /** Пустой водоём: через столько появляются две рыбы. */
    private static final int RECOVERY = 10 * DAY;
    /** Сама собой прибавляется одна рыба за столько; вне бассейна с прикормкой вдвое быстрее. */
    private static final int WILD_GROWTH = 2 * DAY;
    /** Каждая пара рыб в бассейне мечет икру раз в столько сытого времени. */
    private static final int FEED_TO_SPAWN = 2 * DAY;
    /** Ещё через столько из икры вылупляется новая рыба, по одной на пару. */
    private static final int EGGS_TIME = DAY;
    private static final int STEP = 1000;
    private static final long LONGEST = 200L * DAY;

    public static final Codec<FishStock> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("columns", 0).forGetter(s -> s.columns),
            Codec.INT.optionalFieldOf("fish", 0).forGetter(s -> s.fish),
            Codec.INT.optionalFieldOf("eggs", 0).forGetter(s -> s.eggs),
            Codec.INT.optionalFieldOf("empty", 0).forGetter(s -> s.emptyTicks),
            Codec.INT.optionalFieldOf("growth", 0).forGetter(s -> s.growthTicks),
            Codec.INT.optionalFieldOf("feeding", 0).forGetter(s -> s.feedingTicks),
            Codec.INT.optionalFieldOf("egg_age", 0).forGetter(s -> s.eggTicks),
            Codec.LONG.optionalFieldOf("updated", 0L).forGetter(s -> s.updated),
            Codec.LONG.optionalFieldOf("fed_until", 0L).forGetter(s -> s.fedUntil),
            Codec.BOOL.optionalFieldOf("pool", false).forGetter(s -> s.pool),
            Codec.INT.optionalFieldOf("blocks", 0).forGetter(s -> s.blocks),
            BlockPos.CODEC.optionalFieldOf("water").forGetter(s -> Optional.ofNullable(s.water))
    ).apply(i, FishStock::new));

    /** Столбцов воды на поверхности при появлении чанка. */
    private final int columns;
    private int fish;
    private int eggs;
    private int emptyTicks;
    private int growthTicks;
    private int feedingTicks;
    private int eggTicks;
    private long updated;
    private long fedUntil;
    /** Здесь правильный бассейн для разведения (см. PoolScan). */
    private boolean pool;
    /** Сколько блоков рукотворной воды или бассейна в этом чанке; 0 — ещё не считали или вода открытая. */
    private int blocks;
    /** Вода рукотворного водоёма или бассейна; null — такого в чанке не замечено. */
    private BlockPos water;

    public FishStock() {
        this(0, 0, 0, 0, 0, 0, 0, 0L, 0L, false, 0, Optional.empty());
    }

    private FishStock(int columns, int fish, int eggs, int emptyTicks, int growthTicks, int feedingTicks, int eggTicks,
            long updated, long fedUntil, boolean pool, int blocks, Optional<BlockPos> water) {
        this.columns = columns;
        this.fish = fish;
        this.eggs = eggs;
        this.emptyTicks = emptyTicks;
        this.growthTicks = growthTicks;
        this.feedingTicks = feedingTicks;
        this.eggTicks = eggTicks;
        this.updated = updated;
        this.fedUntil = fedUntil;
        this.pool = pool;
        this.blocks = blocks;
        this.water = water.orElse(null);
    }

    /** Новый чанк: в реке, озере и море рыба уже есть, от половины до полного возможного числа. */
    public static FishStock create(int columns, long now, RandomSource random) {
        FishStock stock = new FishStock(columns, 0, 0, 0, 0, 0, 0, now, 0L, false, 0, Optional.empty());
        if (stock.isNatural()) stock.fish = Mth.nextInt(random, stock.capacity() / 2, stock.capacity());
        return stock;
    }

    public boolean isNatural() {
        return this.columns >= NATURAL_COLUMNS;
    }

    /** Есть ли в чанке хоть какой-то водоём. */
    public boolean hasWater() {
        return this.isNatural() || this.water != null;
    }

    /** Сколько рыбы тут может жить: в дикой воде по её площади, в рукотворной и в бассейне по объёму; бассейн у реки добавляет места. */
    public int capacity() {
        if (!this.isNatural()) return this.dugCapacity();
        int wild = Mth.clamp(this.columns / 4, 4, MAX);
        return this.pool ? Math.min(MAX, wild + this.dugCapacity()) : wild;
    }

    /** Место для рыбы в бассейне или другой рукотворной воде этого чанка. */
    private int dugCapacity() {
        return this.blocks == 0 ? ARTIFICIAL : Mth.clamp(this.blocks / BLOCKS_PER_FISH, MIN, this.pool ? MAX : ARTIFICIAL);
    }

    public int fish() {
        return this.fish;
    }

    public int eggs() {
        return this.eggs;
    }

    public boolean isPool() {
        return this.pool;
    }

    public BlockPos water() {
        return this.water;
    }

    /** Замечена рукотворная вода: с этого момента идёт отсчёт десяти дней до появления рыбы. */
    public void noticeWater(BlockPos pos) {
        this.water = pos.immutable();
    }

    public void forgetWater() {
        this.water = null;
        this.pool = false;
        this.blocks = 0;
        if (!this.isNatural()) {
            this.fish = this.eggs = this.emptyTicks = 0;
        }
    }

    public void setPool(boolean pool, int blocks) {
        this.blocks = blocks;
        this.pool = pool; // сломали бортик: рыба остаётся, но больше не размножается
    }

    /** Переплывает пара рыб: бассейн лежит в нескольких чанках, а рыба есть не во всех. */
    public void movePair(FishStock to) {
        this.fish -= MIN;
        to.fish += MIN;
    }

    /** Поймана одна рыба. */
    public void takeFish() {
        this.fish = Math.max(0, this.fish - 1);
    }

    public long feedLeft(long now) {
        return Math.max(0L, this.fedUntil - now);
    }

    /** Ведро прикормки: сытость (или приманка вне бассейна) на игровой день. */
    public void feed(long now) {
        this.fedUntil = Math.max(now, this.fedUntil) + DAY;
    }

    /** Досчитывает жизнь водоёма до текущего времени. */
    public void update(long now) {
        if (now <= this.updated) {
            if (now < this.updated) this.updated = now; // время мира перевели назад
            return;
        }
        long time = Math.max(this.updated, now - LONGEST);
        this.updated = now;
        if (!this.hasWater()) return;
        while (time < now) {
            int step = (int) Math.min(STEP, now - time);
            this.live(step, (int) Mth.clamp(this.fedUntil - time, 0L, step));
            time += step;
        }
    }

    /** Отрезок времени step, из которого fed тиков в воде есть корм. */
    private void live(int step, int fed) {
        int capacity = this.capacity();
        int lured = this.pool ? 0 : fed; // вне бассейна прикормка приманивает: рыба прибывает вдвое быстрее
        if (this.eggs > 0) {
            this.eggTicks += step;
            if (this.eggTicks >= EGGS_TIME) {
                this.fish = Math.max(this.fish, Math.min(capacity, this.fish + this.eggs));
                this.eggs = 0;
                this.eggTicks = 0;
            }
        }
        if (this.fish < MIN) {
            this.growthTicks = 0;
            this.feedingTicks = 0;
            this.emptyTicks += step + lured;
            if (this.emptyTicks >= RECOVERY) {
                this.fish = MIN;
                this.emptyTicks = 0;
            }
            return;
        }
        this.emptyTicks = 0;
        if (this.fish >= capacity) {
            this.growthTicks = 0;
        } else {
            this.growthTicks += step + lured;
            if (this.growthTicks >= WILD_GROWTH) {
                this.growthTicks -= WILD_GROWTH;
                this.fish++;
            }
        }
        if (!this.pool) return;
        this.feedingTicks = Math.min(FEED_TO_SPAWN, this.feedingTicks + fed);
        int room = capacity - this.fish;
        if (this.feedingTicks >= FEED_TO_SPAWN && this.eggs == 0 && room > 0) {
            // по одной новой рыбе на пару; речная рыба того же чанка, которой в бассейне нет места, не в счёт
            this.eggs = Math.min(room, Math.min(this.fish, this.dugCapacity()) / 2);
            this.eggTicks = 0;
            this.feedingTicks = 0;
        }
    }
}
