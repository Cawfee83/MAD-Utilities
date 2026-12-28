package com.cawfee83.myadvantage;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
    private static final Map<UUID,Job> jobs=new HashMap<>();
    private static final Direction[] WALLS={Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};
    private static final class Job {
        final ServerLevel level; final BlockPos start; final Direction direction; final ItemStack tool;
        final boolean emptyHand;
        boolean sameHand(ServerPlayer player){
            var held=player.getMainHandItem();
            return emptyHand ? player.isCreative() && held.isEmpty() : held==tool && !tool.isEmpty();
        }
        final DigMode mode;
        final int limit;
        final List<Excavation.Target> targets;
        final List<ItemStack> loot=new ArrayList<>();
        final BlockState initial;
        float progress;
        int crack=-1;
        boolean digging=true;
        int mined, phase;
        boolean boundary;
        int pendingDark=-1;
        int index=0, wait=0, litThrough=0, placements=0; boolean finishing=false, noTorches=false; BlockPos breaking; int xp;
        Job(ServerPlayer p,BlockHitResult hit,DigMode mode,int limit){
            this.mode=mode;
            this.limit=limit;
            level=p.serverLevel();
            start=hit.getBlockPos();
            initial=level.getBlockState(start);
            direction=p.getDirection();
            tool=p.getMainHandItem();emptyHand=tool.isEmpty();
            targets=mode.walkableTunnel()?List.of():new Excavation(p,hit,mode,limit).targets;
        }
        BlockPos top(int i){return start.relative(direction,i);}
    }
    static boolean tunnelTorch(BlockState s){
        return s.is(Blocks.TORCH)||s.is(Blocks.WALL_TORCH);
    }
    static boolean opening(net.minecraft.world.level.Level level,BlockPos top){
        BlockPos feet=top.below();
        return level.getBlockState(top).getCollisionShape(level,top).isEmpty()
            && level.getBlockState(feet).getCollisionShape(level,feet).isEmpty();
    }
    static void start(ServerPlayer p,DigMode mode,int requested,BlockPos target){
        if(jobs.containsKey(p.getUUID()) || !p.isAlive() || p.isSpectator() || !p.getAbilities().mayBuild || (!p.isCreative() && p.getMainHandItem().isEmpty()))return;
        if(!(p.pick(p.blockInteractionRange(),0,false) instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK)return;
        BlockPos pos=hit.getBlockPos();
        if(!accessible(p,p.serverLevel(),pos) || (mode.walkableTunnel()&&!accessible(p,p.serverLevel(),pos.below())))return;
        var state=p.serverLevel().getBlockState(pos);
        if(!pos.equals(target)||!Excavation.harvestable(p,p.serverLevel(),pos,state)
                ||(mode.walkableTunnel()&&tunnelTorch(state)))return;
        Job j=new Job(p,hit,mode,Math.min(Settings.MAX_BLOCKS,Settings.cap(requested)));
        if(!mode.walkableTunnel()&&(j.targets.isEmpty()||!j.targets.getFirst().pos().equals(pos)))return;
        jobs.put(p.getUUID(),j);
    }

    static void releaseAttack(ServerPlayer p){
        Job j=jobs.get(p.getUUID());
        if(j!=null&&j.digging)finish(p);
    }

    private static void cracks(ServerPlayer p,Job j,int stage){
        if(j.crack==stage)return;
        j.crack=stage;
        // Use a distinct source so the miner also receives the crack overlay.
        j.level.destroyBlockProgress(~p.getId(),j.start,stage);
    }

    private static boolean digFirst(ServerPlayer p,Job j){
        if(!accessible(p,j.level,j.start)||j.level.getBlockState(j.start)!=j.initial
                ||!(p.pick(p.blockInteractionRange(),0,false) instanceof BlockHitResult hit)
                ||hit.getType()!=HitResult.Type.BLOCK||!j.start.equals(hit.getBlockPos())
                ||!Excavation.harvestable(p,j.level,j.start,j.initial)){
            finish(p);
            return false;
        }
        float speed=p.getAbilities().instabuild?1.0F:j.initial.getDestroyProgress(p,j.level,j.start);
        if(!(speed>0)){finish(p);return false;}
        j.progress+=speed;
        if(j.progress<1.0F){
            cracks(p,j,(int)(j.progress*10));
            if(!p.swinging)p.swing(net.minecraft.world.InteractionHand.MAIN_HAND,true);
            return false;
        }
        cracks(p,j,-1);
        j.digging=false;
        return true;
    }
    static boolean accessible(ServerPlayer p,ServerLevel l,BlockPos pos){
        return l.hasChunkAt(pos)&&l.mayInteract(p,pos)&&l.getWorldBorder().isWithinBounds(pos)&&!l.isOutsideBuildHeight(pos);
    }
    private static boolean eligible(ServerPlayer p,ServerLevel l,BlockPos pos){
        if(!accessible(p,l,pos))return false;
        BlockState s=l.getBlockState(pos);
        if(s.isAir()||LavaPlug.fluid(s))return true;
        return Excavation.harvestable(p,l,pos,s);
    }
    private static void collect(Job j,ItemStack stack){
        for(var stored:j.loot){
            if(!ItemStack.isSameItemSameComponents(stored,stack))continue;
            int move=Math.min(stack.getCount(),stored.getMaxStackSize()-stored.getCount());
            if(move>0){stored.grow(move);stack.shrink(move);}
            if(stack.isEmpty())return;
        }
        if(!stack.isEmpty())j.loot.add(stack);
    }
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST) public static void drops(BlockDropsEvent e){
        if(e.getBreaker() instanceof ServerPlayer p){Job j=jobs.get(p.getUUID());if(j!=null && e.getPos().equals(j.breaking) && !e.isCanceled()) {
            for(var drop:e.getDrops())collect(j,drop.getItem().copy());
            e.getDrops().clear();
            j.xp+=e.getDroppedExperience();
            e.setDroppedExperience(0);
        }}
    }
    // Remove first so overlapping termination events cannot pay out twice.
    static void finish(ServerPlayer p){
        Job j=jobs.remove(p.getUUID());
        if(j==null)return;
        cracks(p,j,-1);
        var level=p.serverLevel();
        for(var stack:j.loot){
            var item=new net.minecraft.world.entity.item.ItemEntity(level,p.getX(),p.getY()+0.1,p.getZ(),stack);
            item.setDeltaMovement(Vec3.ZERO);
            item.setDefaultPickUpDelay();
            level.addFreshEntity(item);
        }
        if(j.xp>0)net.minecraft.world.entity.ExperienceOrb.award(level,p.position(),j.xp);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){
        if(e.getEntity() instanceof ServerPlayer p)finish(p);
    }
    @SubscribeEvent public static void changed(PlayerEvent.PlayerChangedDimensionEvent e){
        if(e.getEntity() instanceof ServerPlayer p)finish(p);
    }
    @SubscribeEvent public static void death(net.neoforged.neoforge.event.entity.living.LivingDeathEvent e){
        if(e.getEntity() instanceof ServerPlayer p)finish(p);
    }
    // Following an excavation is fine. Only cancel when away from the whole worked path.
    private static boolean nearby(ServerPlayer p,Job j){
        if(p.distanceToSqr(Vec3.atCenterOf(j.start))<=100)return true;
        for(int i=0;i<j.index;i++){
            BlockPos pos=j.mode.walkableTunnel()?j.top(i):j.targets.get(i).pos();
            if(p.distanceToSqr(Vec3.atCenterOf(pos))<=100)return true;
        }
        return false;
    }
    private static void notice(ServerPlayer p,String text){
        p.displayClientMessage(Component.literal("MyAdvantage: "+text),true);
    }
    private static boolean ready(ServerPlayer p,Job j){
        return j.mined<j.limit&&j.sameHand(p);
    }
    private static void advanceTunnel(ServerPlayer p,Job j){
        BlockPos top=j.top(j.index);
        if(j.index>=Settings.LENGTH||!accessible(p,j.level,top)||!accessible(p,j.level,top.below())){
            notice(p,"Tunnel length or world boundary reached.");
            j.finishing=true;
            return;
        }
        if(j.phase==0){
            if(j.mode==DigMode.OPENING&&opening(j.level,top)){j.finishing=true;return;}
            // Check before temporary fluid plugs alter the next slice.
            BlockPos next=top.relative(j.direction);
            j.boundary=j.mode==DigMode.OPENING&&j.index+1<Settings.LENGTH
                &&accessible(p,j.level,next)&&accessible(p,j.level,next.below())&&opening(j.level,next);
            if(!LavaPlug.secure(p,top,j.direction)){j.finishing=true;return;}
            int before=j.mined;
            if(!reinforceCeiling(p,j,top)){notice(p,"Ceiling reinforcement failed.");j.finishing=true;return;}
            j.phase=1;
            if(before!=j.mined)return;
        }
        if(j.phase==1){
            if(!mine(p,j,top)){notice(p,"Unable to break upper tunnel block.");j.finishing=true;return;}
            j.phase=2;
            return;
        }
        if(!mine(p,j,top.below())){notice(p,"Unable to break lower tunnel block.");j.finishing=true;return;}
        j.phase=0;
        j.index++;
        j.finishing=j.boundary||j.index>=Settings.LENGTH;
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer p))return;
        Job j=jobs.get(p.getUUID());if(j==null)return;
        if(!p.isAlive()||p.isSpectator()||!p.getAbilities().mayBuild||p.serverLevel()!=j.level){
            finish(p);return;
        }
        if(!j.sameHand(p)){
            notice(p,"Tool changed or broke.");
            finish(p);return;
        }
        if(j.digging&&!digFirst(p,j))return;
        if(!nearby(p,j)){
            notice(p,"Too far from excavation.");
            finish(p);return;
        }
        if(j.wait>0){j.wait--;return;}
        if(!j.mode.walkableTunnel()){
            if(!ready(p,j)||j.index>=j.targets.size()){finish(p);return;}
            var target=j.targets.get(j.index++);
            var pos=target.pos();
            if(!accessible(p,j.level,pos)){
                notice(p,"Unloaded or protected block at "+pos.toShortString());
                finish(p);return;
            }
            var state=j.level.getBlockState(pos);
            if(!state.is(target.block())){
                // A neighbor update may have already popped a queued plant or torch.
                // Never break its replacement. Linear patterns must still stop at gaps.
                if(j.mode==DigMode.BORE||j.mode==DigMode.UP||j.mode==DigMode.DOWN){
                    notice(p,"Path changed at "+pos.toShortString());
                    finish(p);return;
                }
            }else if(!mine(p,j,pos)){
                notice(p,"Cannot harvest "+state.getBlock().getName().getString()+" at "+pos.toShortString());
                finish(p);return;
            }
            if(j.index==j.targets.size())finish(p);
            return;
        }
        if(!j.finishing&&ready(p,j)){
            advanceTunnel(p,j);
            return;
        }
        if(!j.finishing&&j.mined>=j.limit)notice(p,"Reached "+j.limit+" block limit.");
        j.finishing=true;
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
        finish(p);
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
        BlockState state=j.level.getBlockState(pos);
        if(j.mode.walkableTunnel()){
            if(state.isAir()||tunnelTorch(state))return true;
            if(LavaPlug.fluid(state))return Settings.PLUG_LAVA && j.level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
        }
        if(!Excavation.harvestable(p,j.level,pos,state))return j.mode.walkableTunnel();
        if(!ready(p,j))return false;
        j.breaking=pos;
        try {boolean ok=p.gameMode.destroyBlock(pos);if(ok){j.mined++;j.level.levelEvent(2001,pos,Block.getId(state));p.swing(net.minecraft.world.InteractionHand.MAIN_HAND,true);}return ok;}
        finally{j.breaking=null;}
    }
    // Replace only harvestable falling terrain directly above a slice.
    // Reserve the filler before harvesting, and finish support even if the tool breaks.
    private static boolean reinforceCeiling(ServerPlayer p,Job j,BlockPos top){
        BlockPos ceiling=top.above();
        if(!accessible(p,j.level,ceiling))return true;
        BlockState state=j.level.getBlockState(ceiling);
        if(!(state.getBlock() instanceof FallingBlock)||state.hasBlockEntity()||state.is(net.minecraft.tags.BlockTags.ANVIL)||!eligible(p,j.level,ceiling))return true;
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
