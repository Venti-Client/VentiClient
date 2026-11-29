package dev.venti.mixin.hitfx;

import com.mojang.blaze3d.audio.SoundBuffer;
import dev.venti.modules.hitfx.CustomHitSound;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hit FX's custom sound file: serves the decoded file for its made-up path instead of reading a resource.
 * The buffer goes into the library's own cache, so the sound engine frees it on reload like any other.
 */
@Mixin(SoundBufferLibrary.class)
public abstract class SoundBufferLibraryMixin {
   @Shadow
   @Final
   private Map<Identifier, CompletableFuture<SoundBuffer>> cache;

   @Inject(method = "getCompleteBuffer", at = @At("HEAD"), cancellable = true)
   private void venti$customHitSound(Identifier path, CallbackInfoReturnable<CompletableFuture<SoundBuffer>> cir) {
      if (CustomHitSound.isOurs(path)) {
         CompletableFuture<SoundBuffer> cached = this.cache.get(path);
         if (cached == null) {
            SoundBuffer buffer = CustomHitSound.buffer(path);
            if (buffer == null) {
               cir.setReturnValue(CompletableFuture.failedFuture(new IllegalStateException("Hit FX custom sound is not loaded")));
               return;
            }

            cached = CompletableFuture.completedFuture(buffer);
            this.cache.put(path, cached);
         }

         cir.setReturnValue(cached);
      }
   }
}
