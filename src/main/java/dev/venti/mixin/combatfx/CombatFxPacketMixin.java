package dev.venti.mixin.combatfx;

import dev.venti.modules.combatfx.CombatHits;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class CombatFxPacketMixin {
   @Inject(method = "handleDamageEvent", at = @At("TAIL"))
   private void venti$combatDamage(ClientboundDamageEventPacket packet, CallbackInfo ci) {
      CombatHits.onDamage(packet);
   }

   @Inject(method = "handleAnimate", at = @At("TAIL"))
   private void venti$combatAnimate(ClientboundAnimatePacket packet, CallbackInfo ci) {
      CombatHits.onAnimate(packet);
   }
}
