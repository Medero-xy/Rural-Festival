package com.medero.rural.festival.client.sky;

/** O que cai da nuvem em cada lugar, com a cor e a força da cortina vista de longe. */
public enum Precipitation {
    NONE(0, 0, 0, 0),
    RAIN(0.36f, 0.43f, 0.55f, 0.42f),
    SNOW(0.86f, 0.89f, 0.93f, 0.34f);

    final float red, green, blue, alpha;

    Precipitation(float red, float green, float blue, float alpha) {
        this.red = red;
        this.green = green;
        this.blue = blue;
        this.alpha = alpha;
    }
}
