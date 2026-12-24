package com.sinscold.newfishing.world;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Рыба одного чанка (данные чанка, сохраняются вместе с ним). Ничего не тикает: всё, что произошло со времени прошлого
 * обращения (размножение, икра, мальки, восстановление), считается разом в {@link #update} по времени мира.
 */
public final class FishStock {
    public static final int DAY = 24000;
    /** Больше рыбы в чанке не бывает; меньше двух особей — популяции нет. */
    public static final int MAX = 30;
    public static final int MIN = 2;
    /** Предел для выкопанного водоёма, который не бассейн. */
    private static final int ARTIFICIAL = 10;
    /** Столько столбцов воды нужно при появлении чанка, чтобы считать его рекой, озером или морем. */
    public static final int NATURAL_COLUMNS = 16;

    /** Пустой водоём: через столько появляются две рыбы. */
    private static final int RECOVERY = 10 * DAY;
    /** Без прикормки (река, озеро, море, бассейн) прибавляется одна рыба за столько. */
    private static final int WILD_GROWTH = 2 * DAY;
    private static final int FEED_TO_SPAWN = 2 * DAY;
    private static final int EGGS_TIME = 2 * DAY;
    private static final int FRY_TIME = DAY;
    private static final int STEP = 1000;
    private static final long LONGEST = 200L * DAY;

    public static final Codec<FishStock> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("columns", 0).forGetter(s -> s.columns),
            Codec.INT.optionalFieldOf("fish", 0).forGetter(s -> s.fish),
            Codec.INT.optionalFieldOf("eggs", 0).forGetter(s -> s.eggs),
            Codec.INT.optionalFieldOf("fry", 0).forGetter(s -> s.fry),
            Codec.INT.optionalFieldOf("empty", 0).forGetter(s -> s.emptyTicks),
            Codec.INT.optionalFieldOf("growth", 0).forGetter(s -> s.growthTicks),
            Codec.INT.optionalFieldOf("feeding", 0).forGetter(s -> s.feedingTicks),
            Codec.INT.optionalFieldOf("egg_age", 0).forGetter(s -> s.eggTicks),
            Codec.INT.optionalFieldOf("fry_age", 0).forGetter(s -> s.fryTicks),
            Codec.LONG.optionalFieldOf("updated", 0L).forGetter(s -> s.updated),
            Codec.LONG.optionalFieldOf("fed_until", 0L).forGetter(s -> s.fedUntil),
            Codec.BOOL.optionalFieldOf("pool", false).forGetter(s -> s.pool),
            BlockPos.CODEC.optionalFieldOf("water").forGetter(s -> Optional.ofNullable(s.water))
    ).apply(i, FishStock::new));

    /** Столбцов воды на поверхности при появлении чанка. */
    private final int columns;
    private int fish;
    private int eggs;
    private int fry;
    private int emptyTicks;
    private int growthTicks;
    private int feedingTicks;
    private int eggTicks;
    private int fryTicks;
    private long updated;
    private long fedUntil;
    /** Здесь правильный бассейн для разведения (см. PoolScan). */
    private boolean pool;
    /** Вода рукотворного водоёма или бассейна; null — такого в чанке не замечено. */
    private BlockPos water;

    public FishStock() {
        this(0, 0, 0, 0, 0, 0, 0, 0, 0, 0L, 0L, false, Optional.empty());
    }

    private FishStock(int columns, int fish, int eggs, int fry, int emptyTicks, int growthTicks, int feedingTicks, int eggTicks,
            int fryTicks, long updated, long fedUntil, boolean pool, Optional<BlockPos> water) {
        this.columns = columns;
        this.fish = fish;
        this.eggs = eggs;
        this.fry = fry;
        this.emptyTicks = emptyTicks;
        this.growthTicks = growthTicks;
        this.feedingTicks = feedingTicks;
        this.eggTicks = eggTicks;
        this.fryTicks = fryTicks;
        this.updated = updated;
        this.fedUntil = fedUntil;
        this.pool = pool;
        this.water = water.orElse(null);
    }

    /** Новый чанк: в реке, озере и море рыба уже есть, от половины до полного возможного числа. */
    public static FishStock create(int columns, long now, RandomSource random) {
        FishStock stock = new FishStock(columns, 0, 0, 0, 0, 0, 0, 0, 0, now, 0L, false, Optional.empty());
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

    /** Сколько рыбы тут может жить: в бассейне 30, в дикой воде по её площади, в прочей рукотворной десять. */
    public int capacity() {
        if (this.pool) return MAX;
        return this.isNatural() ? Mth.clamp(this.columns / 4, 4, MAX) : ARTIFICIAL;
    }

    public int fish() {
        return this.fish;
    }

    public int eggs() {
        return this.eggs;
    }

    public int fry() {
        return this.fry;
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
        if (!this.isNatural()) {
            this.fish = this.eggs = this.fry = this.emptyTicks = 0;
        }
    }

    public void setPool(boolean pool) {
        this.pool = pool; // сломали бортик: рыба остаётся, но больше не размножается
    }

    /** Поймана одна рыба. */
    public void takeFish() {
        this.fish = Math.max(0, this.fish - 1);
    }

    public long feedLeft(long now) {
        return Math.max(0L, this.fedUntil - now);
    }

    /** Ведро прикормки: сытость на игровой день. */
    public void feed(long now) {
        this.fedUntil = Math.max(now, this.fedUntil) + DAY;
    }

    /** Время до превращения икры в мальков. */
    public int eggTicksLeft() {
        return this.eggs > 0 ? EGGS_TIME - this.eggTicks : 0;
    }

    public int recoveryTicksLeft() {
        return this.fish < MIN ? RECOVERY - this.emptyTicks : 0;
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
        if (this.fry > 0) {
            this.fryTicks += fed; // мальки растут, только пока едят
            if (this.fryTicks >= FRY_TIME) {
                this.fish = Math.max(this.fish, Math.min(capacity, this.fish + this.fry));
                this.fry = 0;
                this.fryTicks = 0;
            }
        }
        if (this.eggs > 0) {
            this.eggTicks += step;
            if (this.eggTicks >= EGGS_TIME) {
                this.fry += this.eggs;
                this.eggs = 0;
                this.eggTicks = 0;
            }
        }
        if (this.fish < MIN) {
            this.growthTicks = 0;
            this.feedingTicks = 0;
            this.emptyTicks += step;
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
            this.growthTicks += step;
            if (this.growthTicks >= WILD_GROWTH) {
                this.growthTicks -= WILD_GROWTH;
                this.fish++;
            }
        }
        if (!this.pool) return;
        this.feedingTicks = Math.min(FEED_TO_SPAWN, this.feedingTicks + fed);
        int room = capacity - this.fish - this.fry;
        if (this.feedingTicks >= FEED_TO_SPAWN && this.eggs == 0 && room > 0) {
            this.eggs = Math.min(room, this.fish / 2); // по икринке, из которой выживет малёк, на пару
            this.eggTicks = 0;
            this.feedingTicks = 0;
        }
    }
}
