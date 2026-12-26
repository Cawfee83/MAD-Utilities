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
    private static Direction lastFace;
    private static DigMode lastMode;
    private static int count,lastLimit;
    private static long lastRefresh;
    private static boolean active(Minecraft mc){
        return mc.player!=null&&mc.level!=null&&mc.screen==null&&!mc.player.isSpectator()
            &&ClientControls.EXCAVATE.isDown()&&!mc.options.hideGui;
    }
    private static void refresh(Minecraft mc){
        if(mc.player.getMainHandItem().isEmpty()||!(mc.hitResult instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK){
            cached=List.of();count=0;lastTarget=null;return;
        }
        Direction dir=mc.player.getDirection();
        long now=System.nanoTime();
        var tool=mc.player.getMainHandItem();
        var mode=Settings.MODE;
        if(lastLevel==mc.level&&hit.getBlockPos().equals(lastTarget)&&dir==lastDirection
            &&net.minecraft.world.item.ItemStack.matches(tool,lastTool)&&lastMode==mode
            &&lastFace==hit.getDirection()&&lastLength==Settings.LENGTH&&lastLimit==Settings.MAX_BLOCKS
            &&now-lastRefresh<250_000_000L)return;
        List<Outline> boxes=new ArrayList<>();
        count=0;
        if(mode.walkableTunnel()){
            for(int i=0;i<Settings.LENGTH&&count<Settings.MAX_BLOCKS;i++){
                BlockPos top=hit.getBlockPos().relative(dir,i);
                if(!mc.level.hasChunkAt(top)||mc.level.isOutsideBuildHeight(top)||mc.level.isOutsideBuildHeight(top.below()))break;
                if(mode==DigMode.OPENING&&Tunnel.opening(mc.level,top))break;
                for(var pos:List.of(top,top.below())){
                    if(count>=Settings.MAX_BLOCKS)break;
                    boolean ok=eligible(mc,pos);
                    boxes.add(new Outline(pos,ok?0xAA55EE88:0xDDF05252));
                    var state=mc.level.getBlockState(pos);
                    if(ok&&!state.isAir()&&!LavaPlug.fluid(state))count++;
                }
            }
        }else{
            var plan=new Excavation(mc.player,hit,mode,Settings.MAX_BLOCKS);
            for(var t:plan.targets)boxes.add(new Outline(t.pos(),0xAA55EE88));
            for(var pos:plan.blocked)boxes.add(new Outline(pos,0xDDF05252));
            count=plan.targets.size();
        }
        cached=List.copyOf(boxes);
        lastTarget=hit.getBlockPos();lastDirection=dir;lastLevel=mc.level;lastTool=tool.copy();
        lastMode=mode;lastLength=Settings.LENGTH;lastRefresh=now;lastFace=hit.getDirection();lastLimit=Settings.MAX_BLOCKS;
    }
    @SubscribeEvent public static void hud(net.neoforged.neoforge.client.event.RenderGuiEvent.Post event){
        Minecraft mc=Minecraft.getInstance();
        if(!active(mc))return;
        refresh(mc);
        var g=event.getGuiGraphics();
        var font=mc.font;
        int x=8,y=g.guiHeight()/2-55;
        g.fill(x-3,y-4,x+165,y+101,0xCF11161E);
        for(int i=-2;i<=2;i++){
            var mode=Settings.MODE.offset(i);
            int row=y+14*(i+2);
            if(i==0)g.fill(x-3,row-2,x+165,row+11,0x603F526A);
            g.pose().pushPose();
            g.pose().translate(x,row,0);
            if(i==0)g.pose().scale(1.12f,1.12f,1);
            g.drawString(font,(i==0?"> ":"  ")+mode.label,0,0,mode.color);
            g.pose().popPose();
        }
        var tool=mc.player.getMainHandItem();
        boolean damage=tool.isDamageableItem()&&!mc.player.getAbilities().instabuild;
        g.drawString(font,"Blocks "+count+"/"+Settings.MAX_BLOCKS, x,y+70,0xFFFFFF);
        g.drawString(font,damage?"Est. durability ~"+count+" / "+(tool.getMaxDamage()-tool.getDamageValue()):"Durability cost 0",
            x,y+80,damage&&count>=tool.getMaxDamage()-tool.getDamageValue()?0xFF8888:0xDDDDDD);
        g.drawString(font,"Shift + Scroll to cycle",x,y+90,0xB4C8DC);
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL||!Settings.PREVIEW)return;
        Minecraft mc=Minecraft.getInstance();
        if(!active(mc))return;
        refresh(mc);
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
