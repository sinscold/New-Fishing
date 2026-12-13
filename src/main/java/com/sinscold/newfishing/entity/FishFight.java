package com.sinscold.newfishing.entity;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Мини-игра вытаскивания рыбы: «перетягивание каната» (только сервер, живёт внутри NetheriteFishingHook с момента подсечки).
 * <p>
 * Рыба не уплывает прочь, а ходит по дуге вокруг игрока влево или вправо, натягивая леску; игрок ведёт удочку против
 * неё (рыба влево — удочку вправо, рыба вправо — влево) и зажатой ЛКМ потихоньку подматывает. Пока удочка против рывка,
 * рыба заметно замедляется (при сильном давлении её даже оттягивает назад), теряет силы, и каждая подмотка отвоёвывает у неё
 * расстояние. Расстояние «заперто» (поводок): отвоёванное не возвращается, рыба не может уйти дальше, чем была плюс пара
 * блоков. Фазы:
 * <ul>
 * <li><b>Спокойная</b> — рыба почти стоит, ЛКМ подматывает (натяжение растёт, отпустил — спадает).</li>
 * <li><b>Рывок</b> — рыба идёт боком. Удочка против рывка: натяжение растёт медленно, рыба слабеет, мотать почти безопасно;
 * удочка на стороне рывка (или без удочки, но с ЛКМ) резко поднимает натяжение — обычная леска рвётся. Если игрок давит
 * достаточно долго, рыба в ответ меняет направление.</li>
 * <li><b>Выдохлась</b> — силы кончились: натяжения нет совсем, рыбу можно быстро подматывать до берега.</li>
 * </ul>
 * Улов — только выдохшейся рыбы, когда поплавок рядом с игроком или упёрся в берег (проверяет NetheriteFishingHook).
 * Все числа подбираются на глаз.
 */
public final class FishFight {
    public enum Result { CONTINUE, SNAPPED }

    private enum Phase { CALM, STRUGGLE, EXHAUSTED }

    public static final int INPUT_NONE = 0;
    public static final int INPUT_PULL = 1;

    /** Дальше этого (по горизонтали) обычная леска рвётся (запас на случай, если поводок не удержит). */
    public static final double MAX_DISTANCE = 60.0;
    public static final double MAX_DISTANCE_VOID = 80.0;
    /** Натяжение, при котором тяга рыбы на удочку клиента пропадает (рыба «встала»); используется только для ощущения удочки. */
    public static final float STALL_TENSION = 0.75F;

    /** Скорость хода рыбы боком в рывок (блоков/тик), скорость её отхода от игрока и спокойного дрейфа. */
    private static final double STRUGGLE_SPEED = 0.17;
    private static final double RUN_AWAY_SPEED = 0.03;
    /** Скорость подмотки: в спокойной фазе, в рывок (при удочке против рывка до максимума) и когда рыба выдохлась. */
    private static final double REEL_CALM = 0.06;
    private static final double REEL_STRUGGLE = 0.07;
    private static final double REEL_EXHAUSTED = 0.2;
    /** Мусор и сокровище (нет рыбы): поплавок наматывается быстрее. */
    private static final double REEL_PASSIVE = 0.5;
    /** Поводок: сколько блоков сверх текущего расстояния у рыбы в запасе (отвоёванное не возвращается), и минимум. */
    private static final double LEASH_SLACK = 3.0;
    private static final double LEASH_MIN = 6.0;
    /** Стартовый рывок: если рыба к началу боя ближе этого расстояния (закинули под ноги), она сразу уходит вперёд, от игрока. */
    private static final double DASH_MIN_DISTANCE = 9.0;
    private static final double DASH_SPEED = 0.25;
    private static final int DASH_MAX_TICKS = 40;
    /** Тиков после смены направления, пока удочка на старой стороне ещё не наказывается (время среагировать). */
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
    private double leash;
    private double speed;
    private Vec3 velocity = Vec3.ZERO;
    /** Поплавок в этот тик движется в сторону игрока (а не от него). */
    private boolean towardPlayer;
    private final boolean passive;
    private boolean dashChecked;
    private boolean openingDash;
    private int dashTicks;

