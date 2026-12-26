package com.cawfee83.myadvantage;

import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Bounded, deterministic selections. The server always builds its own copy. */
final class Excavation {
    record Target(BlockPos pos,Block block){}
    final List<Target> targets=new ArrayList<>();
    final List<BlockPos> blocked=new ArrayList<>();
    private final Player player;
    private final Level level;
    private final int limit;

    static boolean harvestable(Player p,Level level,BlockPos pos,BlockState s){
        if(s.isAir()||s.getDestroySpeed(level,pos)<0)return false;
        // Reject standalone fluids while allowing waterlogged blocks.
        var fluid=s.getFluidState();
        if(!fluid.isEmpty()&&fluid.createLegacyBlock().is(s.getBlock()))return false;
        return p.getMainHandItem().getItem().canAttackBlock(s,level,pos,p)
            &&(p.getAbilities().instabuild||s.canHarvestBlock(level,pos,p));
    }

    private boolean available(BlockPos pos){
        return !level.isOutsideBuildHeight(pos)&&level.hasChunkAt(pos)&&level.getWorldBorder().isWithinBounds(pos)
            &&(!(player instanceof ServerPlayer sp)||Tunnel.accessible(sp,sp.serverLevel(),pos));
    }
    private boolean add(BlockPos pos){
        return add(pos,true);
    }
    private boolean add(BlockPos pos,boolean skipAir){
        if(!available(pos))return false;
        var s=level.getBlockState(pos);
        if(s.isAir())return skipAir;
        if(!harvestable(player,level,pos,s)){
            blocked.add(pos);
            return false;
        }
        targets.add(new Target(pos,s.getBlock()));
        return true;
    }
    Excavation(Player p,BlockHitResult hit,DigMode mode,int limit){
        player=p;
        level=p.level();
        this.limit=limit;
        BlockPos origin=hit.getBlockPos();
        if(!available(origin))return;
        switch(mode){
            case BORE -> {
                Direction forward=hit.getDirection().getOpposite();
                for(int i=0;i<limit;i++){
                    if(!add(origin.relative(forward,i),false))break;
                }
            }
            case SHAPELESS -> connected(origin);
            case SMALL,LARGE -> square(origin,hit.getDirection(),mode==DigMode.SMALL?1:2);
            case DOWN,UP -> stairs(origin,p.getDirection(),mode==DigMode.UP?1:-1);
            default -> throw new IllegalArgumentException("Use tunnel traversal");
        }
    }
    // Derive material tags once from the target. Never expand the family
    // through a second tag on a neighboring ore or through a shared host rock.
    private static Set<TagKey<Block>> oreFamilies(BlockState first){
        Set<TagKey<Block>> tags=new HashSet<>();
        first.getTags().forEach(tag->{
            var id=tag.location();
            String path=id.getPath();
            if(id.getNamespace().equals("minecraft")&&path.endsWith("_ores")){
                path="ores/"+path.substring(0,path.length()-5);
            }else if(!id.getNamespace().equals("c")&&!id.getNamespace().equals("forge"))return;
            if(!path.startsWith("ores/")||path.length()==5)return;
            String material=path.substring(5);
            tags.add(TagKey.create(Registries.BLOCK,ResourceLocation.fromNamespaceAndPath("minecraft",material+"_ores")));
            for(String ns:List.of("c","forge"))
                tags.add(TagKey.create(Registries.BLOCK,ResourceLocation.fromNamespaceAndPath(ns,path)));
        });
        return tags;
    }
    private static boolean matches(BlockState state,Block target,Set<TagKey<Block>> families){
        if(state.is(target))return true;
        for(var tag:families)if(state.is(tag))return true;
        return false;
    }
    private void connected(BlockPos start){
        var first=level.getBlockState(start);
        if(first.isAir())return;
        var families=oreFamilies(first);
        var queue=new ArrayDeque<BlockPos>();
        var seen=new HashSet<BlockPos>();
        queue.add(start);
        seen.add(start);
        while(!queue.isEmpty()&&targets.size()<limit){
            var pos=queue.remove();
            if(!available(pos)||!matches(level.getBlockState(pos),first.getBlock(),families)||!add(pos))continue;
            for(var d:Direction.values()){
                var next=pos.relative(d);
                if(seen.add(next))queue.add(next);
            }
            // Keep face neighbors first, then add the 12 edges and 8 corners.
            for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)for(int z=-1;z<=1;z++){
                if(Math.abs(x)+Math.abs(y)+Math.abs(z)<2)continue;
                var next=pos.offset(x,y,z);
                if(seen.add(next))queue.add(next);
            }
        }
    }
    private void square(BlockPos start,Direction face,int radius){
        Direction across=face.getAxis()==Direction.Axis.X?Direction.NORTH:Direction.EAST;
        Direction along=face.getAxis()==Direction.Axis.Y?Direction.NORTH:Direction.UP;
        for(int r=0;r<=radius;r++)
            for(int x=-r;x<=r;x++)for(int y=-r;y<=r;y++){
                if(targets.size()>=limit)return;
                if(Math.max(Math.abs(x),Math.abs(y))==r)
                    add(start.relative(across,x).relative(along,y));
            }
    }
    private void stairs(BlockPos start,Direction forward,int slope){
        // One diagonal layer per pass. Aim one block higher for more clearance.
        for(int i=0;i<limit;i++){
            var step=start.relative(forward,i).relative(Direction.UP,slope*i);
            if(!add(step,false))break;
        }
    }
}
