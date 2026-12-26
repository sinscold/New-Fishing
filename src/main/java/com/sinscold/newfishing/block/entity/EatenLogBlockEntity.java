package com.sinscold.newfishing.block.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.sinscold.newfishing.entity.Beetle;
import com.sinscold.newfishing.registry.ModBlockEntities;
import com.sinscold.newfishing.registry.ModEntities;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Жильё жуков в выеденном бревне: жуки, зашедшие внутрь (сохранены целиком, выходят через {@link #INSIDE_TICKS}), и личинки
 * (созревают {@link #LARVA_TICKS}, потом из них выходит жук, ищущий новое дерево). Времена хранятся метками игрового времени,
 * а срабатывает всё отложенным тиком блока (никаких проверок каждый тик).
 */
public class EatenLogBlockEntity extends BlockEntity {
    /** Сколько жук сидит в бревне. */
    public static final int INSIDE_TICKS = 3 * 60 * 20;
    /** Откладывание личинки: игровой день, потом рост до жука ещё день. */
    public static final long LAY_TICKS = 24000L;
    public static final long GROW_TICKS = 24000L;
    public static final long LARVA_TICKS = LAY_TICKS + GROW_TICKS;
    private static final int MAX_INSIDE = 2;
    private static final int MAX_LARVAE = 3;

    private final List<CompoundTag> inside = new ArrayList<>();
    private long releaseAt;
    private final List<Long> larvae = new ArrayList<>();
    /** Жук в этом бревне уже бывал: при поломке бревна из него выходит жук. */
    private boolean beetleSeen;
    /** Природное бревно (генерация мира, выросшее дерево): ещё не выпустило своего жука. */
    private boolean wildPending;

    public EatenLogBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EATEN_LOG.get(), pos, state);
    }

    /** Жук заходит в бревно (и откладывает личинку, если lay). false — бревно занято. */
    public boolean enter(Beetle beetle, boolean lay) {
        if (!(level instanceof ServerLevel server) || inside.size() >= MAX_INSIDE) return false;
        CompoundTag tag = new CompoundTag();
        if (!beetle.save(tag)) return false;
        tag.remove("UUID");
        tag.remove("Pos");
        tag.remove("Motion");
        if (inside.isEmpty()) releaseAt = server.getGameTime() + INSIDE_TICKS;
        inside.add(tag);
        beetleSeen = true;
        if (lay && larvae.size() < MAX_LARVAE) larvae.add(server.getGameTime() + LARVA_TICKS);
        setChanged();
        reschedule(server);
        return true;
    }

    /** В бревне сейчас сидит жук: другие жуки селятся в другое. */
    public boolean isOccupied() {
        return !inside.isEmpty();
    }

    /** Бревно, созданное при генерации: в нём жил жук, поэтому при поломке выпадет жук. */
    public void markSeen() {
        beetleSeen = true;
        setChanged();
    }

    /**
     * Бревно из генерации мира или выросшего дерева: в нём живёт жук. Отложенный тик ставится сразу (в генерации он
     * сохраняется в чанке) и срабатывает, только когда чанк впервые прогрузится рядом с игроком.
     */
    public void markWild(net.minecraft.world.level.LevelAccessor level, net.minecraft.util.RandomSource random) {
        wildPending = true;
        setChanged();
        level.scheduleTick(worldPosition, getBlockState().getBlock(), 20 + random.nextInt(80));
    }

    /** Отложенный тик блока: выпускает вышедших жуков и вылупившихся личинок. */
    public void process(ServerLevel server) {
        long now = server.getGameTime();
        if (wildPending) releaseWild(server);
        if (!inside.isEmpty() && now >= releaseAt) {
            for (CompoundTag tag : inside) spawn(server, tag);
            inside.clear();
        }
        for (int i = larvae.size() - 1; i >= 0; i--) {
            if (now >= larvae.get(i)) {
                larvae.remove(i);
                Beetle adult = ModEntities.BEETLE.get().create(server);
                beetleSeen = true;
                if (adult != null) place(server, adult); // без дома: сам найдёт дерево
            }
        }
        setChanged();
        reschedule(server);
    }

    /** Природный жук выходит в первый раз; бревно остаётся его домом. */
    private void releaseWild(ServerLevel server) {
        wildPending = false;
        Beetle wild = ModEntities.BEETLE.get().create(server);
        if (wild == null) return;
        wild.setHome(worldPosition); // это его бревно: поест листвы и вернётся
        place(server, wild);
        server.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.BEEHIVE_EXIT, net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 1.0F);
    }

    /** Личинка уже отложена (идёт рост); до этого её ещё нет. */
    private static boolean isLaid(long hatch, long now) {
        return hatch - now <= GROW_TICKS;
    }

    /** В бревно потыкали палкой с этой стороны: наружу выбирается кто-то один, жук или отложенная личинка (предметом). */
    public void poke(ServerLevel server, Direction side) {
        long now = server.getGameTime();
        List<Long> laid = larvae.stream().filter(hatch -> isLaid(hatch, now)).toList();
        int beetles = inside.size() + (wildPending ? 1 : 0);
        if (beetles + laid.size() == 0) return;
        int pick = server.random.nextInt(beetles + laid.size());
        if (pick < inside.size()) spawn(server, inside.remove(pick));
        else if (pick < beetles) releaseWild(server);
        else {
            larvae.remove(laid.get(pick - beetles));
            net.minecraft.world.level.block.Block.popResourceFromFace(server, worldPosition, side, new ItemStack(ModItems.FAT_GRUB.get()));
        }
        setChanged();
    }

    private void reschedule(ServerLevel server) {
        long next = Long.MAX_VALUE;
        if (!inside.isEmpty()) next = Math.min(next, releaseAt);
        for (long t : larvae) next = Math.min(next, t);
        if (next != Long.MAX_VALUE) server.scheduleTick(worldPosition, getBlockState().getBlock(), (int) Math.max(1, Math.min(next - server.getGameTime(), 1_000_000)));
    }

    private void spawn(ServerLevel server, CompoundTag tag) {
        Optional<Entity> created = EntityType.create(tag, server);
        if (created.isPresent() && created.get() instanceof Beetle beetle) {
            place(server, beetle);
            server.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.BEEHIVE_EXIT, net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 1.0F);
        }
    }

    /** Ставит жука на свободную грань бревна (брюхом к бревну), а если бревна уже нет — на его место. */
    private void place(ServerLevel server, Beetle beetle) {
        if (!server.getBlockState(worldPosition).is(getBlockState().getBlock())) {
            Vec3 c = Vec3.atCenterOf(worldPosition);
            beetle.moveTo(c.x, c.y - 0.2, c.z, server.random.nextFloat() * 360.0F, 0.0F);
        } else {
            Direction face = Direction.UP;
            int start = server.random.nextInt(6);
            for (int i = 0; i < 6; i++) {
                Direction d = Direction.values()[(start + i) % 6];
                BlockPos next = worldPosition.relative(d);
                if (server.getBlockState(next).getCollisionShape(server, next).isEmpty()) {
                    face = d;
                    break;
                }
            }
            Vec3 hit = Vec3.atCenterOf(worldPosition).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
            beetle.placeOnFace(worldPosition, face, hit);
        }
        server.addFreshEntity(beetle);
    }

    /** Бревно сломали: жуки выходят, личинки выпадают предметом «личинка» (вместе с обычным дропом бревна). */
    public void dropContents(ServerLevel server) {
        boolean anyInside = !inside.isEmpty() || wildPending;
        if (wildPending) { // бревно сломали раньше, чем жук вышел: выходит сейчас
            wildPending = false;
            Beetle wild = ModEntities.BEETLE.get().create(server);
            if (wild != null) place(server, wild);
        }
        for (CompoundTag tag : inside) spawn(server, tag);
        inside.clear();
        if (!anyInside && beetleSeen) { // жук тут бывал: из бревна выходит жук
            Beetle loot = ModEntities.BEETLE.get().create(server);
            if (loot != null) place(server, loot);
        }
        long now = server.getGameTime();
        for (long hatch : larvae) {
            if (isLaid(hatch, now)) {
                net.minecraft.world.level.block.Block.popResource(server, worldPosition, new ItemStack(ModItems.FAT_GRUB.get()));
            }
        }
        larvae.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        list.addAll(inside);
        tag.put("Inside", list);
        tag.putLong("ReleaseAt", releaseAt);
        tag.putBoolean("BeetleSeen", beetleSeen);
        tag.putBoolean("WildPending", wildPending);
        ListTag lv = new ListTag();
        for (long t : larvae) lv.add(LongTag.valueOf(t));
        tag.put("Larvae", lv);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        inside.clear();
        ListTag list = tag.getList("Inside", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) inside.add(list.getCompound(i));
        releaseAt = tag.getLong("ReleaseAt");
        beetleSeen = tag.getBoolean("BeetleSeen");
        wildPending = tag.getBoolean("WildPending");
        larvae.clear();
        ListTag lv = tag.getList("Larvae", Tag.TAG_LONG);
        for (int i = 0; i < lv.size(); i++) larvae.add(((LongTag) lv.get(i)).getAsLong());
    }
}
