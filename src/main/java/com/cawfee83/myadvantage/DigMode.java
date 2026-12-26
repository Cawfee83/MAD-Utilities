package com.cawfee83.myadvantage;

enum DigMode {
    LONG("Long Distance Tunnel",0x55EE88),
    OPENING("Tunnel to Opening",0x58E9EF),
    BORE("Small Tunnel (1x1)",0x8BDFBF),
    VEIN("Vein Mine",0xCB97FF),
    SHAPELESS("Shapeless",0xFFAA55),
    SMALL("Small Square (3x3)",0xFFEA68),
    LARGE("Large Square (5x5)",0x79B2FF),
    DOWN("Staircase Down",0xFF8DBB),
    UP("Staircase Up",0xFFB6EA);

    final String label;
    final int color;
    DigMode(String label,int color){this.label=label;this.color=color;}
    boolean walkableTunnel(){return this==LONG||this==OPENING;}
    DigMode offset(int delta){
        var modes=values();
        return modes[Math.floorMod(ordinal()+delta,modes.length)];
    }
}
