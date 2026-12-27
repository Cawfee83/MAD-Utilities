package com.cawfee83.myadvantage;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import static com.cawfee83.myadvantage.TransferRequest.Action.*;

@EventBusSubscriber(modid=MyAdvantage.ID,value=Dist.CLIENT)
public final class TransferButtons {
    @SubscribeEvent public static void init(ScreenEvent.Init.Post event){
        if(!(event.getScreen() instanceof AbstractContainerScreen<?> screen))return;
        if(screen instanceof InventoryScreen inventory){
            var button=new Arrow(0,0,"inventory_nearby",0xff69dcff,false,
                b->send(inventory.getMenu().containerId,NEARBY));
            position(inventory,button);
            event.addListener(button);
            return;
        }
        if(screen.getClass()!=ContainerScreen.class && screen.getClass()!=ShulkerBoxScreen.class)return;
        var menu=screen.getMenu();
        int count=StorageTransfers.storageSize(menu);
        if(count==0)return;
        // Fit inside the label strip, clear of slots and JEI's side panel.
        var first=menu.getSlot(count);
        int x=screen.getGuiLeft()+first.x+115, y=screen.getGuiTop()+first.y-13;
        event.addListener(new Arrow(x,y,"put",0xff78ef62,false,b->send(menu.containerId,Screen.hasShiftDown()?PUT_ALL:PUT_MATCHING)));
        event.addListener(new Arrow(x+16,y,"take",0xffff7265,true,b->send(menu.containerId,Screen.hasShiftDown()?TAKE_ALL:TAKE_MATCHING)));
        event.addListener(new Arrow(x+32,y,"nearby",0xff69dcff,false,b->send(menu.containerId,NEARBY)));
    }
    // Opening the recipe book can shift the inventory without another init.
    @SubscribeEvent public static void beforeRender(ScreenEvent.Render.Pre event){
        if(event.getScreen() instanceof InventoryScreen screen){
            for(var child:screen.children())if(child instanceof Arrow arrow)position(screen,arrow);
        }
    }
    private static void position(InventoryScreen screen,Arrow button){
        button.setPosition(screen.getGuiLeft()+153,screen.getGuiTop()+65);
        button.visible=screen.width>=379||!screen.getRecipeBookComponent().isVisible();
    }
    private static void send(int id,TransferRequest.Action action){
        PacketDistributor.sendToServer(new TransferRequest(id,action));
    }
    private static final class Arrow extends Button {
        private final int color;
        private final boolean down, nearby;
        Arrow(int x,int y,String name,int color,boolean down,OnPress click){
            super(x,y,15,12,Component.translatable("myadvantage.transfer."+name),click,DEFAULT_NARRATION);
            this.color=color; this.down=down; nearby=name.endsWith("nearby");
            setTooltip(Tooltip.create(getMessage()));
        }
        @Override protected void renderWidget(GuiGraphics g,int mouseX,int mouseY,float partial){
            int x=getX(),y=getY();
            g.fill(x,y,x+15,y+12,isHoveredOrFocused()?0xffffffff:0xff777777);
            g.fill(x+1,y+1,x+14,y+11,isHoveredOrFocused()?0xff52596a:0xff30343a);
            if(nearby){
                for(int d=-1;d<=1;d++){
                    int dx=x+7+4*d,dy=y+2+Math.abs(d)*2;
                    g.fill(dx-1,dy,dx+2,dy+2,color);
                    g.fill(dx,dy+2,dx+1,y+8,color);
                }
                g.fill(x+3,y+7,x+12,y+8,color);
                g.fill(x+6,y+8,x+9,y+10,color);
            }else{
                for(int i=0;i<4;i++){
                    int dy=y+(down?9-i:2+i);
                    g.fill(x+7-i,dy,x+8+i,dy+1,color);
                }
                g.fill(x+6,y+(down?2:6),x+9,y+(down?6:10),color);
            }
        }
    }
}
