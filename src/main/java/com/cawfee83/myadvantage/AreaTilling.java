package com.cawfee83.myadvantage;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid=MyAdvantage.ID,bus=EventBusSubscriber.Bus.GAME)
public final class AreaTilling {
    private static final Map<UUID,Job> jobs=new HashMap<>();
    private static final Direction[] NEIGHBORS={Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};
    private static final class Job {
        final ServerLevel level; final InteractionHand hand; final ItemStack tool;
        final ArrayDeque<BlockPos> pending=new ArrayDeque<>(); final Set<BlockPos> seen=new HashSet<>();
        Job(ServerPlayer p,InteractionHand hand,BlockPos start){level=p.serverLevel();this.hand=hand;tool=p.getItemInHand(hand);add(start);}
        void add(BlockPos p){if(seen.add(p))pending.add(p);}
    }
    private static boolean irrigated(ServerLevel l,BlockPos p){
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++)for(int y=0;y<=1;y++){
            BlockPos q=p.offset(x,y,z);
            if(l.hasChunkAt(q)&&l.getFluidState(q).is(FluidTags.WATER)&&l.getFluidState(q).isSource())return true;
        }
        return false;
    }
    private static UseOnContext context(ServerPlayer p,InteractionHand hand,BlockPos pos){
        return new UseOnContext(p,hand,new BlockHitResult(Vec3.atCenterOf(pos).add(0,.5,0),Direction.UP,pos,false));
    }
    // Only clear vegetation on soil that can become farmland in a single hoe use.
    private static boolean clearableCover(ServerPlayer p, BlockPos pos){
        ServerLevel l=p.serverLevel();
        var soil=l.getBlockState(pos);
        if(!soil.is(Blocks.GRASS_BLOCK)&&!soil.is(Blocks.DIRT)&&!soil.is(Blocks.DIRT_PATH))return false;
        BlockPos above=pos.above();
        if(!Tunnel.accessible(p,l,above))return false;
        var cover=l.getBlockState(above);
        if(cover.hasBlockEntity()||!cover.getFluidState().isEmpty()||cover.is(BlockTags.CROPS))return false;
        boolean tall=cover.is(Blocks.TALL_GRASS)||cover.is(Blocks.LARGE_FERN)||cover.is(BlockTags.TALL_FLOWERS);
        if(tall&&!Tunnel.accessible(p,l,above.above()))return false;
        return tall||cover.is(Blocks.SHORT_GRASS)||cover.is(Blocks.FERN)||cover.is(BlockTags.SMALL_FLOWERS);
    }
    private static boolean eligible(ServerPlayer p,InteractionHand hand,BlockPos pos){
        ServerLevel l=p.serverLevel();
        if(!Tunnel.accessible(p,l,pos)||!irrigated(l,pos))return false;
        var result=l.getBlockState(pos).getToolModifiedState(context(p,hand,pos),ItemAbilities.HOE_TILL,true);
        return (result!=null&&result.is(Blocks.FARMLAND))||clearableCover(p,pos);
    }
    @SubscribeEvent public static void start(PlayerInteractEvent.RightClickBlock e){
        if(!(e.getEntity() instanceof ServerPlayer p)||!Settings.TILLING||p.isShiftKeyDown()||p.isSpectator()||!p.getAbilities().mayBuild||e.getFace()==Direction.DOWN)return;
        ItemStack tool=p.getItemInHand(e.getHand());
        if(tool.isEmpty()||!tool.canPerformAction(ItemAbilities.HOE_TILL) )return;
        BlockPos start=e.getPos();
        if(!eligible(p,e.getHand(),start)){
            BlockPos below=start.below();
            if(eligible(p,e.getHand(),below)&&clearableCover(p,below))start=below;
            else {
                BlockPos soil=start.below(2);
                var lower=p.serverLevel().getBlockState(soil.above());
                if(!(lower.is(Blocks.TALL_GRASS)||lower.is(Blocks.LARGE_FERN)||lower.is(BlockTags.TALL_FLOWERS))||!p.serverLevel().getBlockState(start).is(lower.getBlock())||!eligible(p,e.getHand(),soil)||!clearableCover(p,soil))return;
                start=soil;
            }
        }
        jobs.putIfAbsent(p.getUUID(),new Job(p,e.getHand(),start));
        e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post e){
        if(!(e.getEntity() instanceof ServerPlayer p))return;
        Job j=jobs.get(p.getUUID());if(j==null)return;
        for(int n=0;n<8;n++){
            if(!Settings.TILLING||!p.isAlive()||p.isSpectator()||!p.getAbilities().mayBuild||p.serverLevel()!=j.level||j.tool.isEmpty()||p.getItemInHand(j.hand)!=j.tool||j.pending.isEmpty()){
                jobs.remove(p.getUUID());return;
            }
            BlockPos pos=j.pending.removeFirst();
            if(!eligible(p,j.hand,pos))continue;
            if(clearableCover(p,pos)){
                if(!j.level.destroyBlock(pos.above(),true,p))continue;
                if(j.tool.isEmpty()||p.getItemInHand(j.hand)!=j.tool){jobs.remove(p.getUUID());return;}
            }
            // Revalidate after clearing before using the tool.
            var result=j.level.getBlockState(pos).getToolModifiedState(context(p,j.hand,pos),ItemAbilities.HOE_TILL,true);
            if(result==null||!result.is(Blocks.FARMLAND))continue;
            // Normal item interaction applies sound, durability, enchantments and break events.
            j.tool.useOn(context(p,j.hand,pos));
            if(j.level.getBlockState(pos).is(Blocks.FARMLAND)){
                p.swing(j.hand,true);
                for(Direction d:NEIGHBORS)j.add(pos.relative(d));
            }
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){jobs.remove(e.getEntity().getUUID());}
}