    /**
     * @param passive неживой улов (мусор, сокровище, ящик — см. предопределение дропа в NetheriteFishingHook): рыба «уже выдохлась»,
     *                рывков и натяжения нет, предмет просто наматывается ЛКМ
     */
    FishFight(float difficulty, double maxDistance, boolean passive) {
        this.difficulty = difficulty;
        this.maxDistance = maxDistance;
        this.turnAt = 60;
        this.passive = passive;
        if (passive) {
            this.phase = Phase.EXHAUSTED;
            this.stamina = 0.0F;
        }
    }

    /**
     * Рыбу можно вытащить (поплавок рядом с игроком или упёрся в берег), если она не в стартовом рывке. Закинутая под ноги рыба
     * сразу уходит от игрока стартовым рывком, поэтому защита «вытащить можно только уставшую» не нужна.
     */
    boolean canLand() {
        return !this.openingDash;
    }

    /** Идёт стартовый рывок рыбы от игрока (улов в это время не засчитывается). */
    boolean isOpeningDash() {
        return this.openingDash;
    }

    /** Касание берега ловит рыбу, только когда выдохшийся поплавок движется к игроку (а не по инерции в дальний берег). */
    boolean shoreCatchAllowed() {
        return this.towardPlayer && this.canLand();
    }

    /** Строка состояния для лога. */
    String debug() {
        return String.format("фаза=%s натяжение=%.2f силы=%.2f скорость=%.3f поводок=%.1f", this.phase, this.tension, this.stamina, this.speed, this.leash);
    }

    /** Фаза для клиента: 0 спокойная, 1 рывок, 2 выдохлась. */
    int phaseCode() {
        return this.phase.ordinal();
    }

    /** Рыба рвётся (рывок): поплавок притапливается и брызгает. */
    boolean thrashing() {
        return this.phase == Phase.STRUGGLE;
    }

    /** Куда вести удочку против рывка: только влево или вправо (x −1…1); y всегда 0; (0, 0) вне рывка. Рыба влево — удочку вправо. */
    float reqX() {
        return this.phase == Phase.STRUGGLE ? -this.side : 0.0F;
    }

    float reqY() {
        return 0.0F;
    }

    Vec3 velocity() {
        return this.velocity;
    }

    private void startStruggle(RandomSource random) {
        this.phase = Phase.STRUGGLE;
        this.phaseTicks = Mth.nextInt(random, 70, 120);
        this.graceTicks = GRACE_TICKS;
        this.side = random.nextBoolean() ? 1 : -1;
        this.counterTicks = 0;
    }

