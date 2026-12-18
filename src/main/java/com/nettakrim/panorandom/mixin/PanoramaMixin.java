package com.nettakrim.panorandom.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.nettakrim.panorandom.PanorandomClient;
import net.minecraft.client.renderer.Panorama;
import net.minecraft.resources.Identifier;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Panorama.class)
public class PanoramaMixin {
    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/Panorama;PANORAMA_OVERLAY:Lnet/minecraft/resources/Identifier;", opcode = Opcodes.GETSTATIC))
    private Identifier replaceOverlay(Identifier original) {
        return PanorandomClient.activeOverlay == null ? original : PanorandomClient.activeOverlay;
    }
}
