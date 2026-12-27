package com.cawfee83.myadvantage;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.TriState;
import static com.cawfee83.myadvantage.TransferRequest.Action.*;

final class StorageTransfers {
    private static final int RANGE=8;
    private static final Map<ServerPlayer,Long> next=new WeakHashMap<>();

    static int storageSize(AbstractContainerMenu menu){
        int n=menu.getClass()==ChestMenu.class?((ChestMenu)menu).getRowCount()*9:
            menu.getClass()==ShulkerBoxMenu.class?27:0;
        return n>=9&&n<=54&&menu.slots.size()==n+36?n:0;
    }

    static void run(ServerPlayer player,TransferRequest request){
        var menu=player.containerMenu;
        int n=storageSize(menu);
        boolean personal=menu==player.inventoryMenu;
        if(personal&&request.action()!=NEARBY)return;
        if((!personal&&n==0)||menu.containerId!=request.menuId()||!valid(player,menu))return;
        long now=player.serverLevel().getGameTime();
        if(now<next.getOrDefault(player,Long.MIN_VALUE))return;
        var action=request.action();
        next.put(player,now+(action==NEARBY?8:2));
        List<Slot> storage,inventory;
        if(personal){
            storage=List.of();
            inventory=menu.slots.subList(InventoryMenu.INV_SLOT_START,InventoryMenu.INV_SLOT_END);
        }else{
            storage=menu.slots.subList(0,n);
            // A server can use a chest menu for a virtual shop or other custom UI.
            var opened=storage.getFirst().container;
            if(!(opened instanceof ChestBlockEntity || opened instanceof BarrelBlockEntity ||
                 opened instanceof CompoundContainer || opened instanceof ShulkerBoxBlockEntity ||
                 opened instanceof PlayerEnderChestContainer))return;
            inventory=menu.slots.subList(n,n+27);
        }
        for(var slot:inventory)if(slot.container!=player.getInventory())return;
        if(action==NEARBY){
            int moved=nearby(player,menu,inventory,storage);
            player.displayClientMessage(Component.translatable(moved==0?"myadvantage.transfer.none":"myadvantage.transfer.moved",moved),true);
        }else{
            boolean take=action==TAKE_MATCHING||action==TAKE_ALL;
            move(player,take?storage:inventory,take?inventory:storage,action==PUT_ALL||action==TAKE_ALL);
        }
        menu.broadcastChanges();
    }
    private static boolean valid(ServerPlayer p,AbstractContainerMenu menu){
        return p.containerMenu==menu&&p.isAlive()&&!p.isSpectator()&&menu.getCarried().isEmpty()&&menu.stillValid(p);
    }

    // Full stacks still establish a match. Fill partial stacks before using free slots.
    static int move(ServerPlayer player,List<Slot> from,List<Slot> to,boolean all){
        int moved=0;
        for(var source:from){
            ItemStack stack=source.getItem();
            if(stack.isEmpty()||!source.mayPickup(player))continue;
            boolean match=all;
            int before=stack.getCount();
            for(int pass=0;pass<2&&!stack.isEmpty();pass++){
                if(pass==1&&!match)break;
                for(var dest:to){
                    ItemStack existing=dest.getItem();
                    if(pass==0){
                        if(!ItemStack.isSameItemSameComponents(stack,existing))continue;
                        match=true;
                    }else if(!existing.isEmpty())continue;
                    if(!dest.mayPlace(stack))continue;
                    stack=dest.safeInsert(stack);
                    if(stack.isEmpty())break;
                }
            }
            if(before>stack.getCount()){
                moved+=before-stack.getCount();
                source.setByPlayer(stack.isEmpty()?ItemStack.EMPTY:stack);
            }
        }
        return moved;
    }

