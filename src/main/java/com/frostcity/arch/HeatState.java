package com.frostcity.arch;

/** Сколько тепла даёт город сейчас (клиент узнаёт из сводки): паропроводы парят или покрываются инеем. */
public final class HeatState {
    private HeatState() {}

    public static volatile float ratio = 1F;
    public static volatile boolean broken;
}
