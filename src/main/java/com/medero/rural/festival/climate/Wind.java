package com.medero.rural.festival.climate;

/** Vento em blocos por segundo. x e z dizem para onde ele sopra. */
public record Wind(double x, double z) {

    private static final String[] DIRECTIONS = {"sul", "sudoeste", "oeste", "noroeste", "norte", "nordeste", "leste", "sudeste"};

    public double strength() {
        return Math.sqrt(x * x + z * z);
    }

    public String strengthName() {
        double strength = strength();
        return strength < 0.7 ? "fraco" : strength < 1.5 ? "médio" : "forte";
    }

    /** Para onde o vento sopra. No Minecraft, +z é sul e +x é leste. */
    public String directionName() {
        double angle = Math.toDegrees(Math.atan2(-x, z));
        return DIRECTIONS[Math.floorMod((int) Math.round(angle / 45.0), 8)];
    }
}
