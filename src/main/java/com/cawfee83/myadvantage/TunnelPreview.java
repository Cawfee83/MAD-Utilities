package com.cawfee83.myadvantage;

import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid=MyAdvantage.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.GAME)
public final class TunnelPreview {
    private record Outline(BlockPos pos,int color){}
    private static List<Outline> cached = List.of();
    private static BlockPos lastTarget;
    private static Direction lastDirection;
    private static net.minecraft.client.multiplayer.ClientLevel lastLevel;
    private static net.minecraft.world.item.ItemStack lastTool = net.minecraft.world.item.ItemStack.EMPTY;
    private static int lastLength;
    private static boolean lastStop;
    private static long lastRefresh;
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL||!Settings.PREVIEW)return;
        Minecraft mc=Minecraft.getInstance();
        if(mc.player==null||mc.level==null||mc.screen!=null||mc.player.isSpectator()||mc.player.getMainHandItem().isEmpty()||!ClientControls.Ticks.alt()||!(mc.hitResult instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK)return;
        Direction dir=mc.player.getDirection();
        long now=System.nanoTime();
        var tool=mc.player.getMainHandItem();
        if(lastLevel!=mc.level||!hit.getBlockPos().equals(lastTarget)||dir!=lastDirection||!net.minecraft.world.item.ItemStack.matches(tool,lastTool)||lastStop!=Settings.STOP_AT_OPENING||lastLength!=Settings.LENGTH||now-lastRefresh>=250_000_000L){
        List<Outline> boxes=new ArrayList<>();
        for(int i=0;i<Settings.LENGTH;i++){
            BlockPos top=hit.getBlockPos().relative(dir,i);
            BlockPos bottom=top.below();
            if(!mc.level.hasChunkAt(top)||!mc.level.hasChunkAt(bottom))break;
            if(Settings.STOP_AT_OPENING&&Tunnel.opening(mc.level,top))break;
            boolean a=eligible(mc,top), b=eligible(mc,bottom);
            boxes.add(new Outline(top,a?0xAA55EE88:0xDDF05252));
            boxes.add(new Outline(bottom,b?0xAA55EE88:0xDDF05252));
        }
        cached=List.copyOf(boxes);lastTarget=hit.getBlockPos();lastDirection=dir;lastLevel=mc.level;lastTool=tool.copy();lastStop=Settings.STOP_AT_OPENING;lastLength=Settings.LENGTH;lastRefresh=now;
        }
        if(cached.isEmpty())return;
        Vec3 cam=e.getCamera().getPosition();
        Matrix4f mat=e.getModelViewMatrix();
        RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.disableDepthTest();RenderSystem.depthMask(false);
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder buf=Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES,DefaultVertexFormat.POSITION_COLOR);
            for(Outline o:cached)box(buf,mat,o.pos,cam,o.color);
            BufferUploader.drawWithShader(buf.buildOrThrow());
        }finally{RenderSystem.depthMask(true);RenderSystem.enableDepthTest();RenderSystem.disableBlend();}
    }
    private static boolean eligible(Minecraft mc,BlockPos pos){
        var l=mc.level;var s=l.getBlockState(pos);
        if(l.isOutsideBuildHeight(pos)||!l.getWorldBorder().isWithinBounds(pos))return false;
        return s.isAir()||(Settings.PLUG_LAVA&&LavaPlug.fluid(s))||(Tunnel.natural(s)&&s.getFluidState().isEmpty()&&s.getDestroySpeed(l,pos)>=0&&(mc.player.getAbilities().instabuild||mc.player.hasCorrectToolForDrops(s)));
    }
    private static void box(BufferBuilder b,Matrix4f m,BlockPos p,Vec3 camera,int color){
        float x=(float)(p.getX()-camera.x),y=(float)(p.getY()-camera.y),z=(float)(p.getZ()-camera.z);
        for(int v=0;v<8;v++)for(int bit=1;bit<=4;bit*=2){if((v&bit)!=0)continue;vertex(b,m,x,y,z,v,color);vertex(b,m,x,y,z,v|bit,color);}
    }
    private static void vertex(BufferBuilder b,Matrix4f m,float x,float y,float z,int v,int color){
        b.addVertex(m,x+((v&1)==0?.004f:.996f),y+((v&2)==0?.004f:.996f),z+((v&4)==0?.004f:.996f)).setColor(color);
    }
}
