package com.sinscold.newfishing.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import com.sinscold.newfishing.Config;
import com.sinscold.newfishing.entity.NetheriteFishingHook;
import com.sinscold.newfishing.registry.ModAttachments;
import com.sinscold.newfishing.registry.ModParticles;
import com.sinscold.newfishing.registry.ModTags;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Рыба в чанках: доступ к {@link FishStock}, прикормка, круги на воде. Действует во всех измерениях, кроме Незера и Края. */
public final class FishWaters {
    /** Новое ведро принимается, когда корма осталось не больше этого. */
    private static final int FEED_AGAIN = 1000;

    /** В прикормленной воде рыбу ждут на четверть меньше (сверх +1 к силе рыбалки, см. {@link #feedPower}). */
    private static final double FED_WAIT = 0.75;

    private static final int CAVE_DEPTH = 8;
    /** Мусор и сокровища — примерно 15% поклёвок: без рыбы их приходится ждать во столько раз дольше. */
    private static final double LITTER_WAIT = 6.0;
    private static final int ROLLS = 100;

    /** FED — накормлена рыба бассейна, LURED — прикормка высыпана в прочую воду и приманивает рыбу. */
    public enum Feeding {
        FED, LURED, STILL_FED, NO_FISH, NO_WATER;

        /** Ведро высыпано. */
        public boolean used() {
            return this == FED || this == LURED;
        }
    }

    public static boolean applies(Level level) {
        return level.dimension() != Level.END && level.dimension() != Level.NETHER && Config.fishPopulation();
    }

    /** Рыба чанка, досчитанная до текущего времени, или null, если здесь популяций нет либо чанк не загружен. */
    @Nullable
    public static FishStock stock(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : stock(level, chunk);
    }

    @Nullable
    private static FishStock stock(ServerLevel level, LevelChunk chunk) {
        if (!applies(level)) return null;
        measure(level, chunk);
        FishStock stock = chunk.getData(ModAttachments.FISH_STOCK.get());
        stock.update(level.getGameTime(), level.random);
        return stock;
    }

    /** Меняет запас рыбы и помечает чанк к сохранению. */
    public static void change(ServerLevel level, BlockPos pos, Consumer<FishStock> change) {
        FishStock stock = stock(level, pos);
        if (stock == null) return;
        change.accept(stock);
        level.getChunkAt(pos).setUnsaved(true);
    }

