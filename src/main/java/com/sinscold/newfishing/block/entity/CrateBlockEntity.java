package com.sinscold.newfishing.block.entity;

import com.sinscold.newfishing.block.CrateBlock;
import com.sinscold.newfishing.registry.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Содержимое ящика (27 слотов, как у сундука) и анимация крышки. */
public class CrateBlockEntity extends RandomizableContainerBlockEntity implements LidBlockEntity {
    private NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
    private final ChestLidController lidController = new ChestLidController();
    private boolean pendingDestroy;

    private final ContainerOpenersCounter openersCounter = new ContainerOpenersCounter() {
        @Override
        protected void onOpen(Level level, BlockPos pos, BlockState state) {
            level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.BARREL_OPEN,
                    SoundSource.BLOCKS, 0.5F, level.random.nextFloat() * 0.1F + 0.9F);
        }

        @Override
        protected void onClose(Level level, BlockPos pos, BlockState state) {
            level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.BARREL_CLOSE,
                    SoundSource.BLOCKS, 0.5F, level.random.nextFloat() * 0.1F + 0.9F);
        }

        @Override
        protected void openerCountChanged(Level level, BlockPos pos, BlockState state, int count, int openCount) {
            level.blockEvent(pos, state.getBlock(), 1, openCount);
        }

        @Override
        protected boolean isOwnContainer(Player player) {
            return player.containerMenu instanceof ChestMenu menu && menu.getContainer() == CrateBlockEntity.this;
        }
    };

    public CrateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CRATE.get(), pos, state);
    }

    /** Название ящика нужно клиенту: по нему выбирается текстура «Подарок». */
    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return this.saveCustomOnly(registries);
    }

    /** Ящик открывали (забирали вещи): закрытый после этого он исчезает, а при поломке роняет остаток, а не себя. */
    private boolean opened;

    public boolean wasOpened() {
        return this.opened;
    }

    /** Генерирует содержимое при первой установке (лут берётся из таблицы ящика один раз и дальше хранится в самом ящике). */
    public void generateOnPlace(@javax.annotation.Nullable Player placer) {
        if (this.level == null || this.level.isClientSide || this.getBlockState().getBlock() == null) return;
        if (this.getBlockState().getBlock() instanceof CrateBlock crate) {
            this.setLootTable(crate.getContentsLootTable());
            this.unpackLootTable(placer);
        }
    }

    /** Есть ли в ящике хоть один предмет или ждёт ли ещё лут. */
    public boolean hasContents() {
        if (this.getLootTable() != null) return true;
        for (ItemStack stack : this.items) {
            if (!stack.isEmpty()) return true;
        }
        return false;
    }

    /** Содержимое как компонент предмета (одноразовый шалкер: ящик в руках хранит то, что в нём лежит). */
    public net.minecraft.world.item.component.ItemContainerContents contents() {
        return net.minecraft.world.item.component.ItemContainerContents.fromItems(this.items);
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        input.getOrDefault(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.EMPTY).copyInto(this.items);
    }

    @Override
    protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(net.minecraft.core.component.DataComponents.CONTAINER, this.contents());
    }

    @Override
    public int getContainerSize() {
        return 27;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.newfishing.crate");
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return ChestMenu.threeRows(containerId, inventory, this);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.opened = tag.getBoolean("Opened");
        this.items = NonNullList.withSize(this.getContainerSize(), ItemStack.EMPTY);
        if (!this.tryLoadLootTable(tag)) {
            ContainerHelper.loadAllItems(tag, this.items, registries);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Opened", this.opened);
        if (!this.trySaveLootTable(tag)) {
            ContainerHelper.saveAllItems(tag, this.items, registries);
        }
    }

    @Override
    public void startOpen(Player player) {
        if (!this.remove && !player.isSpectator()) {
            this.pendingDestroy = false;
            this.opened = true;
            this.setChanged();
            this.openersCounter.incrementOpeners(player, this.getLevel(), this.getBlockPos(), this.getBlockState());
        }
    }

    @Override
    public void stopOpen(Player player) {
        if (!this.remove && !player.isSpectator()) {
            this.openersCounter.decrementOpeners(player, this.getLevel(), this.getBlockPos(), this.getBlockState());
            if (this.openersCounter.getOpenerCount() == 0) {
                // ящик закрыт: через несколько тиков (чтобы успела закрыться крышка) он исчезнет
                this.pendingDestroy = true;
                if (this.level != null && !this.level.isClientSide) {
                    this.level.scheduleTick(this.getBlockPos(), this.getBlockState().getBlock(), 8);
                }
            }
        }
    }

    public void recheckOpen() {
        if (!this.remove) {
            this.openersCounter.recheckOpeners(this.getLevel(), this.getBlockPos(), this.getBlockState());
        }
    }

    /** Ящик закрыли и никого не осталось. */
    public boolean shouldDestroy() {
        return this.pendingDestroy && this.openersCounter.getOpenerCount() == 0;
    }

    /** Раскрывает лут из таблицы и убирает предметы, отключённые игроком в настройках. */
    @Override
    public void unpackLootTable(@javax.annotation.Nullable Player player) {
        boolean hadLoot = this.getLootTable() != null;
        super.unpackLootTable(player);
        if (hadLoot) {
            NonNullList<ItemStack> list = this.getItems();
            for (int i = 0; i < list.size(); i++) {
                if (com.sinscold.newfishing.Config.isCrateItemDisabled(list.get(i))) {
                    list.set(i, ItemStack.EMPTY);
                }
            }
        }
    }

    @Override
    public boolean triggerEvent(int id, int type) {
        if (id == 1) {
            this.lidController.shouldBeOpen(type > 0);
            return true;
        }
        return super.triggerEvent(id, type);
    }

    public static void lidAnimateTick(Level level, BlockPos pos, BlockState state, CrateBlockEntity crate) {
        crate.lidController.tickLid();
    }

    @Override
    public float getOpenNess(float partialTicks) {
        return this.lidController.getOpenness(partialTicks);
    }
}
