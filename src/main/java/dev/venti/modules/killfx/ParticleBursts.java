package dev.venti.modules.killfx;

import dev.venti.modules.world.WorldAccent;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.level.block.Blocks;

/** The particle-only kill effects. Each one runs for a few ticks; everything is spawned in the client world only. */
@Environment(EnvType.CLIENT)
final class ParticleBursts {
   private ParticleBursts() {
   }

   /** One running effect; {@link #tick} returns false when it's finished. */
   abstract static class Burst {
      final double x;
      final double y;
      final double z;
      final float scale;
      final float height;
      int age;

      Burst(double x, double y, double z, float scale, float height) {
         this.x = x;
         this.y = y;
         this.z = z;
         this.scale = scale;
         this.height = height;
      }

      final boolean tick(ClientLevel level) {
         boolean more = this.step(level, this.age);
         this.age++;
         return more;
      }

      abstract boolean step(ClientLevel level, int age);
   }

   private static double gauss(double spread) {
      return ThreadLocalRandom.current().nextGaussian() * spread;
   }

   private static float random() {
      return ThreadLocalRandom.current().nextFloat();
   }

   /** Soul fire and sculk souls spiral up out of the body. */
   static final class SoulBurst extends Burst {
      private static final int LENGTH = 32;

      SoulBurst(double x, double y, double z, float scale, float height) {
         super(x, y, z, scale, height);
      }

      @Override
      boolean step(ClientLevel level, int age) {
         if (age == 0) {
            level.playLocalSound(this.x, this.y, this.z, SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 2.0F, 0.7F, false);
            int ring = Math.round(18 * this.scale);
            for (int i = 0; i < ring; i++) {
               float angle = (float)(Math.PI * 2 * i / ring);
               level.addParticle(ParticleTypes.SCULK_SOUL, this.x, this.y + 0.3, this.z, Mth.cos(angle) * 0.14 * this.scale, 0.02, Mth.sin(angle) * 0.14 * this.scale);
            }
         }

         float t = (float)age / LENGTH;
         float radius = 0.85F * this.scale * (1.0F - 0.6F * t);
         double py = this.y + t * (this.height + 1.6F * this.scale);
         for (int arm = 0; arm < 3; arm++) {
            float angle = age * 0.42F + arm * (float)(Math.PI * 2 / 3);
            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, this.x + Mth.cos(angle) * radius, py, this.z + Mth.sin(angle) * radius, 0.0, 0.012, 0.0);
         }

         if (age % 3 == 0) {
            level.addParticle(ParticleTypes.SCULK_SOUL, this.x + gauss(0.25), this.y + this.height * 0.5, this.z + gauss(0.25), 0.0, 0.07, 0.0);
         }

