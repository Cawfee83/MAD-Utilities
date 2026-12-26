package com.cawfee83.myadvantage;
import java.nio.file.*;
import java.util.Properties;
import net.neoforged.fml.loading.FMLPaths;
final class Settings {
    static int LENGTH=32, MIN_LIGHT=7;
    static DigMode MODE=DigMode.LONG;
    static int MAX_BLOCKS=64;
    static int cap(int value){return Math.clamp(value,1,128);}
    static boolean LIGHTING=true, PREVIEW=true, PLUG_LAVA=true, TILLING=true;
    static void save(){
        Properties p=new Properties();
        p.setProperty("pattern",MODE.name());
        p.setProperty("maxBlocks",Integer.toString(MAX_BLOCKS));
        p.setProperty("tunnelLength",Integer.toString(LENGTH));
        p.setProperty("minimumTunnelLight",Integer.toString(MIN_LIGHT));
        p.setProperty("automaticLighting",Boolean.toString(LIGHTING));
        p.setProperty("excavationPreview",Boolean.toString(PREVIEW));
        p.setProperty("automaticLavaPlugging",Boolean.toString(PLUG_LAVA));
        p.setProperty("areaTilling",Boolean.toString(TILLING));
        try(var out=Files.newOutputStream(FMLPaths.CONFIGDIR.get().resolve("myadvantage.properties"))){p.store(out,"MyAdvantage settings");}
        catch(Exception e){throw new IllegalStateException("Could not save MyAdvantage settings",e);}
    }
    static void load(){
        Path path=FMLPaths.CONFIGDIR.get().resolve("myadvantage.properties");
        Properties props=new Properties();
        try {
            if(Files.exists(path)){try(var in=Files.newInputStream(path)){props.load(in);}}
            MODE=Boolean.parseBoolean(props.getProperty("stopAtOpening"))?DigMode.OPENING:DigMode.LONG;
            String pattern=props.getProperty("pattern",MODE.name());
            try{MODE="VEIN".equals(pattern)?DigMode.SHAPELESS:DigMode.valueOf(pattern);}
            catch(IllegalArgumentException ignored){}
            try{MAX_BLOCKS=cap(Integer.parseInt(props.getProperty("maxBlocks","64").trim()));}
            catch(NumberFormatException ignored){MAX_BLOCKS=64;}
            LENGTH=Math.max(1,Math.min(64,Integer.parseInt(props.getProperty("tunnelLength","32"))));
            MIN_LIGHT=Math.max(1,Math.min(13,Integer.parseInt(props.getProperty("minimumTunnelLight","7"))));
            LIGHTING=Boolean.parseBoolean(props.getProperty("automaticLighting","true"));
            PREVIEW=Boolean.parseBoolean(props.getProperty("excavationPreview","true"));
            TILLING=Boolean.parseBoolean(props.getProperty("areaTilling","true"));
            PLUG_LAVA=Boolean.parseBoolean(props.getProperty("automaticLavaPlugging","true"));
            if(!props.containsKey("maxBlocks")||"VEIN".equals(pattern))save();
        } catch(Exception e){com.mojang.logging.LogUtils.getLogger().warn("MyAdvantage settings load failed; using defaults",e);}
    }
}
