package dev.venti.modules.killfx;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LightningBolt;

@Environment(EnvType.CLIENT)
final class KillBolt extends LightningBolt {
   static final int LIFE = 9;
   private final boolean flash;
   private int age;

   KillBolt(ClientLevel level, boolean flash) {
      super(KillTypes.LIGHTNING_BOLT, level);
      this.flash = flash;
   }

   @Override
   public void tick() {
      this.age++;
      if (this.age % 3 == 0) {
         this.seed = this.random.nextLong();
      }

      if (this.flash && this.age <= 3 && this.level() instanceof ClientLevel level) {
         level.setSkyFlashTime(2);
      }

      if (this.age >= LIFE) {
         LocalEntities.remove(this);
      }
   }
}
