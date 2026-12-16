package com.weathermanipulator.machine;

import com.weathermanipulator.registry.ModRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * Меню ядра: два слота (Эссенция погоды, эссенция сезона), инвентарь игрока и кнопки.
 * Кнопки идут через clickMenuButton, то есть на сервер, своих пакетов нет.
 */
public class WeatherCoreMenu extends AbstractContainerMenu {
    private final ContainerData data;
    private final ContainerLevelAccess access;
    @Nullable private final WeatherCoreBlockEntity core;
    private int refreshCounter;

    /** Клиентская сторона: пустые слоты и данные, заполняются пакетами синхронизации. */
    public WeatherCoreMenu(int id, Inventory inventory, FriendlyByteBuf buf) {
        this(id, inventory, new SimpleContainer(2), new SimpleContainerData(WeatherCoreBlockEntity.DATA_COUNT),
                ContainerLevelAccess.create(inventory.player.level(), buf.readBlockPos()), null);
    }

    /** Серверная сторона. */
    public WeatherCoreMenu(int id, Inventory inventory, WeatherCoreBlockEntity core) {
        this(id, inventory, core.items(), core.data,
                ContainerLevelAccess.create(core.getLevel(), core.getBlockPos()), core);
    }

    private WeatherCoreMenu(int id, Inventory inventory, Container container, ContainerData data,
                            ContainerLevelAccess access, @Nullable WeatherCoreBlockEntity core) {
        super(ModRegistry.CORE_MENU.get(), id);
        checkContainerSize(container, 2);
        checkContainerDataCount(data, WeatherCoreBlockEntity.DATA_COUNT);
        this.data = data;
        this.access = access;
        this.core = core;

        addSlot(new Slot(container, WeatherCoreBlockEntity.SLOT_WEATHER, 14, 28) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModRegistry.WEATHER_ESSENCE.get());
            }
        });
        addSlot(new Slot(container, WeatherCoreBlockEntity.SLOT_SEASON, 14, 56) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return ModRegistry.seasonOf(stack) != null;
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 112 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, 170));
        }
        addDataSlots(data);
    }

    public int phase() { return data.get(0); }
    public int seasonId() { return data.get(1); }
    public int progress() { return data.get(2); }
    public int secondsLeft() { return data.get(3); }
    public int cooldown() { return data.get(4); }
    public int problems() { return data.get(5); }
    public boolean skyOk() { return (data.get(6) & 1) != 0; }
    public boolean dimensionOk() { return (data.get(6) & 2) != 0; }

    @Override
    public void broadcastChanges() {
        if (core != null && refreshCounter++ % 5 == 0) core.refreshStatus();
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (core == null || !(player instanceof ServerPlayer serverPlayer) || id < 0 || id > 2) return false;
        core.handleButton(serverPlayer, id);
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        boolean moved = index < 2
                ? moveItemStackTo(stack, 2, slots.size(), true)
                : moveItemStackTo(stack, 0, 2, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModRegistry.WEATHER_CORE.get());
    }
}
