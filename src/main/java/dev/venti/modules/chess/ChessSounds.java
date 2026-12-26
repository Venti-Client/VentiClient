package dev.venti.modules.chess;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

final class ChessSounds {
   enum Kind {
      MOVE,
      CAPTURE,
      CHECK,
      CASTLE,
      PROMOTE,
      PREMOVE,
      ILLEGAL,
      START,
      END
   }

   private ChessSounds() {
   }

   static void play(Kind kind) {
      ChessModule module = ChessModule.get();
      if (module == null || !module.sounds()) {
         return;
      }

      float v = module.volume();
      if (v <= 0.0F) {
         return;
      }

      switch (kind) {
         case MOVE -> {
            one(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.9F, v * 0.9F);
            one(SoundEvents.NOTE_BLOCK_HAT.value(), 1.4F, v * 0.35F);
         }
         case CAPTURE -> {
            one(SoundEvents.NOTE_BLOCK_SNARE.value(), 1.15F, v);
            one(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.4F, v * 0.8F);
         }
         case CHECK -> {
            one(SoundEvents.NOTE_BLOCK_BELL.value(), 1.25F, v * 0.8F);
            one(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.8F, v * 0.7F);
         }
         case CASTLE -> {
            one(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.7F, v * 0.9F);
            one(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 2.0F, v * 0.7F);
            one(SoundEvents.NOTE_BLOCK_HAT.value(), 1.1F, v * 0.4F);
         }
         case PROMOTE -> {
            one(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.3F, v * 0.8F);
            one(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.8F, v * 0.6F);
         }
         case PREMOVE -> one(SoundEvents.NOTE_BLOCK_HAT.value(), 1.8F, v * 0.4F);
         case ILLEGAL -> one(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6F, v * 0.6F);
         case START -> {
            one(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, v * 0.5F);
            one(SoundEvents.NOTE_BLOCK_PLING.value(), 1.5F, v * 0.4F);
         }
         case END -> {
            one(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.8F, v * 0.7F);
            one(SoundEvents.NOTE_BLOCK_PLING.value(), 0.6F, v * 0.6F);
            one(SoundEvents.NOTE_BLOCK_BELL.value(), 0.5F, v * 0.5F);
         }
      }
   }

   private static void one(SoundEvent event, float pitch, float volume) {
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, Math.min(1.0F, volume)));
   }
}
