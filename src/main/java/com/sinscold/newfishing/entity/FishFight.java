package com.sinscold.newfishing.entity;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Мини-игра вытаскивания рыбы в духе Far Cry 5 (только сервер, живёт внутри NetheriteFishingHook с момента подсечки).
 * <p>
 * Игрок зажимает ЛКМ — мотает леску: рыба подтягивается, но натяжение растёт; отпустил — леска ослабевает.
 * Натяжение 1 — обычная леска рвётся, поэтому мотать нужно «рывками». Рыба чередует фазы:
 * <ul>
 * <li><b>Спокойная</b> — рыба дрейфует. Мотать можно: поплавок идёт к игроку, натяжение растёт (при 1 леска рвётся), отпустил — спадает.</li>
 * <li><b>Рывок</b> — рыба резко уходит в сторону (влево, вправо или прямо от игрока), леска разматывается сама. На экране
 * стрелка и цель: удочку нужно вести <i>против</i> рывка (рыба влево — удочку вправо, рыба вправо — влево, прямо — вверх).
 * Пока удочка против рывка, натяжение растёт медленно, а рыба теряет силы. Удочка на стороне рывка (или мотание ЛКМ в рывок)
 * резко поднимает натяжение — леска рвётся.</li>
 * <li><b>Выдохлась</b> — силы кончились: рывков больше нет, рыбу можно мотать до берега.</li>
 * </ul>
 * Рыба реагирует на удочку: идёт медленнее, пока игрок ведёт удочку против рывка, и быстрее, если удочка на стороне рывка;
 * чем выше натяжение, тем она медленнее, а остановившаяся рыба пробует сменить направление. Натяжение растёт тем сильнее,
 * чем быстрее рыба; у выдохшейся рыбы оно не растёт совсем (только спадает).
 * Улов — только выдохшейся рыбы: когда поплавок рядом с игроком или упёрся в берег (проверяет NetheriteFishingHook). Обычная леска рвётся при натяжении 1 или
 * дальше MAX_DISTANCE; незеритовая и фантомная не рвутся, но на пределе рыба набирается сил. Все числа подбираются на глаз.
 */
public final class FishFight {
    public enum Result { CONTINUE, SNAPPED }

    private enum Phase { CALM, STRUGGLE, EXHAUSTED }

    public static final int INPUT_NONE = 0;
    public static final int INPUT_PULL = 1;

    /** Дальше этого (по горизонтали) обычная леска рвётся: рыба в рывке может уйти далеко. */
    public static final double MAX_DISTANCE = 60.0;
    public static final double MAX_DISTANCE_VOID = 80.0;
    /** Натяжение, при котором тяга рыбы на удочку клиента пропадает (рыба «встала»); используется только для ощущения удочки. */
    public static final float STALL_TENSION = 0.75F;

    /** Скорость рывка свежей рыбы и дрейфа в спокойной фазе (блоков/тик). */
    private static final double STRUGGLE_SPEED = 0.22;
    private static final double CALM_SPEED = 0.03;
    /** Скорость подмотки: в спокойной фазе, в рывок и когда рыба выдохлась. */
    private static final double REEL_CALM = 0.07;
    private static final double REEL_STRUGGLE = 0.02;
    private static final double REEL_EXHAUSTED = 0.2;
    /** Тиков после начала рывка, пока удочка на стороне рывка ещё не наказывается (время среагировать). */
    private static final int GRACE_TICKS = 12;

    private final float difficulty;
    private final double maxDistance;

    /** Ввод игрока (из пакета), положение удочки на экране −1 (слева) … 1 (справа), −1 (низ) … 1 (верх). */
    int input = INPUT_NONE;
    float rodX = 0.8F;
    float rodY;

    float tension;
    float stamina = 1.0F;
    private Phase phase = Phase.CALM;
    private int phaseTicks = 30;
    private int graceTicks;
    private int stallTicks;
    /** Сколько тиков подряд игрок вёл удочку против рывка и сколько нужно, чтобы рыба «ответила» сменой направления. */
    private int counterTicks;
    private int turnAt;
    private int side = 1;
    private double angle;
    /** Куда нужно вести удочку против рывка (единичный вектор на экране: x вправо, y вверх), только в рывок. */
    private float reqX;
    private float reqY;
    private double speed;
    private Vec3 velocity = Vec3.ZERO;
    /** Поплавок в этот тик движется в сторону игрока (а не от него). */
    private boolean towardPlayer;

