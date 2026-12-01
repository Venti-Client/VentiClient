package dev.venti.modules.character;

import dev.venti.modules.character.kit.Bone;
import dev.venti.modules.character.kit.CharacterModel;
import dev.venti.modules.character.kit.Motion;
import dev.venti.modules.character.kit.PartMesh;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;

@Environment(EnvType.CLIENT)
final class CharacterMotion {
   private static final long FORGET_NANOS = 20000000000L;
   private static final Int2ObjectOpenHashMap<CharacterMotion.State> STATES = new Int2ObjectOpenHashMap();
   private static final Motion.Input INPUT = new Motion.Input();
   private static final float[] TARGET = new float[Motion.CHANNELS];
   private static long prunedAt;

   private CharacterMotion() {
   }

   static float[] update(AvatarRenderState state, CharacterModel model, PlayerModel pm, float[] pitch) {
      if (model.motionSlots == 0) {
         return null;
      } else {
         long now = System.nanoTime();
         prune(now);
         CharacterMotion.State st = (CharacterMotion.State)STATES.get(state.id);
         if (st == null || st.model != model) {
            st = new CharacterMotion.State(model);
            st.bodyRot = state.bodyRot;
            STATES.put(state.id, st);
         }

         float dt = st.nanos == 0L ? 0.0F : (float)(now - st.nanos) / 1.0E9F;
         if (st.nanos != 0L && dt < 5.0E-4F) {
            return st.angles;
         } else {
            st.nanos = now;
            float turn = Mth.wrapDegrees(state.bodyRot - st.bodyRot);
            st.bodyRot = state.bodyRot;
            if (dt > 0.0F && dt < 0.25F) {
               st.turnRate = st.turnRate + (turn / dt - st.turnRate) * Math.min(1.0F, dt * 12.0F);
            } else {
               st.turnRate = 0.0F;
            }

            st.secondary(state, dt);
            Motion.Input in = INPUT;
            in.time = state.ageInTicks / 20.0F;
            in.beat = st.beat;
            in.sprint = st.sprint;
            in.jump = st.jump;
            in.walkPos = state.walkAnimationPos;
            in.walkSpeed = state.walkAnimationSpeed;
            in.turnRate = st.turnRate;
            bone(in, Bone.HEAD, pm.head, pitch);
            bone(in, Bone.BODY, pm.body, pitch);
            bone(in, Bone.RIGHT_ARM, pm.rightArm, pitch);
            bone(in, Bone.LEFT_ARM, pm.leftArm, pitch);
            bone(in, Bone.RIGHT_LEG, pm.rightLeg, pitch);
            bone(in, Bone.LEFT_LEG, pm.leftLeg, pitch);

            for (PartMesh part : model.parts) {
               if (part.motionSlot >= 0 && part.motion != null) {
                  part.motion.target(in, part.bone, TARGET);
                  part.motion.step(st.spring, part.motionSlot * 6, TARGET, dt);
                  int o = part.motionSlot * Motion.CHANNELS;
                  System.arraycopy(st.spring, part.motionSlot * 6, st.angles, o, 3);
                  st.angles[o + 3] = TARGET[3];
               }
            }

            return st.angles;
         }
      }
   }

   private static void bone(Motion.Input in, Bone bone, ModelPart part, float[] pitch) {
      int b = bone.ordinal();
      in.pitch[b] = pitch[b];
      in.yaw[b] = -part.yRot;
      in.roll[b] = -part.zRot;
   }

   private static void prune(long now) {
      if (now - prunedAt >= 5000000000L) {
         prunedAt = now;
         STATES.values().removeIf(st -> now - st.nanos > 20000000000L);
      }
   }

   /** Writes the wearer's sprint, jump, airborne and landing envelopes (0..1, as of the last frame) to {@code out}. */
   static float[] secondary(int id, float[] out) {
      CharacterMotion.State st = (CharacterMotion.State)STATES.get(id);
      out[0] = st == null ? 0.0F : st.sprint;
      out[1] = st == null ? 0.0F : st.jump;
      out[2] = st == null ? 0.0F : st.air;
      out[3] = st == null ? 0.0F : st.land;
      return out;
   }

   static void clear() {
      STATES.clear();
   }

   @Environment(EnvType.CLIENT)
   private static final class State {
      final CharacterModel model;
      final float[] spring;
      final float[] angles;
      float bodyRot;
      float turnRate;
      long nanos;
      double x = Double.NaN;
      double y;
      double z;
      float beat;
      float sprint;
      float jump;
      float air;
      float land;
      boolean falling;

      State(CharacterModel model) {
         this.model = model;
         this.spring = new float[model.motionSlots * 6];
         this.angles = new float[model.motionSlots * Motion.CHANNELS];

         for (int i = 0; i < model.motionSlots; i++) {
            this.spring[i * 6] = Float.NaN;
            this.angles[i * Motion.CHANNELS + 3] = 1.0F;
         }
      }

      // Secondary-motion inputs: the activity clock, sprint amount and jump envelope, from the wearer's movement.
      void secondary(AvatarRenderState state, float dt) {
         boolean first = Double.isNaN(this.x);
         double dx = state.x - this.x;
         double dy = state.y - this.y;
         double dz = state.z - this.z;
         this.x = state.x;
         this.y = state.y;
         this.z = state.z;
         if (first || dt <= 0.0F || dt > 0.25F) {
            return;
         }

         float flat = (float)Math.sqrt(dx * dx + dz * dz) / dt;
         float rise = (float)dy / dt;
         if (flat > 40.0F || Math.abs(rise) > 40.0F) {
            return;
         }

         float speed = Math.min(1.0F, state.walkAnimationSpeed);
         float sprinting = state.isCrouching || state.isVisuallySwimming ? 0.0F : Mth.clamp((flat - 4.6F) / 0.8F, 0.0F, 1.0F) * speed;
         this.sprint += (sprinting - this.sprint) * Math.min(1.0F, dt * 6.0F);
         this.beat += dt * (1.0F + 1.5F * speed + 1.5F * this.sprint);
         if (this.beat > 3600.0F) {
            this.beat -= 3600.0F;
         }

         float lift = state.isFallFlying || state.isPassenger ? 0.0F : Mth.clamp((rise - 1.5F) / 4.0F, 0.0F, 1.0F);
         this.jump = lift > this.jump ? this.jump + (lift - this.jump) * Math.min(1.0F, dt * 25.0F) : Math.max(0.0F, this.jump - dt * 2.2F);
         boolean flying = state.isFallFlying || state.isPassenger || state.isVisuallySwimming || state.isInWater;
         float airborne = !flying && Math.abs(rise) > 1.2F ? 1.0F : 0.0F;
         this.air += (airborne - this.air) * Math.min(1.0F, dt * 12.0F);
         if (this.falling && rise > -0.5F && !flying) {
            this.land = 1.0F;
         }

         this.falling = rise < -2.5F;
         this.land = Math.max(0.0F, this.land - dt * 4.0F);
      }
   }
}