         return age < LENGTH;
      }
   }

   /** A small rocket climbs out of the body and bursts in the Venti accent colour. */
   static final class Firework extends Burst {
      private static final int CLIMB = 10;

      Firework(double x, double y, double z, float scale, float height) {
         super(x, y, z, scale, height);
      }

      @Override
      boolean step(ClientLevel level, int age) {
         double top = this.y + this.height + 2.5 * this.scale;
         if (age == 0) {
            level.playLocalSound(this.x, this.y, this.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.AMBIENT, 2.0F, 1.0F, false);
         }

         if (age < CLIMB) {
            double from = this.y + this.height * 0.5 + (top - this.y - this.height * 0.5) * age / CLIMB;
            double to = this.y + this.height * 0.5 + (top - this.y - this.height * 0.5) * (age + 1) / CLIMB;
            for (int i = 0; i < 3; i++) {
               double py = from + (to - from) * i / 3.0;
               level.addParticle(ParticleTypes.FIREWORK, this.x + gauss(0.03), py, this.z + gauss(0.03), gauss(0.02), -0.06, gauss(0.02));
            }

            return true;
         }

         int accent = WorldAccent.argb() & 0xFFFFFF;
         int light = mix(accent, 0xFFFFFF, 0.45F);
         FireworkExplosion burst = new FireworkExplosion(
            this.scale >= 1.5F ? FireworkExplosion.Shape.LARGE_BALL : FireworkExplosion.Shape.SMALL_BALL,
            IntList.of(accent, light),
            IntList.of(0xFFFFFF),
            true,
            true
         );
         FireworkExplosion star = new FireworkExplosion(FireworkExplosion.Shape.STAR, IntList.of(light), IntList.of(accent), false, true);
         //? if >=26.3 {
         /*level.createFireworks(this.x, top, this.z, 0.0, 0.0, 0.0, List.of(burst, star), true);
         *///?} else {
         level.createFireworks(this.x, top, this.z, 0.0, 0.0, 0.0, List.of(burst, star));
         //?}
         return false;
      }

      private static int mix(int a, int b, float t) {
         int r = (int)((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
         int g = (int)((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
         int bl = (int)((a & 255) + ((b & 255) - (a & 255)) * t);
         return r << 16 | g << 8 | bl;
      }
   }

   /** A burst of crimson dust and crumbling redstone where the body was. */
   static final class Crimson extends Burst {
      private static final int LENGTH = 14;
      private static final int[] SHADES = {0xB0101E, 0x8A0A14, 0xD42A2A, 0x5E060C};

      Crimson(double x, double y, double z, float scale, float height) {
         super(x, y, z, scale, height);
      }

      @Override
      boolean step(ClientLevel level, int age) {
         double cy = this.y + this.height * 0.55;
         if (age == 0) {
            level.playLocalSound(this.x, cy, this.z, SoundEvents.HONEY_BLOCK_BREAK, SoundSource.PLAYERS, 1.2F, 0.6F, false);
            int amount = Math.round(48 * this.scale);
            for (int i = 0; i < amount; i++) {
               double dx = gauss(1.0);
               double dy = gauss(1.0) * 0.6 + 0.4;
               double dz = gauss(1.0);
               double len = Math.max(0.001, Math.sqrt(dx * dx + dy * dy + dz * dz));
               double speed = (0.6 + random() * 0.9) * this.scale;
               DustParticleOptions dust = new DustParticleOptions(SHADES[i % SHADES.length], 1.2F + random() * 1.0F);
               level.addParticle(dust, this.x + gauss(0.2), cy + gauss(0.3), this.z + gauss(0.2), dx / len * speed, dy / len * speed, dz / len * speed);
            }

            BlockPos pos = BlockPos.containing(this.x, cy, this.z);
            level.addDestroyBlockEffect(pos, Blocks.REDSTONE_BLOCK.defaultBlockState());
         }

         if (age % 2 == 0) {
            DustParticleOptions drop = new DustParticleOptions(SHADES[age / 2 % SHADES.length], 0.9F);
            for (int i = 0; i < 3; i++) {
               level.addParticle(drop, this.x + gauss(0.35 * this.scale), cy + gauss(0.3), this.z + gauss(0.35 * this.scale), 0.0, -0.3, 0.0);
            }
         }

         return age < LENGTH;
      }
   }

   /** A pop of colourful confetti that flutters down. */
   static final class Confetti extends Burst {
      private static final int LENGTH = 6;

      Confetti(double x, double y, double z, float scale, float height) {
         super(x, y, z, scale, height);
      }

      @Override
      boolean step(ClientLevel level, int age) {
         double cy = this.y + this.height + 0.8 * this.scale;
         if (age == 0) {
            level.playLocalSound(this.x, cy, this.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.AMBIENT, 1.5F, 1.35F, false);
            level.playLocalSound(this.x, cy, this.z, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.AMBIENT, 1.0F, 1.2F, false);
            for (int i = 0; i < 24; i++) {
               level.addParticle(ParticleTypes.FIREWORK, this.x, cy, this.z, gauss(0.18 * this.scale), Math.abs(gauss(0.15)) + 0.05, gauss(0.18 * this.scale));
            }
         }

         if (age % 2 == 0) {
            int amount = Math.round((age == 0 ? 60 : 22) * this.scale);
            for (int i = 0; i < amount; i++) {
               int rgb = Mth.hsvToRgb(random(), 0.75F + random() * 0.25F, 1.0F);
               ColorParticleOption piece = ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0xFF000000 | rgb);
               double radius = 1.5 * this.scale * Math.cbrt(random());
               double theta = random() * Math.PI * 2;
               double phi = Math.acos(2 * random() - 1);
               level.addParticle(
                  piece,
                  this.x + radius * Math.sin(phi) * Math.cos(theta),
                  cy + radius * Math.cos(phi) * 0.6,
                  this.z + radius * Math.sin(phi) * Math.sin(theta),
                  0.0,
                  0.0,
                  0.0
               );
            }
         }

         return age < LENGTH;
      }
   }
}