    /**
     * @param passive неживой улов (мусор, сокровище, ящик — см. предопределение дропа в NetheriteFishingHook): рыба «уже выдохлась»,
     *                рывков и натяжения нет, предмет просто наматывается ЛКМ
     */
    FishFight(float difficulty, double maxDistance, boolean passive) {
        this.difficulty = difficulty;
        this.maxDistance = maxDistance;
        this.turnAt = 60;
        if (passive) {
            this.phase = Phase.EXHAUSTED;
            this.stamina = 0.0F;
        }
    }

    /**
     * Касание берега засчитывается как улов только когда рыбу тянет игрок: она выдохлась или в спокойной фазе зажата ЛКМ.
     * Если рыба сама в рывок упёрлась в берег, это не улов. Кроме того, поплавок должен двигаться к игроку: упереться в
     * дальний берег, пока рыба по инерции ещё уходит (скорость гаснет не сразу), — не улов.
     */
    boolean shoreCatchAllowed() {
        return this.towardPlayer && this.canLand();
    }

    /**
     * Рыбу можно вытащить (поплавок рядом с игроком или у берега) только когда она выдохлась. Так нельзя поймать рыбу сразу,
     * закинув удочку себе под ноги (в том числе с возвышенности, где по X/Z поплавок совпадает с игроком).
     */
    boolean canLand() {
        return this.phase == Phase.EXHAUSTED;
    }

    /** Строка состояния для лога. */
    String debug() {
        return String.format("фаза=%s натяжение=%.2f силы=%.2f скорость=%.3f", this.phase, this.tension, this.stamina, this.speed);
    }

    /** Фаза для клиента: 0 спокойная, 1 рывок, 2 выдохлась (тогда на экране зелёная стрелка «тяни на берег»). */
    int phaseCode() {
        return this.phase.ordinal();
    }

    /** Рыба рвётся (рывок): поплавок притапливается и брызгает. */
    boolean thrashing() {
        return this.phase == Phase.STRUGGLE;
    }

    /** Куда вести удочку: x −1…1 (вправо), y −1…1 (вверх); (0, 0) вне рывка. */
    float reqX() {
        return this.phase == Phase.STRUGGLE ? this.reqX : 0.0F;
    }

    float reqY() {
        return this.phase == Phase.STRUGGLE ? this.reqY : 0.0F;
    }

    Vec3 velocity() {
        return this.velocity;
    }

    /** Новый рывок: угол от «прямо от игрока» 0…75° в одну из сторон; считает и нужное положение удочки. */
    private void startStruggle(RandomSource random) {
        this.phase = Phase.STRUGGLE;
        this.phaseTicks = Mth.nextInt(random, 50, 90);
        this.graceTicks = GRACE_TICKS;
        this.side = random.nextBoolean() ? 1 : -1;
        this.counterTicks = 0;
        this.setDirection(random);
    }

    /** Новый угол рывка (0…75° от «прямо от игрока») и нужное положение удочки против него. */
    private void setDirection(RandomSource random) {
        this.angle = Math.toRadians(Mth.nextDouble(random, 0.0, 75.0));
        this.reqX = (float) (-this.side * Math.sin(this.angle));
        this.reqY = (float) Math.cos(this.angle) * (com.sinscold.newfishing.Config.pullStraightDown() ? -1.0F : 1.0F);
    }

    /**
     * Рыба меняет направление, не заканчивая рывок (как в Far Cry 5: пока игрок тянет в сторону, рыба в ответ уходит в другую):
     * сторона меняется на противоположную, новый угол, рывок на миг ускоряется, у игрока есть время среагировать.
     */
    private void redirect(RandomSource random) {
        this.side = -this.side;
        this.setDirection(random);
        this.graceTicks = GRACE_TICKS;
        this.counterTicks = 0;
        this.turnAt = Mth.nextInt(random, 40, 80);
        this.speed = Math.max(this.speed, STRUGGLE_SPEED * Math.sqrt(this.difficulty) * 0.6);
        this.tension = Math.max(0.0F, this.tension - 0.1F);
    }