    /**
     * Рыба меняет направление, не заканчивая рывок (как в Far Cry 5: пока игрок тянет в сторону, рыба в ответ уходит в другую):
     * сторона меняется на противоположную, рывок на миг ускоряется, у игрока есть время среагировать.
     */
    private void redirect(RandomSource random) {
        this.side = -this.side;
        this.graceTicks = GRACE_TICKS;
        this.counterTicks = 0;
        this.turnAt = Mth.nextInt(random, 40, 80);
        this.speed = Math.max(0.0, this.speed);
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

        // стартовый рывок: поплавок слишком близко к игроку (закинули под себя) — рыба сразу уходит вперёд, от игрока
        if (!this.dashChecked) {
            this.dashChecked = true;
            if (!this.passive && distance < DASH_MIN_DISTANCE) {
                this.openingDash = true;
                this.dashTicks = DASH_MAX_TICKS;
            }
        }
        if (this.openingDash) {
            this.velocity = away.scale(DASH_SPEED);
            this.towardPlayer = false;
            this.tension = 0.0F;
            if (distance >= DASH_MIN_DISTANCE + 1.0 || --this.dashTicks <= 0) {
                this.openingDash = false;
                this.leash = Math.max(LEASH_MIN, distance + LEASH_SLACK);
                this.phase = Phase.CALM;
                this.phaseTicks = 20;
            }
            return Result.CONTINUE;
        }
        float staminaScale = 1.0F / (float) Math.sqrt(this.difficulty);
        double reel = 0.0;
        double radial = 0.0; // собственное движение рыбы от игрока (+) или к нему (−)
        double target = 0.0;

        // поводок: расстояние, которое игрок отвоевал, рыба не возвращает (поводок только укорачивается)
        if (this.leash <= 0.0) {
            this.leash = Math.max(LEASH_MIN, distance + LEASH_SLACK);
        }
        this.leash = Math.max(LEASH_MIN, Math.min(this.leash, distance + LEASH_SLACK));

        if (this.stamina <= 0.0F && this.phase != Phase.EXHAUSTED) {
            this.phase = Phase.EXHAUSTED;
        }
        switch (this.phase) {
            case CALM -> {
                target = 0.0;
                if (pull) {
                    // мотаем: рыба ближе, натяжение растёт (у уставшей рыбы слабее); отпустить — спадёт
                    this.tension += 0.009F * this.difficulty * (0.4F + 0.6F * this.stamina);
                    this.stamina -= 0.0016F * staminaScale; // силы рыбы убывают вдвое быстрее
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
                // противоход: удочка против рывка (рыба влево — удочку вправо)
                float against = Mth.clamp(this.rodX * -this.side, -1.0F, 1.0F);
                float counter = Math.max(0.0F, against);
                // рыба реагирует на удочку, как на канат: против рывка она сильно замедляется (при сильном давлении её оттягивает
                // назад), на стороне рывка (рывок удался) ускоряется; чем выше натяжение, тем медленнее; у встающей рыбы почти ноль
                float resist = against > 0.15F ? 1.0F - 1.2F * against : against < -0.25F ? 1.0F + 0.4F * -against : 1.0F;
                float slow = Mth.clamp(1.0F - this.tension / STALL_TENSION, 0.08F, 1.0F);
                target = base * (0.35 + 0.65 * this.stamina) * resist * slow;
                // «усилие» рыбы 0…1: от него зависит, как быстро растёт натяжение (медленная усталая рыба почти не напрягает леску)
                float effort = (float) Mth.clamp(Math.abs(this.speed) / base, 0.0, 1.0);
                if (this.graceTicks > 0) this.graceTicks--;
                // игрок держит удочку против рывка достаточно долго — рыба отвечает сменой направления
                this.counterTicks = against > 0.25F ? this.counterTicks + 1 : Math.max(0, this.counterTicks - 2);
                if (this.counterTicks >= this.turnAt) {
                    this.redirect(random);
                }
                if (against > 0.25F) {
                    this.tension += (0.002F + 0.004F * effort) * against;
                    this.stamina -= 0.012F * against * staminaScale;
                } else if (against < -0.25F && this.graceTicks <= 0) {
                    this.tension += 0.03F * -against * (0.4F + 0.6F * effort); // удочка на стороне рывка: леску дёргает
                } else {
                    this.tension += 0.002F + 0.006F * effort; // удочка посередине: леска просто натянута
                }
                if (pull) {
                    // подмотка в рывок: безопасна, если удочка против рывка (каждая подмотка отвоёвывает расстояние), и опасна без неё
                    this.tension += 0.010F * effort * (1.0F - 0.7F * counter);
                    reel = REEL_STRUGGLE * (0.25 + 0.75 * counter);
                }
                // сама рыба понемногу отходит от игрока, пока её не давят; под давлением (удочка против рывка) её оттягивает к игроку
                radial = counter > 0.25F ? -0.04 * counter : RUN_AWAY_SPEED * effort;
                // рыба встала от натяжения — пробует сменить направление, натяжение частично отпускает
                this.stallTicks = slow <= 0.1F ? this.stallTicks + 1 : 0;
                if (this.stallTicks > 20) {
                    this.stallTicks = 0;
                    this.tension = Math.max(0.2F, this.tension - 0.4F);
                    this.redirect(random);
                }
                if (--this.phaseTicks <= 0) {
                    this.phase = Phase.CALM;
                    this.phaseTicks = Mth.nextInt(random, 30, 60);
                }
            }
            default -> {
                // выдохлась: рывков нет, мотай до берега; натяжение не растёт совсем, только спадает
                target = 0.0;
                this.tension -= 0.03F;
                if (pull) {
                    reel = this.passive ? REEL_PASSIVE : REEL_EXHAUSTED;
                }
            }
        }
        this.speed += (target - this.speed) * (target > this.speed ? 0.3 : 0.15);

        // поводок удерживает рыбу: дальше предела она не уходит и её разворачивает к игроку
        if (this.phase != Phase.EXHAUSTED && distance > this.leash) {
            radial = Math.min(radial, 0.0) - Math.min(0.08, (distance - this.leash) * 0.05 + 0.02);
        }
        if (distance < 0.5) {
            reel = 0.0;
        }
        Vec3 lateral = this.phase == Phase.STRUGGLE ? right.scale(this.side * this.speed) : Vec3.ZERO;
        this.velocity = lateral.add(away.scale(radial)).add(toPlayer.scale(reel));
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
