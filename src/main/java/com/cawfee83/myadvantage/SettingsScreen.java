package com.cawfee83.myadvantage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@EventBusSubscriber(modid=MyAdvantage.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class SettingsScreen extends Screen {
    private final Screen parent;
    private int length, minLight;
    private boolean lighting,preview,plug,tilling;
    private DigMode pattern;
    private String error="";
    SettingsScreen(Screen parent){super(Component.literal("MyAdvantage"));this.parent=parent;pattern=Settings.MODE;length=Settings.LENGTH;minLight=Settings.MIN_LIGHT;lighting=Settings.LIGHTING;preview=Settings.PREVIEW;plug=Settings.PLUG_LAVA;tilling=Settings.TILLING;}
    @SubscribeEvent public static void register(FMLClientSetupEvent e){
        e.enqueueWork(()->ModList.get().getModContainerById(MyAdvantage.ID).ifPresent(c->c.registerExtensionPoint(IConfigScreenFactory.class, (container,parent)->new SettingsScreen(parent))));
    }
    private Component label(String name,boolean value){return Component.literal(name+": "+(value?"On":"Off"));}
    private Component mode(){return Component.literal("Pattern: "+pattern.label);}
    @Override protected void init(){
        int x=width/2-110,y=height/2-97;
        addRenderableWidget(new AbstractSliderButton(x,y,220,20,Component.literal("Tunnel length: "+length),(length-1)/63.0){
            @Override protected void updateMessage(){setMessage(Component.literal("Tunnel length: "+length));}
            @Override protected void applyValue(){length=1+(int)Math.round(value*63);}
        });
        addRenderableWidget(Button.builder(label("Automatic lighting",lighting),b->{lighting=!lighting;b.setMessage(label("Automatic lighting",lighting));}).bounds(x,y+24,220,20).build());
        addRenderableWidget(new AbstractSliderButton(x,y+48,220,20,Component.literal("Minimum tunnel light: "+minLight),(minLight-1)/12.0){
            @Override protected void updateMessage(){setMessage(Component.literal("Minimum tunnel light: "+minLight));}
            @Override protected void applyValue(){minLight=1+(int)Math.round(value*12);}
        });
        addRenderableWidget(Button.builder(label("Seal water / lava",plug),b->{plug=!plug;b.setMessage(label("Seal water / lava",plug));}).bounds(x,y+72,220,20).build());
        addRenderableWidget(Button.builder(label("Excavation preview",preview),b->{preview=!preview;b.setMessage(label("Excavation preview",preview));}).bounds(x,y+96,220,20).build());
        addRenderableWidget(Button.builder(label("Area tilling",tilling),b->{tilling=!tilling;b.setMessage(label("Area tilling",tilling));}).bounds(x,y+120,220,20).build());
        addRenderableWidget(Button.builder(mode(),b->{pattern=pattern.offset(1);b.setMessage(mode());})
            .bounds(x,y+144,220,20).tooltip(net.minecraft.client.gui.components.Tooltip.create(
                Component.literal("Hold the excavation key and Shift, then scroll to change patterns. Stop at opening ends excavation before the first two-block-high opening, including torch-lit tunnels and caves."))).build());
        addRenderableWidget(Button.builder(Component.literal("Defaults"),b->{length=32;minLight=7;pattern=DigMode.LONG;lighting=preview=plug=tilling=true;rebuildWidgets();}).bounds(x,y+170,70,20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"),b->onClose()).bounds(x+75,y+170,70,20).build());
        addRenderableWidget(Button.builder(Component.literal("Save"),b->save()).bounds(x+150,y+170,70,20).build());
    }
    private void save(){
        DigMode oldPattern=Settings.MODE;
        int oldLength=Settings.LENGTH,oldMinLight=Settings.MIN_LIGHT;boolean oldLighting=Settings.LIGHTING,oldPreview=Settings.PREVIEW,oldPlug=Settings.PLUG_LAVA,oldTilling=Settings.TILLING;
        Settings.MODE=pattern;Settings.LENGTH=length;Settings.MIN_LIGHT=minLight;Settings.LIGHTING=lighting;Settings.PREVIEW=preview;Settings.PLUG_LAVA=plug;Settings.TILLING=tilling;
        try{Settings.save();onClose();}catch(Exception ex){Settings.MODE=oldPattern;Settings.LENGTH=oldLength;Settings.MIN_LIGHT=oldMinLight;Settings.LIGHTING=oldLighting;Settings.PREVIEW=oldPreview;Settings.PLUG_LAVA=oldPlug;Settings.TILLING=oldTilling;error="Could not save configuration";}
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        super.render(g,mx,my,partial);g.drawCenteredString(font,title,width/2,height/2-114,0xffffff);
        if(!error.isEmpty())g.drawCenteredString(font,error,width/2,height/2+99,0xff5555);
    }
}