    /**
     * @param toPlayer единичный горизонтальный вектор от поплавка к игроку
     * @param distance горизонтальное расстояние до игрока
     */
    Result tick(RandomSource random, Vec3 toPlayer, double distance, boolean unbreakableLine) {
        Vec3 away = toPlayer.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : toPlayer.scale(-1.0);
        Vec3 right = new Vec3(toPlayer.z, 0.0, -toPlayer.x); // правая сторона экрана, когда игрок смотрит на поплавок
        boolean pull = this.input == INPUT_PULL;
        float staminaScale = 1.0F / (float) Math.sqrt(this.difficulty);
        double reel = 0.0;
        double target;
        Vec3 fishDir = away;

        if (this.stamina <= 0.0F && this.phase != Phase.EXHAUSTED) {
            this.phase = Phase.EXHAUSTED;
        }
        switch (this.phase) {
            case CALM -> {
                target = CALM_SPEED * Math.sqrt(this.difficulty);
                if (pull) {
                    // мотаем: рыба ближе, натяжение растёт (у уставшей рыбы слабее); отпустить — спадёт
                    this.tension += 0.009F * this.difficulty * (0.4F + 0.6F * this.stamina);
                    this.stamina -= 0.0008F * staminaScale;
                    reel = REEL_CALM;
                } else {
                    this.tension -= 0.02F;
                }
                if (--this.phaseTicks <= 0) {
                    this.startStruggle(random);
                }
            }
            case STRUGGLE -> {
                double base = STRUGGLE_SPEED * Math.sqrt(this.difficulty);
                fishDir = away.scale(Math.cos(this.angle)).add(right.scale(this.side * Math.sin(this.angle))).normalize();
                // противоход: удочка против рывка; чем точнее, тем лучше
                float against = Mth.clamp(this.rodX * this.reqX + this.rodY * this.reqY, -1.0F, 1.0F);
                // рыба реагирует на удочку: против рывка она замедляется, на стороне рывка (рывок удался) ускоряется;
                // чем выше натяжение, тем медленнее; у встающей рыбы скорость почти нулевая
                float resist = against > 0.25F ? 1.0F - 0.6F * against : against < -0.25F ? 1.0F + 0.25F * -against : 1.0F;
                float slow = Mth.clamp(1.0F - this.tension / STALL_TENSION, 0.08F, 1.0F);
                target = base * (0.35 + 0.65 * this.stamina) * resist * slow;
                // «усилие» рыбы 0…1: от него зависит, как быстро растёт натяжение (медленная усталая рыба почти не напрягает леску)
                float effort = (float) Mth.clamp(this.speed / base, 0.0, 1.0);
                if (this.graceTicks > 0) this.graceTicks--;
                // игрок держит удочку против рывка достаточно долго — рыба отвечает сменой направления
                this.counterTicks = against > 0.25F ? this.counterTicks + 1 : Math.max(0, this.counterTicks - 2);
                if (this.counterTicks >= this.turnAt) {
                    this.redirect(random);
                }
                if (against > 0.25F) {
                    this.tension += (0.002F + 0.004F * effort) * against;
                    this.stamina -= 0.006F * against * staminaScale;
                } else if (against < -0.25F && this.graceTicks <= 0) {
                    this.tension += 0.03F * -against * (0.4F + 0.6F * effort); // удочка на стороне рывка: леску дёргает
                } else {
                    this.tension += 0.002F + 0.006F * effort; // удочка посередине: леска просто разматывается
                }
                if (pull) {
                    this.tension += 0.012F * effort; // мотать в рывок опасно
                    reel = REEL_STRUGGLE;
                }
                // рыба встала от натяжения — пробует сменить направление, натяжение частично отпускает
                this.stallTicks = slow <= 0.1F ? this.stallTicks + 1 : 0;
                if (this.stallTicks > 20) {
                    this.stallTicks = 0;
                    this.tension = Math.max(0.2F, this.tension - 0.4F);
                    this.redirect(random);
                }
                if (--this.phaseTicks <= 0) {
                    this.phase = Phase.CALM;
                    this.phaseTicks = Mth.nextInt(random, 40, 80);
                }
            }
            default -> {
                // выдохлась: рывков нет, мотай до берега
                // у выдохшейся рыбы натяжение не растёт совсем: оно только спадает, мотать можно смело
                target = 0.0;
                this.tension -= 0.03F;
                if (pull) {
                    reel = REEL_EXHAUSTED;
                }
            }
        }
        this.speed += (target - this.speed) * (target > this.speed ? 0.3 : 0.1);

        if (distance < 0.5) {
            reel = 0.0;
        }
        this.velocity = fishDir.scale(this.speed).add(toPlayer.scale(reel));
        this.towardPlayer = this.velocity.dot(toPlayer) > 0.03;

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
            if (this.phase != Phase.EXHAUSTED) {
                this.stamina = Math.min(1.0F, this.stamina + 0.003F); // леска на пределе: рыба набирается сил
            }
        }
        this.tension = Mth.clamp(this.tension, 0.0F, 1.0F);
        this.stamina = Mth.clamp(this.stamina, 0.0F, 1.0F);
        return Result.CONTINUE;
    }
}
