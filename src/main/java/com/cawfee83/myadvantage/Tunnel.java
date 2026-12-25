package com.cawfee83.myadvantage;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber(modid=MyAdvantage.ID, bus=EventBusSubscriber.Bus.GAME)
public final class Tunnel {
    static final TagKey<Block> NATURAL=TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(MyAdvantage.ID,"excavatable"));
    static final TagKey<Block> ORES=TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c","ores"));
    private static final Map<UUID,Job> jobs=new HashMap<>();
    private static final Direction[] WALLS={Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};
    private static final class Job {
        final ServerLevel level; final BlockPos start; final Direction direction; final ItemStack tool;
        final boolean stopAtOpening;
        int pendingDark=-1;
        int index=0, wait=0, litThrough=0, placements=0; boolean finishing=false, noTorches=false; BlockPos breaking; int xp;
        Job(ServerPlayer p,BlockPos start,boolean stop){this.stopAtOpening=stop;this.level=p.serverLevel();this.start=start;this.direction=p.getDirection();this.tool=p.getMainHandItem();}
        BlockPos top(int i){return start.relative(direction,i);}
    }
    static boolean natural(BlockState state){return !state.hasBlockEntity() && (state.is(NATURAL)||state.is(ORES));}
    static boolean opening(net.minecraft.world.level.Level level,BlockPos top){
        BlockPos feet=top.below();
        return level.getBlockState(top).getCollisionShape(level,top).isEmpty()
            && level.getBlockState(feet).getCollisionShape(level,feet).isEmpty();
    }
    static void start(ServerPlayer p,boolean stop){
        if(jobs.containsKey(p.getUUID()) || !p.isAlive() || p.isSpectator() || !p.getAbilities().mayBuild || p.getMainHandItem().isEmpty())return;
        if(!(p.pick(p.blockInteractionRange(),0,false) instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK)return;
        BlockPos pos=hit.getBlockPos();
        if(!accessible(p,p.serverLevel(),pos) || !accessible(p,p.serverLevel(),pos.below()))return;
        jobs.put(p.getUUID(),new Job(p,pos,stop));
    }
    static boolean accessible(ServerPlayer p,ServerLevel l,BlockPos pos){
        return l.hasChunkAt(pos)&&l.mayInteract(p,pos)&&l.getWorldBorder().isWithinBounds(pos)&&!l.isOutsideBuildHeight(pos);
    }
    private static boolean eligible(ServerPlayer p,ServerLevel l,BlockPos pos){
        if(!accessible(p,l,pos))return false;
        BlockState s=l.getBlockState(pos);
        if(s.isAir()||LavaPlug.fluid(s))return true;
        return natural(s)&&s.getFluidState().isEmpty()&&s.getDestroySpeed(l,pos)>=0&&(p.getAbilities().instabuild||p.hasCorrectToolForDrops(s));
    }
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST) public static void drops(BlockDropsEvent e){
        if(e.getBreaker() instanceof ServerPlayer p){Job j=jobs.get(p.getUUID());if(j!=null && e.getPos().equals(j.breaking) && !e.isCanceled()) {
            for(var drop:e.getDrops()) {drop.setPos(p.getX(),p.getY()+0.1,p.getZ());drop.setDeltaMovement(Vec3.ZERO);}
            j.xp += e.getDroppedExperience(); e.setDroppedExperience(0);
        }}
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){jobs.remove(e.getEntity().getUUID());}
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer p))return;
        Job j=jobs.get(p.getUUID());if(j==null)return;
        if(!p.isAlive()||p.isSpectator()||p.serverLevel()!=j.level||p.distanceToSqr(Vec3.atCenterOf(j.start))>100){jobs.remove(p.getUUID());return;}
        if(!j.finishing&&(p.getMainHandItem()!=j.tool||j.tool.isEmpty()))j.finishing=true;
        if(j.wait>0){j.wait--;return;}
        if(!j.finishing){
            BlockPos top=j.top(j.index);
            if(j.index>=Settings.LENGTH||!accessible(p,j.level,top)||!accessible(p,j.level,top.below()))
                j.finishing=true;
            else if(j.stopAtOpening&&opening(j.level,top))j.finishing=true;
            else {
                // Forward fluid seals can turn an opening into solid cobble.
                // Remember that boundary before securing the last rock face.
                BlockPos next=top.relative(j.direction);
                boolean boundary=j.stopAtOpening&&j.index+1<Settings.LENGTH
                    &&accessible(p,j.level,next)&&accessible(p,j.level,next.below())&&opening(j.level,next);
                if(!LavaPlug.secure(p,top,j.direction)){j.finishing=true;return;}
                boolean success=reinforceCeiling(p,j,top)&&!j.tool.isEmpty()&&p.getMainHandItem()==j.tool&&mine(p,j,top)&&!j.tool.isEmpty()&&p.getMainHandItem()==j.tool&&mine(p,j,top.below());
                if(success)j.index++;else j.finishing=true;
                if(boundary||j.index>=Settings.LENGTH)j.finishing=true;
                j.wait=1;
                return;
            }
        }
        // Lighting pass after excavation. Wait between placements for light propagation.
        if(Settings.LIGHTING && !j.noTorches && j.litThrough<j.index && j.placements<j.index){
            while(j.litThrough<j.index&&!needsLight(j,j.litThrough))j.litThrough++;
            if(j.litThrough<j.index){
                int dark=j.litThrough;
                // Require a stable low reading after block updates. Never use an
                // already-lit section as the destination for a new torch.
                if(j.pendingDark!=dark){j.pendingDark=dark;j.wait=3;return;}
                j.pendingDark=-1;
                int end=dark;
                while(end+1<j.index&&end-dark<14-Settings.MIN_LIGHT&&needsLight(j,end+1))end++;
                boolean placed=false;
                for(int i=Math.min(end,dark+13-Settings.MIN_LIGHT);i>=dark;i--){if(light(p,j.top(i),j.direction,i-dark,false)){placed=true;break;}}
                if(!placed){
                    for(int i=end;i>=dark;i--){if(light(p,j.top(i),j.direction,i-dark,true)){placed=true;break;}}
                }
                if(!placed){j.noTorches=true;p.displayClientMessage(Component.literal("MyAdvantage: unable to light remaining tunnel."),true);}
                else {j.placements++;j.wait=4;return;}
            }
        }
        jobs.remove(p.getUUID());
    }
    private static boolean needsLight(Job j,int index){
        var level=j.level;
        BlockPos feet=j.top(index).below();
        if(!level.hasChunkAt(feet)||!level.getBlockState(feet).isAir()
            ||level.getBrightness(LightLayer.BLOCK,feet)>=Settings.MIN_LIGHT)return false;
        // Direct torch light along a clear straight passage is a lower bound
        // while the lighting engine catches up. Never infer through walls.
        for(int sign:new int[]{-1,1}){
            for(int d=0;d<=14-Settings.MIN_LIGHT;d++){
                var q=feet.relative(j.direction,sign*d);
                if(!level.hasChunkAt(q))break;
                var low=level.getBlockState(q);
                if(low.is(Blocks.TORCH)||low.is(Blocks.WALL_TORCH))return false;
                if(!low.isAir())break;
                var high=level.getBlockState(q.above());
                if(d<=13-Settings.MIN_LIGHT&&(high.is(Blocks.WALL_TORCH)||high.is(Blocks.TORCH)))return false;
            }
        }
        return true;
    }
    private static boolean lavaNearby(ServerLevel l,BlockPos pos){
        for(Direction d:Direction.values())if(l.getFluidState(pos.relative(d)).is(net.minecraft.tags.FluidTags.LAVA))return true;
        return false;
    }
    private static boolean mine(ServerPlayer p,Job j,BlockPos pos){
        if(!accessible(p,j.level,pos))return false;
        if(!eligible(p,j.level,pos))return true; // protected or unsuitable: skip individual block
        BlockState state=j.level.getBlockState(pos);if(state.isAir())return true;
        if(LavaPlug.fluid(state))return Settings.PLUG_LAVA && j.level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
        j.breaking=pos; j.xp=0;
        try {boolean ok=p.gameMode.destroyBlock(pos);if(ok){if(j.xp>0)net.minecraft.world.entity.ExperienceOrb.award(j.level,p.position(),j.xp);j.level.levelEvent(2001,pos,Block.getId(state));p.swing(net.minecraft.world.InteractionHand.MAIN_HAND,true);}return ok;}
        finally{j.breaking=null;}
    }
    // Replace only natural, harvestable falling terrain directly above a slice.
    // Reserve the filler before harvesting, and finish support even if the tool breaks.
    private static boolean reinforceCeiling(ServerPlayer p,Job j,BlockPos top){
        BlockPos ceiling=top.above();
        if(!accessible(p,j.level,ceiling))return true;
        BlockState state=j.level.getBlockState(ceiling);
        if(!(state.getBlock() instanceof FallingBlock)||!natural(state)||!eligible(p,j.level,ceiling))return true;
        if(!eligible(p,j.level,top)||!eligible(p,j.level,top.below()))return true;
        boolean creative=p.getAbilities().instabuild;
        var source=creative?null:TorchSupply.find(p,s->s.is(Items.COBBLESTONE));
        if(!creative&&source==null)return true;
        ItemStack filler=creative?new ItemStack(Items.COBBLESTONE):source.take();
        if(filler.isEmpty())return true;
        boolean placed=false;
        try {
            if(!mine(p,j,ceiling))return false;
            if(!j.level.getBlockState(ceiling).isAir())return false;
            placed=j.level.setBlock(ceiling,Blocks.COBBLESTONE.defaultBlockState(),3);
            if(placed){
                var sound=Blocks.COBBLESTONE.defaultBlockState().getSoundType();
                j.level.playSound(null,ceiling,sound.getPlaceSound(),net.minecraft.sounds.SoundSource.BLOCKS,(sound.getVolume()+1)/2,sound.getPitch()*.8f);
            }
            return placed;
        } finally {
            if(!creative&&!placed)source.refund(filler);
            p.getInventory().setChanged();p.containerMenu.broadcastChanges();
        }
    }
    private static boolean light(ServerPlayer p,BlockPos top,Direction forward,int distance,boolean floorOnly){
        ServerLevel l=p.serverLevel();
        if(!floorOnly){
        for(Direction d:WALLS){if(d.getAxis()==forward.getAxis()||distance>13-Settings.MIN_LIGHT)continue;BlockPos support=top.relative(d);if(!l.getBlockState(support).isFaceSturdy(l,support,d.getOpposite()))continue;
            if(!l.getBlockState(top).isAir())continue;
            if(TorchPlacement.placeAt(p,new BlockHitResult(Vec3.atCenterOf(support).add(Vec3.atLowerCornerOf(d.getOpposite().getNormal()).scale(.5)),d.getOpposite(),support,false)))return true;
        }
        return false;
        }
        BlockPos support=top.below(2);if(distance<=14-Settings.MIN_LIGHT&&l.getBlockState(top.below()).isAir()&&l.getBlockState(support).isFaceSturdy(l,support,Direction.UP))return TorchPlacement.placeAt(p,new BlockHitResult(Vec3.atCenterOf(support).add(0,.5,0),Direction.UP,support,false));
        return false;
    }
}
