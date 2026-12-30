package com.wooddiamond.factory.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** Движение и форма фуры в локальных координатах завода. Едет перед складом. */
public final class Truck {
    public static final int START_X = 44, STOP_X = 28, STEP = 4, WAIT = 60;
    public static final int DRIVE = (START_X - STOP_X) * STEP;
    public static final int TOTAL = DRIVE * 2 + WAIT;
    public static final int UNLOAD_TICK = DRIVE + WAIT / 2;
    public static final int PLANKS_PER_LOAD = 192, STICKS_PER_LOAD = 128, MAX_LOADS = 5;

    /** Положение кабины: подъезжает, стоит, сдаёт назад. */
    public static int headX(int tick) {
        if (tick < DRIVE) return START_X - tick / STEP;
        if (tick < DRIVE + WAIT) return STOP_X;
        return STOP_X + (tick - DRIVE - WAIT) / STEP;
    }

    public static Map<Blueprint.Pos, String> cells(int headX) {
        Map<Blueprint.Pos, String> cells = new LinkedHashMap<>();
        for (int dx = 0; dx < 6; dx++) {
            boolean cab = dx < 2;
            boolean wheel = dx == 0 || dx == 3 || dx == 5;
            for (int z = -6; z <= -4; z++) {
                cells.put(new Blueprint.Pos(headX + dx, 1, z),
                        wheel && z != -5 ? "minecraft:black_concrete" : "minecraft:gray_concrete");
                cells.put(new Blueprint.Pos(headX + dx, 2, z), cab ? "minecraft:blue_concrete" : "minecraft:white_concrete");
                cells.put(new Blueprint.Pos(headX + dx, 3, z),
                        cab ? (dx == 0 ? "minecraft:glass" : "minecraft:blue_concrete") : "minecraft:white_concrete");
            }
        }
        return cells;
    }

    private Truck() {}
}
