package dev.venti.modules.killfx;

import dev.venti.modules.hitfx.HitFxSound;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A saddled pig that only exists in the client world. It ignores vanilla AI and physics: it drifts up into the
 * sky, spinning faster and paddling its legs, then pops in a puff of smoke. It can't be targeted or pushed, so the
 * game never tries to attack it or tell the server about it.
 */
@Environment(EnvType.CLIENT)
final class KillPig extends Pig {
   private final int life;
   private final float height;
   private double baseX;
   private double baseY;
   private double baseZ;
   private int age;

   KillPig(ClientLevel level, int life, float scale) {
      super(KillTypes.PIG, level);
      this.life = life;
      this.height = 9.0F * scale;
      this.setNoGravity(true);
      this.noPhysics = true;
      this.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
      AttributeInstance size = this.getAttribute(Attributes.SCALE);
      if (size != null) {
         size.setBaseValue(scale);
      }

      float yaw = ThreadLocalRandom.current().nextFloat() * 360.0F;
      this.setYRot(yaw);
      this.yBodyRot = yaw;
      this.yBodyRotO = yaw;
      this.yHeadRot = yaw;
      this.yHeadRotO = yaw;
   }

   /** Call once after spawning: the animation starts from here. */
   void start() {
      this.baseX = this.getX();
      this.baseY = this.getY();
      this.baseZ = this.getZ();
      ClientLevel level = (ClientLevel)this.level();
      for (int i = 0; i < 12; i++) {
         level.addParticle(ParticleTypes.POOF, this.baseX + gauss(0.4), this.baseY + 0.4 + gauss(0.3), this.baseZ + gauss(0.4), 0.0, 0.02, 0.0);
      }
   }

   @Override
   public void tick() {
      this.age++;
      this.yBodyRotO = this.yBodyRot;
      this.yHeadRotO = this.yHeadRot;
      float t = Math.min(1.0F, (float)this.age / this.life);
      // Slow lift-off, then faster and faster into the sky.
      double rise = this.height * (0.12F * t + 0.88F * t * t);
      double sway = 0.18 * t;
      float spin = 8.0F + 46.0F * t;
      float yaw = this.yBodyRot + spin;
      this.yBodyRot = yaw;
      this.yHeadRot = yaw;
      this.setYRot(yaw);
      this.setPos(this.baseX + Math.sin(this.age * 0.35) * sway, this.baseY + rise, this.baseZ + Math.cos(this.age * 0.35) * sway);
      this.walkAnimation.update(1.0F, 0.4F, 1.0F);
      ClientLevel level = (ClientLevel)this.level();
      if (this.age % 3 == 0) {
         level.addParticle(ParticleTypes.CLOUD, this.getX() + gauss(0.2), this.getY() - 0.1, this.getZ() + gauss(0.2), 0.0, -0.04, 0.0);
      }

      if (this.age >= this.life) {
         this.pop(level);
         LocalEntities.remove(this);
      }
   }

   private void pop(ClientLevel level) {
      double x = this.getX();
      double y = this.getY() + this.getBbHeight() * 0.5;
      double z = this.getZ();
      for (int i = 0; i < 24; i++) {
         level.addParticle(ParticleTypes.POOF, x + gauss(0.5), y + gauss(0.4), z + gauss(0.5), gauss(0.08), gauss(0.08), gauss(0.08));
      }

      for (int i = 0; i < 6; i++) {
         level.addParticle(ParticleTypes.LARGE_SMOKE, x + gauss(0.4), y + gauss(0.3), z + gauss(0.4), 0.0, 0.03, 0.0);
      }

      level.playLocalSound(x, y, z, HitFxSound.POP.random(), SoundSource.NEUTRAL, 2.0F, 0.9F, false);
   }

   private static double gauss(double spread) {
      return ThreadLocalRandom.current().nextGaussian() * spread;
   }

   @Override
   public boolean isPickable() {
      return false;
   }

   @Override
   public boolean isPushable() {
      return false;
   }

   @Override
   public boolean isAttackable() {
      return false;
   }

   @Override
   public boolean shouldShowName() {
      return false;
   }
}
