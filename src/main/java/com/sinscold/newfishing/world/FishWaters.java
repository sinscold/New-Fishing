package com.sinscold.newfishing.world;

import java.util.function.Consumer;

import javax.annotation.Nullable;

import com.sinscold.newfishing.Config;
import com.sinscold.newfishing.registry.ModAttachments;
import com.sinscold.newfishing.registry.ModParticles;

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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Рыба в чанках: доступ к {@link FishStock}, прикормка, круги на воде. Действует во всех измерениях, кроме Незера и Края. */
public final class FishWaters {
    /** Новое ведро принимается, когда корма осталось не больше этого. */
    private static final int FEED_AGAIN = 1000;

    public enum Feeding { FED, STILL_FED, NO_FISH, NOT_A_POOL }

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
        stock.update(level.getGameTime());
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

    /** Проверяет бассейн вокруг этой воды и запоминает итог. В дикой воде чужую точку бассейна не затирает. */
    public static PoolScan checkPool(ServerLevel level, BlockPos water) {
        PoolScan scan = PoolScan.scan(level, water);
        if (scan.result() == PoolScan.Result.UNLOADED) return scan;
        change(level, water, stock -> {
            boolean pool = scan.result() == PoolScan.Result.POOL;
            boolean known = water.equals(stock.water());
            if (scan.result() == PoolScan.Result.NO_WATER) {
                if (known) stock.forgetWater();
            } else if (pool || known || !stock.isNatural()) {
                stock.noticeWater(water);
                stock.setPool(pool);
            }
        });
        return scan;
    }

    /** Поплавок сел на воду: рукотворный водоём надо заметить и проверить (раз за заброс). */
    public static void onCast(ServerLevel level, BlockPos water) {
        FishStock stock = stock(level, water);
        if (stock != null && !stock.isNatural()) checkPool(level, water);
    }

    /** Есть ли кому клевать. */
    public static boolean hasFish(ServerLevel level, BlockPos pos) {
        FishStock stock = stock(level, pos);
        return stock == null || stock.fish() > 0;
    }

    /** Множитель ожидания: в полном водоёме клюёт быстрее, в пустеющем медленнее. */
    public static double waitFactor(ServerLevel level, BlockPos pos) {
        FishStock stock = stock(level, pos);
        return stock == null ? 1.0 : Mth.lerp(stock.fish() / (double) FishStock.MAX, 1.5, 0.8);
    }

    public static void takeFish(ServerLevel level, BlockPos pos) {
        change(level, pos, FishStock::takeFish);
    }

    /** Высыпать ведро прикормки в воду. Действует только в бассейне. scan получает итог проверки бассейна. */
    public static Feeding feed(ServerLevel level, BlockPos water, Consumer<PoolScan> scan) {
        PoolScan checked = checkPool(level, water);
        scan.accept(checked);
        FishStock stock = stock(level, water);
        if (stock == null || checked.result() != PoolScan.Result.POOL) return Feeding.NOT_A_POOL;
        long now = level.getGameTime();
        if (stock.fish() < FishStock.MIN && stock.fry() == 0 && stock.eggs() == 0) return Feeding.NO_FISH;
        if (stock.feedLeft(now) > FEED_AGAIN) return Feeding.STILL_FED;
        change(level, water, s -> s.feed(now));
        level.sendParticles(ModParticles.FISH_FEED.get(), water.getX() + 0.5, surface(level, water), water.getZ() + 0.5, 50, 0.9, 0.0, 0.9, 0.0);
        level.playSound(null, water, SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.BLOCKS, 0.4F, 1.4F);
        return Feeding.FED;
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
