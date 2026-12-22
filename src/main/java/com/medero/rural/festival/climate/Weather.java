package com.medero.rural.festival.climate;

public enum Weather {
    CLEAR,
    CLOUDY,
    RAIN,
    STORM;

    /** Está caindo água ou neve? */
    public boolean isWet() {
        return this == RAIN || this == STORM;
    }
}
