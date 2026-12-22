package com.medero.rural.festival.mixin.client;

import com.medero.rural.festival.client.sky.WeatherEffects;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Desliga as folhas que caem do Minecraft nas árvores em que o mod solta as do pacote do Medero.
 * As classes vão pelo nome e o mixin fica num arquivo opcional: se algo mudar de nome numa versão
 * nova, o mod compila e o jogo abre igual, só que caem as duas folhas.
 */
@Mixin(targets = {
        "net.minecraft.world.level.block.TintedParticleLeavesBlock",
        "net.minecraft.world.level.block.UntintedParticleLeavesBlock"
})
public abstract class FallingLeavesMixin {

    @Inject(method = "spawnFallingLeavesParticle", at = @At("HEAD"), cancellable = true, require = 0)
    private void ruralfestival$useModLeaves(CallbackInfo ci) {
        if (WeatherEffects.replacesFallingLeaves((Block) (Object) this)) {
            ci.cancel();
        }
    }
}
