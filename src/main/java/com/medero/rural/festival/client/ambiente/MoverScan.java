package com.medero.rural.festival.client.ambiente;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.List;

/** Procura no mundo quem está perto e põe no {@link Movers}. */
public final class MoverScan {

    private static final double RANGE = 40, HEIGHT = 16;

    private MoverScan() {
    }

    /** mobs = falso: só jogadores e barcos. */
    public static void scan(ClientLevel level, Entity player, boolean mobs) {
        Movers.begin();
        double px = player.getX(), py = player.getY(), pz = player.getZ();
        AABB box = new AABB(px - RANGE, py - HEIGHT, pz - RANGE, px + RANGE, py + HEIGHT, pz + RANGE);
        List<Entity> found = level.getEntities((Entity) null, box, e -> wanted(e, player, mobs));
        if (found.size() > Movers.MAX) {
            // Muita gente: fica com os mais perto do jogador
            found.sort(Comparator.comparingDouble(e -> e.distanceToSqr(px, py, pz)));
        }
        for (Entity e : found) {
            if (Movers.add(e.getId(), e.getX(), e.getY(), e.getZ(), (float) (e.getX() - e.xo), (float) (e.getZ() - e.zo),
                    e.getBbWidth(), e.getBbHeight(), e.onGround(), e.isInWater(), e.isSprinting(), e.fallDistance,
                    printFor(e), e instanceof AbstractBoat) < 0) {
                break;
            }
        }
        Movers.finish();
    }

    private static boolean wanted(Entity e, Entity player, boolean mobs) {
        if (!e.isAlive() || e.isSpectator() || e.isPassenger()) {
            return false;
        }
        if (e == player || e instanceof Player || e instanceof AbstractBoat) {
            return true;
        }
        return mobs && e instanceof LivingEntity && !(e instanceof ArmorStand) && !(e instanceof Mannequin);
    }

    // Galinha e papagaio: pezinho de ave. Os outros bichos e gente: a pegada redonda. Barco não marca.
    static byte printFor(Entity e) {
        EntityType<?> type = e.getType();
        if (type == EntityTypes.CHICKEN || type == EntityTypes.PARROT) {
            return Movers.BIRD;
        }
        return e instanceof LivingEntity ? Movers.PRINT : Movers.NO_PRINT;
    }
}
