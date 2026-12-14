package com.cawfee83.myadvantage;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.network.chat.Component;

/** Builds a dry shell one slice at a time, with a temporary bulkhead ahead of fluids. */
final class LavaPlug {
    static boolean fluid(BlockState s) { return s.is(Blocks.WATER)||s.is(Blocks.LAVA); }
    private record Reserved(TorchSupply.Source source, ItemStack stack) {}
    private static boolean fail(ServerPlayer p,String reason){p.displayClientMessage(Component.literal("MyAdvantage: "+reason),true);return false;}
    static boolean secure(ServerPlayer p,BlockPos top,Direction forward){
        var l=p.serverLevel();
        var bottom=top.below();
        Set<BlockPos> needed=new LinkedHashSet<>();
        for(BlockPos interior:List.of(top,bottom)){
            if(!Tunnel.accessible(p,l,interior))return fail(p,"tunnel boundary reached.");
            var state=l.getBlockState(interior);
            if(!state.getFluidState().isEmpty()&&!fluid(state))return fail(p,"protected fluid-containing block in passage.");
            if(fluid(state)&&!Settings.PLUG_LAVA)return fail(p,"fluid sealing disabled.");
            for(Direction d:Direction.values()){
                BlockPos side=interior.relative(d);
                if(side.equals(top)||side.equals(bottom))continue;
                if(!l.hasChunkAt(side)||l.isOutsideBuildHeight(side))return fail(p,"tunnel boundary reached.");
                var s=l.getBlockState(side);
                boolean floor=interior.equals(bottom)&&d==Direction.DOWN;
                if(!s.getFluidState().isEmpty()){
                    if(!Settings.PLUG_LAVA||!fluid(s))return fail(p,"cannot seal fluid safely.");
                    needed.add(side);
                }else if(floor&&s.isAir())needed.add(side);
            }
        }
        // All required materials are reserved before opening this slice. Forward fluid plugs
        // become ordinary excavatable cobblestone in the next slice, or an end bulkhead.
        for(BlockPos pos:needed)if(!Tunnel.accessible(p,l,pos)||l.getBlockState(pos).hasBlockEntity())return fail(p,"protected tunnel boundary.");
        List<Reserved> stock=new ArrayList<>();
        boolean creative=p.getAbilities().instabuild;
        if(!creative){
            for(BlockPos pos:needed){
                var source=TorchSupply.find(p,s->s.is(Items.COBBLESTONE));
                if(source==null){refund(stock);return fail(p,"need cobblestone to continue safely.");}
                ItemStack stack=source.take();
                if(stack.isEmpty()){refund(stock);return fail(p,"need cobblestone to continue safely.");}
                stock.add(new Reserved(source,stack));
            }
        }
        int used=0;
        try {
            for(BlockPos pos:needed){
                var before=l.getBlockState(pos);
                if(!(before.isAir()||fluid(before)))return fail(p,"tunnel boundary changed.");
                if(!l.setBlock(pos,Blocks.COBBLESTONE.defaultBlockState(),3))return fail(p,"unable to seal tunnel.");
                used++;
                var sound=Blocks.COBBLESTONE.defaultBlockState().getSoundType();
                l.playSound(null,pos,sound.getPlaceSound(),net.minecraft.sounds.SoundSource.BLOCKS,(sound.getVolume()+1)/2,sound.getPitch()*.8f);
            }
            return true;
        }finally{
            for(int i=used;i<stock.size();i++)stock.get(i).source().refund(stock.get(i).stack());
            p.getInventory().setChanged();p.containerMenu.broadcastChanges();
        }
    }
    private static void refund(List<Reserved> stock){for(int i=stock.size()-1;i>=0;i--)stock.get(i).source().refund(stock.get(i).stack());}
}
