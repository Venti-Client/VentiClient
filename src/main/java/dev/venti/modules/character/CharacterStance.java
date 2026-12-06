package dev.venti.modules.character;

import dev.venti.modules.character.kit.Bone;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

@Environment(EnvType.CLIENT)
final class CharacterStance {
   private static final int HEAD = Bone.HEAD.ordinal();
   private static final int BODY = Bone.BODY.ordinal();
   static final float[] YAW = new float[Bone.values().length];
   static final float[] DROP = new float[Bone.values().length];
   static float squash;
   private static final float[] IN = new float[4];
   private static final float LEG = 9.5F;
   private static final Bone[] LEGS = {Bone.RIGHT_ARM, Bone.LEFT_ARM, Bone.RIGHT_LEG, Bone.LEFT_LEG};

   private CharacterStance() {
   }

   static void pose(AvatarRenderState state, PlayerModel pm, float[] pitch, float[] joint) {
      CharacterMotion.secondary(state.id, IN);
      float sprint = IN[0];
      float air = IN[2];
      float land = IN[3];
      float fade = state.isFallFlying || state.isAutoSpinAttack ? 0.0F : 1.0F - state.swimAmount;
      float speed = state.speedValue > 0.0F ? Math.min(1.0F, state.walkAnimationSpeed / state.speedValue) : 0.0F;
      float crouch = state.isCrouching && !state.isPassenger ? 1.0F : 0.0F;
      float phase = state.walkAnimationPos * 0.6662F;
      float stride = (0.55F + 0.35F * sprint) * (1.0F - 0.35F * crouch) * speed * fade;
      float drop = (2.2F * crouch + 1.3F * land * (1.0F - air)) * fade;
      float bend = (float)Math.acos(Mth.clamp(1.0F - drop / LEG, 0.0F, 1.0F));
      squash = land * (1.0F - air) * fade;
      float swipe = CharacterJoints.swipe(state, HumanoidArm.RIGHT);
      float swipeLeft = CharacterJoints.swipe(state, HumanoidArm.LEFT);
      pitch[HEAD] = Mth.clamp(pm.head.xRot, -0.75F, 0.6F);
      YAW[HEAD] = Mth.clamp(pm.head.yRot, -1.1F, 1.1F);
      pitch[BODY] = 0.0F;
      YAW[BODY] = 0.0F;
      float bob = 0.18F * Mth.sin(state.ageInTicks / 20.0F * (float) (Math.PI * 2) * 0.35F) * (1.0F - speed) * (1.0F - crouch);
      DROP[BODY] = drop + bob;
      DROP[HEAD] = drop + bob + 0.9F * crouch;
      joint[HEAD] = 0.0F;
      joint[BODY] = 0.0F;

      for (Bone bone : LEGS) {
         int b = bone.ordinal();
         boolean front = bone.arm();
         float off = bone == Bone.RIGHT_ARM || bone == Bone.LEFT_LEG ? (float) Math.PI : 0.0F;
         float swing = Mth.cos(phase + off) * stride;
         float flex = speed * fade * (0.15F + 0.9F * Math.max(0.0F, Mth.sin(phase + off))) * (1.0F + 0.25F * sprint);
         float p;
         float k;
         if (front) {
            p = swing + bend - 0.3F * air;
            k = flex - 2.0F * bend + 1.2F * air;
            float s = bone == Bone.RIGHT_ARM ? swipe : swipeLeft;
            p -= 1.5F * s;
            k -= 0.6F * s;
         } else {
            p = swing + bend - 0.5F * air;
            k = flex - 2.0F * bend + 1.0F * air;
         }

         pitch[b] = p;
         joint[b] = Mth.clamp(k, -1.7F, 1.7F);
         YAW[b] = 0.0F;
         DROP[b] = drop;
      }
   }
}
