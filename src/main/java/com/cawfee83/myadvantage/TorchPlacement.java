package com.cawfee83.myadvantage;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.network.chat.Component;

final class TorchPlacement {
    private TorchPlacement() {}
    static void place(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !player.getAbilities().mayBuild) return;
        if (!(player.pick(player.blockInteractionRange(), 0, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        placeAt(player, hit);
    }
    static boolean placeAt(ServerPlayer player, BlockHitResult hit) {
        if (!player.serverLevel().mayInteract(player, hit.getBlockPos()) || !player.serverLevel().mayInteract(player, hit.getBlockPos().relative(hit.getDirection()))) return false;
        TorchSupply.Source source = TorchSupply.find(player);
        if (source == null && !player.getAbilities().instabuild) {
            player.displayClientMessage(Component.translatable("message.myadvantage.no_torches"), true);
            return false;
        }
        boolean creative = player.getAbilities().instabuild;
        ItemStack torch = creative ? new ItemStack(Items.TORCH) : source.take();
        if (torch.isEmpty()) return false;
        // Temporarily hold the actual extracted item, using vanilla placement and its hooks.
        ItemStack original = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, torch);
        boolean placed = false;
        try {
            var target = hit.getBlockPos().relative(hit.getDirection());
            var before = player.serverLevel().getBlockState(target);
            torch.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            var after = player.serverLevel().getBlockState(target);
            placed = !before.equals(after) && (after.is(net.minecraft.world.level.block.Blocks.TORCH) || after.is(net.minecraft.world.level.block.Blocks.WALL_TORCH));
            if (placed) {
                var sound = after.getSoundType();
                player.serverLevel().playSound(null, target, sound.getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, (sound.getVolume()+1)/2, sound.getPitch()*0.8f);
            }
        } finally {
            ItemStack remaining = player.getMainHandItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, original);
            if (!creative && !remaining.isEmpty()) source.refund(remaining);
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
        }
        return placed;
    }
}