    /** Один раз на чанк, при первой загрузке: что в нём от природы. Потом выкопанная вода уже не считается рекой. */
    public static void measure(ServerLevel level, LevelChunk chunk) {
        if (chunk.hasData(ModAttachments.FISH_STOCK.get())) return;
        int columns = 0;
        ChunkPos at = chunk.getPos();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                pos.set(at.getBlockX(x), chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), at.getBlockZ(z));
                BlockState state = chunk.getBlockState(pos);
                if (state.is(BlockTags.ICE)) state = chunk.getBlockState(pos.move(0, -1, 0));
                if (state.getFluidState().is(FluidTags.WATER)) columns++;
            }
        }
        chunk.setData(ModAttachments.FISH_STOCK.get(), FishStock.create(columns, level.getGameTime(), level.random));
    }

    /** Проверяет водоём вокруг этой воды и запоминает его размер во всех его чанках. Чужую точку бассейна в дикой воде не затирает. */
    public static PoolScan checkPool(ServerLevel level, BlockPos water) {
        PoolScan scan = PoolScan.scan(level, water);
        if (scan.result() == PoolScan.Result.NO_WATER) {
            change(level, water, stock -> {
                if (water.equals(stock.water())) stock.forgetWater();
            });
            return scan;
        }
        boolean pool = scan.result() == PoolScan.Result.POOL;
        long here = ChunkPos.asLong(water);
        for (Long2ObjectMap.Entry<PoolScan.Part> entry : scan.parts().long2ObjectEntrySet()) {
            PoolScan.Part part = entry.getValue();
            change(level, part.water(), stock -> {
                boolean known = stock.water() != null && scan.cells().contains(stock.water().asLong());
                boolean ours = entry.getLongKey() == here;
                if (pool || known || !stock.isNatural() && (ours || stock.water() == null)) {
                    if (!known) stock.noticeWater(ours ? water : part.water());
                    stock.setPool(pool, part.blocks());
                }
            });
        }
        return scan;
    }

    /** Рыба во всех чанках бассейна. */
    private static List<FishStock> poolStocks(ServerLevel level, PoolScan scan) {
        return scan.parts().values().stream().map(part -> stock(level, part.water())).filter(Objects::nonNull).toList();
    }

    /** Сколько рыбы в бассейне сейчас, сколько в нём поместится и сколько мальков. */
    public static int[] poolFish(ServerLevel level, PoolScan scan) {
        List<FishStock> stocks = poolStocks(level, scan);
        return new int[] {stocks.stream().mapToInt(FishStock::fish).sum(), stocks.stream().mapToInt(FishStock::capacity).sum(),
                stocks.stream().mapToInt(FishStock::fry).sum()};
    }

    /** В чанках бассейна, где меньше двух рыб, селится пара оттуда, где рыбы больше всего. */
    private static void spread(List<FishStock> stocks) {
        for (FishStock empty : stocks) {
            if (empty.fish() >= FishStock.MIN) continue;
            FishStock richest = Collections.max(stocks, Comparator.comparingInt(FishStock::fish));
            if (richest.fish() >= 2 * FishStock.MIN) richest.movePair(empty);
        }
    }

    /** Поплавок сел на воду: рукотворный водоём надо заметить и проверить (раз за заброс). */
    public static void onCast(ServerLevel level, BlockPos water) {
        FishStock stock = stock(level, water);
        if (stock == null || stock.isNatural()) return;
        boolean cave = stock.water() == null && isUnderground(level, water); // воду из ведра чанк уже знает, значит, это озеро от природы
        checkPool(level, water);
        if (cave) change(level, water, s -> s.settleCave(level.random));
    }

    /** Шахта, пещера, подземелье: ниже уровня моря, света неба нет, до поверхности не меньше 8 блоков. */
    public static boolean isUnderground(ServerLevel level, BlockPos pos) {
        return level.dimensionType().hasSkyLight() && pos.getY() < level.getSeaLevel() && level.getBrightness(LightLayer.SKY, pos.above()) == 0
                && level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - pos.getY() >= CAVE_DEPTH;
    }

    /** Есть ли рыба (true и там, где популяций нет). */
    public static boolean hasFish(ServerLevel level, BlockPos pos) {
        FishStock stock = stock(level, pos);
        return stock == null || stock.fish() > 0;
    }

    /** Есть ли что ловить: рыба или хотя бы мусор на дне. */
    public static boolean hasCatch(ServerLevel level, BlockPos pos) {
        FishStock stock = stock(level, pos);
        return stock == null || stock.fish() > 0 || stock.litter() >= FishStock.TRASH_COST;
    }

    /** Цена улова в очках мусора (десятые доли): 0 — рыба или пусто. Рыба вместе с чем-то ещё считается рыбой. */
    private static int litterCost(List<ItemStack> items) {
        if (items.isEmpty() || hasFishItem(items)) return 0;
        return items.stream().anyMatch(stack -> stack.is(ModTags.FISHING_TREASURE)) ? FishStock.TREASURE_COST : FishStock.TRASH_COST;
    }

    private static boolean hasFishItem(List<ItemStack> items) {
        return items.stream().anyMatch(NetheriteFishingHook::isFishItem);
    }

    /**
     * Тянет улов из таблицы, пока не выпадет то, что в этом чанке ещё есть: без рыбы — только мусор и сокровища,
     * без очков мусора — только рыба.
     */
    public static List<ItemStack> roll(ServerLevel level, BlockPos pos, Supplier<List<ItemStack>> table) {
        FishStock stock = stock(level, pos);
        if (stock == null) return table.get();
        for (int i = 0; i < ROLLS; i++) {
            List<ItemStack> items = table.get();
            if (hasFishItem(items) ? stock.fish() > 0 : litterCost(items) <= stock.litter()) return items;
        }
        return new ArrayList<>();
    }

    /** Улов вытащен: рыба убавляет рыбу, мусор и сокровище — очки мусора. */
    public static void take(ServerLevel level, BlockPos pos, List<ItemStack> items) {
        int cost = litterCost(items);
        if (hasFishItem(items)) change(level, pos, FishStock::takeFish);
        else if (cost > 0) change(level, pos, stock -> stock.takeLitter(cost));
    }

    /** Множитель ожидания: в полном водоёме клюёт быстрее, в пустеющем медленнее, а без рыбы долго ждать, пока зацепится мусор. */
    public static double waitFactor(ServerLevel level, BlockPos pos) {
        FishStock stock = stock(level, pos);
        if (stock != null && stock.fish() == 0) return LITTER_WAIT;
        double factor = stock == null ? 1.0 : Mth.lerp(stock.fish() / (double) FishStock.MAX, 1.5, 0.8);
        return isFed(level, pos) ? factor * FED_WAIT : factor;
    }

    /** Плавает ли в воде этого чанка прикормка. Работает и там, где популяций нет (выключены настройкой, Край). */
    public static boolean isFed(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && chunk.hasData(ModAttachments.FISH_STOCK.get())
                && chunk.getData(ModAttachments.FISH_STOCK.get()).feedLeft(level.getGameTime()) > 0;
    }

    /** Прибавка к силе рыбалки от прикормки в месте поплавка. */
    public static double feedPower(ServerLevel level, BlockPos pos) {
        return isFed(level, pos) ? 1.0 : 0.0;
    }

    /**
     * Высыпать ведро прикормки в воду: в бассейне она кормит рыбу для разведения (одного ведра хватает на весь бассейн), в любой другой воде приманивает её.
     * scan получает итог проверки бассейна.
     */
    public static Feeding feed(ServerLevel level, BlockPos water, Consumer<PoolScan> scan) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(water.getX() >> 4, water.getZ() >> 4);
        if (chunk == null || !PoolScan.isWater(level, water)) return Feeding.NO_WATER;
        PoolScan checked = checkPool(level, water);
        scan.accept(checked);
        boolean pool = checked.result() == PoolScan.Result.POOL;
        List<FishStock> stocks = pool ? poolStocks(level, checked) : List.of();
        if (!stocks.isEmpty() && stocks.stream().allMatch(s -> s.fish() < FishStock.MIN && s.eggs() == 0 && s.fry() == 0)) return Feeding.NO_FISH;
        if (stocks.isEmpty()) { // не бассейн, или популяции выключены: приманить рыбу к поплавку можно и там
            measure(level, chunk);
            stocks = List.of(chunk.getData(ModAttachments.FISH_STOCK.get()));
        }
        long now = level.getGameTime();
        if (stocks.stream().allMatch(s -> s.feedLeft(now) > FEED_AGAIN)) return Feeding.STILL_FED;
        if (pool) spread(stocks);
        for (FishStock stock : stocks) {
            if (stock.feedLeft(now) <= FEED_AGAIN) stock.feed(now);
        }
        chunk.setUnsaved(true);
        for (PoolScan.Part part : checked.parts().values()) level.getChunkAt(part.water()).setUnsaved(true);
        level.sendParticles(ModParticles.FISH_FEED.get(), water.getX() + 0.5, surface(level, water), water.getZ() + 0.5, 50, 0.9, 0.0, 0.9, 0.0);
        level.playSound(null, water, SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.BLOCKS, 0.4F, 1.4F);
        return pool ? Feeding.FED : Feeding.LURED;
    }

    /** Высота поверхности воды в этом столбце. */
    private static double surface(ServerLevel level, BlockPos water) {
        BlockPos.MutableBlockPos pos = water.mutable();
        while (level.getFluidState(pos.move(0, 1, 0)).is(FluidTags.WATER)) { }
        return pos.getY() - 1.0 / 9.0 + 0.02;
    }

    /**
     * Раз в полсекунды для игрока: в ближайших чанках расходятся круги, тем чаще, чем больше рыбы, а в накормленных
     * бассейнах плавает корм, которого к концу дня остаётся всё меньше.
     */
    public static void showNear(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (!applies(level)) return;
        ChunkPos center = player.chunkPosition();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(center.x + dx, center.z + dz);
                if (chunk == null) continue;
                FishStock stock = stock(level, chunk);
                if (!stock.hasWater()) continue;
                show(player, chunk, stock, ModParticles.WATER_RING.get(), stock.fish() / 20.0F);
                show(player, chunk, stock, ModParticles.FISH_FEED.get(), 6.0F * stock.feedLeft(level.getGameTime()) / FishStock.DAY);
            }
        }
    }

    private static void show(ServerPlayer player, LevelChunk chunk, FishStock stock, SimpleParticleType particle, float amount) {
        ServerLevel level = player.serverLevel();
        RandomSource random = level.random;
        int count = (int) amount + (random.nextFloat() < amount - (int) amount ? 1 : 0);
        boolean feed = particle == ModParticles.FISH_FEED.get();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < count; i++) {
            for (int attempt = 0; attempt < 24; attempt++) { // ищем в чанке случайный столбец с открытой водой
                int x = random.nextInt(16);
                int z = random.nextInt(16);
                // корм только на высоте бассейна; у крытого бассейна карта высот показывает крышу, поэтому круги тоже по его воде
                boolean known = stock.water() != null && (feed || !stock.isNatural());
                pos.set(chunk.getPos().getBlockX(x), known ? stock.water().getY() : chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z),
                        chunk.getPos().getBlockZ(z));
                if (!chunk.getFluidState(pos).is(FluidTags.WATER) || !chunk.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) continue;
                double y = surface(level, pos);
                if (!chunk.getBlockState(BlockPos.containing(pos.getX(), y + 0.5, pos.getZ())).isAir()) continue;
                level.sendParticles(player, particle, false, pos.getX() + random.nextDouble(), y, pos.getZ() + random.nextDouble(), 1, 0.0, 0.0, 0.0, 0.0);
                break;
            }
        }
    }

    private FishWaters() {}
}
