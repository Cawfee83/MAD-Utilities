package com.cawfee83.myadvantage;

import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.items.IItemHandler;
import com.mojang.logging.LogUtils;

final class TorchSupply {
    interface Source { ItemStack take(); void refund(ItemStack stack); }
    private static boolean warned;
    private static void warn(Throwable e) {
        if (!warned) { warned = true; LogUtils.getLogger().warn("MyAdvantage optional backpack integration failed", e); }
    }
    private static void returnToPlayer(ServerPlayer p, ItemStack stack) {
        if (!stack.isEmpty() && !p.getInventory().add(stack)) p.drop(stack, false);
    }
    static Source find(ServerPlayer p) { return find(p, stack -> stack.is(Items.TORCH)); }
    static Source find(ServerPlayer p, java.util.function.Predicate<ItemStack> matches) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (!matches.test(inv.getItem(i))) continue;
            final int slot = i;
            return new Source() {
                public ItemStack take() { return inv.removeItem(slot, 1); }
                public void refund(ItemStack stack) {
                    ItemStack existing = inv.getItem(slot);
                    if (existing.isEmpty()) inv.setItem(slot, stack);
                    else if (ItemStack.isSameItemSameComponents(existing, stack) && existing.getCount()+stack.getCount() <= existing.getMaxStackSize()) existing.grow(stack.getCount());
                    else returnToPlayer(p, stack);
                }
            };
        }
        if (!ModList.get().isLoaded("sophisticatedbackpacks")) return null;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            Source s = backpack(p, inv.getItem(i), matches); if (s != null) return s;
        }
        if (ModList.get().isLoaded("curios")) {
            try {
                Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
                Object result = api.getMethod("getCuriosInventory", LivingEntity.class).invoke(null, p);
                if (result instanceof Optional<?> optional && optional.isPresent()) {
                    Class<?> type = Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler");
                    Object handler = type.getMethod("getEquippedCurios").invoke(optional.get());
                    if (handler instanceof IItemHandler equipped) {
                        for (int i = 0; i < equipped.getSlots(); i++) {
                            Source s = backpack(p, equipped.getStackInSlot(i), matches); if (s != null) return s;
                        }
                    }
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) { warn(e); }
        }
        return null;
    }
    private static Source backpack(ServerPlayer p, ItemStack stack, java.util.function.Predicate<ItemStack> matches) {
        if (stack.isEmpty()) return null;
        try {
            Class<?> item = Class.forName("net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackItem");
            if (!item.isInstance(stack.getItem())) return null;
            Class<?> wrapper = Class.forName("net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper");
            Object instance = wrapper.getMethod("fromStack", ItemStack.class).invoke(null, stack);
            Object inventory = wrapper.getMethod("getInventoryHandler").invoke(instance);
            if (!(inventory instanceof IItemHandler handler)) return null;
            for (int i = 0; i < handler.getSlots(); i++) {
                if (!matches.test(handler.getStackInSlot(i)) || !matches.test(handler.extractItem(i, 1, true))) continue;
                final int slot = i;
                return new Source() {
                    public ItemStack take() { return handler.extractItem(slot, 1, false); }
                    public void refund(ItemStack remaining) { returnToPlayer(p, handler.insertItem(slot, remaining, false)); }
                };
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) { warn(e); }
        return null;
    }
}
