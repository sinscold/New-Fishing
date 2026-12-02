package com.sinscold.newfishing.entity;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Мини-игра вытаскивания рыбы (только сервер, живёт внутри NetheriteFishingHook с момента подсечки).
 * <p>
 * <b>Бег.</b> Пока у рыбы есть силы, она уходит от игрока прочь, отклоняясь влево или вправо на угол 0…75°,
 * леска разматывается сама. Задача игрока — завести удочку мышью в противоположную сторону экрана («противоходом»):
 * рыба влево — удочку вправо, рыба вправо — влево, рыба прямо от игрока — удочку вверх; и подтягивать леску ЛКМ. Пока удочка стоит против рывка: натяжение копится медленно, а рыба теряет силы.
 * Чем выше натяжение, тем медленнее рыба, а при {@link #STALL_TENSION} она встаёт; клиент в это время делает
 * ход удочки в нужную сторону тяжёлым (FishingFightClient). Остановившаяся рыба пробует сменить сторону: сила рывка
 * сбрасывается, натяжение частично отпускает, и игроку нужно вовремя перевести удочку на другую сторону.
 * Удочка на той же стороне, что и рывок, дёргает леску: натяжение растёт быстро, обычная леска рвётся.
 * <b>Отдых.</b> Силы кончились — {@link #REST_TICKS} (7 секунд) рыба стоит и восстанавливается. Сейчас можно смело тянуть
 * ЛКМ: поплавок идёт к игроку. Улов — когда он ближе 1 блока (это проверяет NetheriteFishingHook). Не успел — рыба снова бежит.
 * Обычная леска рвётся при натяжении 1 или дальше MAX_DISTANCE; незеритовая и фантомная не рвутся, но на пределе рыба
 * набирается сил. Все числа подбираются на глаз.
 */
public final class FishFight {
    public enum Result { CONTINUE, SNAPPED }

    public static final int INPUT_NONE = 0;
    public static final int INPUT_PULL = 1;

    /** Дальше этого (по горизонтали) обычная леска рвётся: леска разматывается сама, рыба может уйти далеко. */
    public static final double MAX_DISTANCE = 60.0;
    public static final double MAX_DISTANCE_VOID = 80.0;
    /** Сколько тиков игрок вытягивает выдохшуюся рыбу, прежде чем она снова побежит (7 секунд). */
    public static final int REST_TICKS = 140;
    /** Натяжение, при котором рыба встаёт (скорость доходит до нуля). */
    public static final float STALL_TENSION = 0.75F;

    /** Скорость бега свежей рыбы (блоков/тик). */
    private static final double RUN_SPEED = 0.26;
    /** Скорость подмотки выдохшейся рыбы и (малая) — бегущей. */
    private static final double REEL_SPEED = 0.22;
    private static final double REEL_SPEED_RUNNING = 0.06;
    /** Тиков после смены стороны, пока удочка на старой стороне ещё не наказывается (время среагировать). */
    private static final int GRACE_TICKS = 12;

    private final float difficulty;
    private final double maxDistance;

    /** Ввод игрока (из пакета), положение удочки на экране −1 (слева) … 1 (справа). */
    int input = INPUT_NONE;
    float rodX = 0.8F;
    float rodY;

    float tension;
    float stamina = 1.0F;
    private int restTicks;
    private int side;
    /** Куда нужно вести удочку против рывка (единичный вектор на экране: x вправо, y вверх); (0, 0) пока рыба отдыхает. */
    private float reqX;
    private float reqY;
    private int runTicks;
    private int stallTicks;
    private int flipAt;
    private int graceTicks;
    private double angle = Math.toRadians(60.0);
    private double speed;
    private Vec3 velocity = Vec3.ZERO;

    FishFight(float difficulty, double maxDistance) {
        this.difficulty = difficulty;
        this.maxDistance = maxDistance;
    }

    /** Рыба бежит (не отдыхает). */
    boolean thrashing() {
        return this.restTicks <= 0;
    }

    /** Куда вести удочку против рывка: x −1…1 (вправо), y −1…1 (вверх). Рыба влево — удочку вправо, вправо — влево, от игрока прямо — вверх. */
    float reqX() {
        return this.restTicks > 0 ? 0.0F : this.reqX;
    }

    float reqY() {
        return this.restTicks > 0 ? 0.0F : this.reqY;
    }

    /** Новое направление рывка: угол от «прямо от игрока» 0…75° в одну из сторон; считает и нужное положение удочки. */
    private void pickDirection(RandomSource random) {
        this.angle = Math.toRadians(Mth.nextDouble(random, 0.0, 75.0));
        this.reqX = (float) (-this.side * Math.sin(this.angle));
        this.reqY = (float) Math.cos(this.angle);
    }

    Vec3 velocity() {
        return this.velocity;
    }

    /**
     * @param toPlayer единичный горизонтальный вектор от поплавка к игроку
     * @param distance горизонтальное расстояние до игрока
     */
    Result tick(RandomSource random, Vec3 toPlayer, double distance, boolean unbreakableLine) {
        if (this.side == 0) { // первый тик
            this.side = random.nextBoolean() ? 1 : -1;
            this.flipAt = Mth.nextInt(random, 150, 300);
            this.pickDirection(random);
        }
        Vec3 away = toPlayer.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : toPlayer.scale(-1.0);
        Vec3 right = new Vec3(toPlayer.z, 0.0, -toPlayer.x); // правая сторона экрана, когда игрок смотрит на поплавок
        boolean pull = this.input == INPUT_PULL;
        double reel = 0.0;
        Vec3 fishDir = away.scale(Math.cos(this.angle)).add(right.scale(this.side * Math.sin(this.angle))).normalize();
        float staminaScale = 1.0F / (float) Math.sqrt(this.difficulty);

        if (this.restTicks > 0) {
            // отдых: рыба стоит и понемногу восстанавливает силы, игрок тянет её к себе
            this.restTicks--;
            this.stamina = 1.0F - (float) this.restTicks / (float) REST_TICKS;
            this.speed *= 0.8;
            this.tension = pull ? Math.min(0.35F, this.tension + 0.004F) : Math.max(0.0F, this.tension - 0.02F);
            if (pull) reel = REEL_SPEED;
            if (this.restTicks == 0) {
                this.runTicks = 0;
                this.stallTicks = 0;
                this.graceTicks = GRACE_TICKS;
                this.flipAt = Mth.nextInt(random, 150, 300);
                this.side = random.nextBoolean() ? 1 : -1;
                this.pickDirection(random);
            }
        } else {
            this.runTicks++;
            // чем выше натяжение, тем медленнее рыба; у предела она встаёт
            float slow = Mth.clamp(1.0F - this.tension / STALL_TENSION, 0.0F, 1.0F);
            double target = RUN_SPEED * Math.sqrt(this.difficulty) * (0.3 + 0.7 * this.stamina) * slow;
            this.speed += (target - this.speed) * (target > this.speed ? 0.3 : 0.1);

            // противоход: удочка на стороне, противоположной рывку (рыба вправо — удочка влево)
            float against = Mth.clamp(this.rodX * this.reqX + this.rodY * this.reqY, -1.0F, 1.0F);
            if (this.graceTicks > 0) this.graceTicks--;
            if (against > 0.25F) {
                this.tension += (0.0035F + (pull ? 0.003F : 0.0F)) * against;
                this.stamina -= (0.0045F + (pull ? 0.002F : 0.0F)) * against * staminaScale;
            } else if (against < -0.25F && this.graceTicks <= 0) {
                this.tension += 0.025F * -against; // удочка на стороне рывка: леску дёргает
            } else {
                this.tension += 0.004F; // удочка посередине: леска просто разматывается
            }
            if (pull) {
                reel = REEL_SPEED_RUNNING;
            }

            // рыба встала или бежит слишком долго — пробует сменить сторону
            if (slow < 0.05F) this.stallTicks++; else this.stallTicks = 0;
            if (this.stallTicks > 25 || this.runTicks > this.flipAt) {
                this.side = -this.side;
                this.pickDirection(random);
                this.tension = Math.max(0.2F, this.tension - 0.45F);
                this.runTicks = 0;
                this.stallTicks = 0;
                this.graceTicks = GRACE_TICKS;
                this.flipAt = Mth.nextInt(random, 150, 300);
            }
            if (this.stamina <= 0.0F) {
                this.stamina = 0.0F;
                this.restTicks = REST_TICKS;
            }
        }

        if (distance < 0.5) {
            reel = 0.0;
        }
        this.velocity = fishDir.scale(this.speed).add(toPlayer.scale(reel));

        // предел расстояния: обычная леска рвётся, неразрывная не пускает рыбу дальше
        if (distance > this.maxDistance) {
            if (!unbreakableLine) {
                return Result.SNAPPED;
            }
            double outward = -this.velocity.dot(toPlayer);
            if (outward > 0.0) {
                this.velocity = this.velocity.add(toPlayer.scale(outward));
            }
            this.tension = Math.max(this.tension, 0.9F);
        }

        if (this.tension >= 1.0F) {
            if (!unbreakableLine) {
                return Result.SNAPPED;
            }
            this.tension = 1.0F;
            if (this.restTicks <= 0) {
                this.stamina = Math.min(1.0F, this.stamina + 0.003F); // леска на пределе: рыба набирается сил
            }
        }
        this.tension = Mth.clamp(this.tension, 0.0F, 1.0F);
        this.stamina = Mth.clamp(this.stamina, 0.0F, 1.0F);
        return Result.CONTINUE;
    }
}