    private static boolean supported(BlockEntity be){
        return be instanceof ChestBlockEntity && be.getBlockState().is(Blocks.CHEST)
            || be instanceof BarrelBlockEntity && be.getBlockState().is(Blocks.BARREL);
    }
    private static boolean candidate(ServerLevel level,BlockPos pos,List<Slot> inventory){
        if(!(level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity be)
            ||!supported(be)||be.getLootTable()!=null)return false;
        for(int i=0;i<be.getContainerSize();i++){
            var item=be.getItem(i);
            if(item.isEmpty())continue;
            for(var source:inventory)
                if(ItemStack.isSameItemSameComponents(source.getItem(),item))return true;
        }
        return false;
    }
    private static boolean accessible(ServerPlayer p,ServerLevel level,BlockPos pos,AbstractContainerMenu menu){
        if(!level.hasChunkAt(pos)||p.distanceToSqr(Vec3.atCenterOf(pos))>RANGE*RANGE||
            !level.getWorldBorder().isWithinBounds(pos)||!level.mayInteract(p,pos))return false;
        if(!(level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity be)||!supported(be)
            ||be.getLootTable()!=null||!be.canOpen(p))return false;
        if(be instanceof ChestBlockEntity&&ChestBlock.isChestBlockedAt(level,pos))return false;
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        var event=CommonHooks.onRightClickBlock(p,InteractionHand.MAIN_HAND,pos,hit);
        return !event.isCanceled()&&event.getUseBlock()!=TriState.FALSE&&p.serverLevel()==level
            &&valid(p,menu)&&!be.isRemoved()&&level.getBlockEntity(pos)==be;
    }
    private static int nearby(ServerPlayer p,AbstractContainerMenu menu,List<Slot> inventory,List<Slot> storage){
        int total=storage.isEmpty()?0:move(p,inventory,storage,false);
        if(inventory.stream().noneMatch(Slot::hasItem))return total;
        ServerLevel level=p.serverLevel();
        var center=p.blockPosition();
        var positions=new ArrayList<BlockPos>();
        // Only inspect loaded block entities on a button press. No background scans.
        for(int x=(center.getX()-RANGE)>>4;x<=((center.getX()+RANGE)>>4);x++)
            for(int z=(center.getZ()-RANGE)>>4;z<=((center.getZ()+RANGE)>>4);z++){
                var chunk=level.getChunkSource().getChunkNow(x,z);
                if(chunk==null)continue;
                for(var be:chunk.getBlockEntities().values()){
                    var pos=be.getBlockPos();
                    if(supported(be)&&p.distanceToSqr(Vec3.atCenterOf(pos))<=RANGE*RANGE)positions.add(pos);
                }
            }
        positions.sort(Comparator.comparingDouble((BlockPos pos)->p.distanceToSqr(Vec3.atCenterOf(pos))).thenComparingLong(pos->pos.asLong()));
        var visited=new HashSet<BlockPos>();
        Container opened=storage.isEmpty()?null:storage.getFirst().container;
        for(var pos:positions){
            if(!valid(p,menu)||p.serverLevel()!=level||inventory.stream().noneMatch(Slot::hasItem))break;
            if(!visited.add(pos)||!level.hasChunkAt(pos))continue;
            var be=level.getBlockEntity(pos);
            if(!supported(be)||be==opened||opened instanceof CompoundContainer pair&&pair.contains((Container)be))continue;
            var state=be.getBlockState();
            BlockPos other=null;
            if(state.is(Blocks.CHEST)&&state.getValue(ChestBlock.TYPE)!=ChestType.SINGLE){
                other=pos.relative(ChestBlock.getConnectedDirection(state));
                if(!visited.add(other)||!level.hasChunkAt(other)||!level.getBlockState(other).is(Blocks.CHEST))continue;
            }
            if(!candidate(level,pos,inventory)&&(other==null||!candidate(level,other,inventory)))continue;
            if(!accessible(p,level,pos,menu)||other!=null&&!accessible(p,level,other,menu))continue;
            if(level.getBlockState(pos)!=state||be.isRemoved())continue;
            Container target=state.is(Blocks.CHEST)?ChestBlock.getContainer((ChestBlock)Blocks.CHEST,state,level,pos,false):(Container)be;
            if(target==null||other!=null&&!(target instanceof CompoundContainer))continue;
            var slots=new ArrayList<Slot>(target.getContainerSize());
            for(int i=0;i<target.getContainerSize();i++)slots.add(new Slot(target,i,0,0));
            total+=move(p,inventory,slots,false);
        }
        return total;
    }
}
