package dev.venti.modules.character.kit;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class Motion {
   private static final float DEG = (float) (Math.PI / 180.0);
   private static final float TAU = (float) (Math.PI * 2);
   private static final float STRIDE = 0.6662F;
   float restPitch;
   float restYaw;
   float restRoll;
   float idlePitch;
   float idleYaw;
   float idleRoll;
   float idleRate = 0.4F;
   float idlePhase;
   float walkPitch;
   float walkYaw;
   float walkRoll;
   float walkRate = 1.0F;
   float walkPhase;
   float drag;
   float hang;
   float turnRoll;
   float turnYaw;
   Bone follow;
   float followAmount;
   float followLimit;
   float stiffness;
   float damping;
   float bend;
   float limit = 80.0F;
   float wagPitch;
   float wagYaw;
   float wagRoll;
   float wagRate;
   float wagPhase;
   float twitchPitch;
   float twitchYaw;
   float twitchRoll;
   float twitchEvery;
   float twitchLength;
   float twitchSeed;
   float jumpPitch;
   float jumpYaw;
   float jumpRoll;
   float scaleRest = 1.0F;
   float scaleTwitch;
   float scaleJump;
   float scaleIdle;
   float scaleStep;
   float scaleSprint;
   float flapPitch;
   float flapRoll;
   float flapRate;
   float scaleX = 1.0F;
   float scaleY = 1.0F;
   float scaleZ = 1.0F;
   /** Values per motion slot written by {@link #target}: pitch, yaw, roll (radians) and the {@link #scale} factor. */
   public static final int CHANNELS = 4;

   public static Motion none() {
      return new Motion();
   }

   public static Motion hair() {
      return new Motion().idle(2.5F, 0.0F, 2.0F, 0.35F).walk(4.0F, 0.0F, 3.0F, 2.0F).drag(16.0F).hang(0.75F).turn(12.0F, 0.0F).spring(55.0F, 7.0F).bend(1.3F);
   }

   public static Motion tail() {
      return new Motion().idle(2.0F, 10.0F, 0.0F, 0.45F).walk(3.0F, 9.0F, 0.0F, 1.0F).drag(8.0F).hang(0.25F).turn(0.0F, 18.0F).spring(35.0F, 5.0F).bend(1.2F);
   }

   public static Motion skirt(Bone leg) {
      return new Motion().follow(leg, 0.45F).drag(4.0F).spring(90.0F, 12.0F).bend(1.0F);
   }

   public static Motion cloth() {
      return new Motion().idle(1.5F, 0.0F, 1.5F, 0.3F).walk(5.0F, 0.0F, 2.0F, 2.0F).drag(10.0F).hang(0.6F).turn(8.0F, 0.0F).spring(45.0F, 6.0F).bend(1.4F);
   }

   public Motion rest(float pitch, float yaw, float roll) {
      this.restPitch = pitch;
      this.restYaw = yaw;
      this.restRoll = roll;
      return this;
   }

   public Motion idle(float pitch, float yaw, float roll, float cyclesPerSecond) {
      this.idlePitch = pitch;
      this.idleYaw = yaw;
      this.idleRoll = roll;
      this.idleRate = cyclesPerSecond;
      return this;
   }

   public Motion idlePhase(float degrees) {
      this.idlePhase = degrees * (float) (Math.PI / 180.0);
      return this;
   }

   public Motion walk(float pitch, float yaw, float roll, float cyclesPerStride) {
      this.walkPitch = pitch;
      this.walkYaw = yaw;
      this.walkRoll = roll;
      this.walkRate = cyclesPerStride;
      return this;
   }

   public Motion walkPhase(float degrees) {
      this.walkPhase = degrees * (float) (Math.PI / 180.0);
      return this;
   }

   public Motion drag(float pitchAtFullSpeed) {
      this.drag = pitchAtFullSpeed;
      return this;
   }

   public Motion hang(float amount) {
      this.hang = amount;
      return this;
   }

   public Motion turn(float roll, float yaw) {
      this.turnRoll = roll;
      this.turnYaw = yaw;
      return this;
   }

   public Motion follow(Bone bone, float amount) {
      return this.follow(bone, amount, 0.0F);
   }

   public Motion follow(Bone bone, float amount, float limitDegrees) {
      this.follow = bone;
      this.followAmount = amount;
      this.followLimit = Math.max(0.0F, limitDegrees);
      return this;
   }

   public Motion spring(float stiffness, float damping) {
      this.stiffness = Math.max(0.0F, stiffness);
      this.damping = Math.max(0.0F, damping);
      return this;
   }

   public Motion bend(float power) {
      this.bend = Math.max(0.0F, power);
      return this;
   }

   public Motion limit(float degrees) {
      this.limit = Math.abs(degrees);
      return this;
   }

   // Secondary motion. These layer on top of the rest/idle/walk terms above and are driven by the extra inputs in
   // Motion.Input: the activity clock (beat), sprinting and the jump envelope. All angles are in degrees.

   /**
    * A continuous swish (tail wag) on the activity clock: about {@code cyclesPerBeat} cycles a second when standing,
    * roughly 2.5x that while walking and 4x while sprinting, without phase jumps when the pace changes.
    */
   public Motion wag(float pitch, float yaw, float roll, float cyclesPerBeat) {
      this.wagPitch = pitch;
      this.wagYaw = yaw;
      this.wagRoll = roll;
      this.wagRate = cyclesPerBeat;
      return this;
   }

   public Motion wagPhase(float degrees) {
      this.wagPhase = degrees * (float) (Math.PI / 180.0);
      return this;
   }

   /**
    * An occasional short flick (ear twitch, blink): roughly once every {@code everySeconds} seconds, at a pseudo-random
    * moment within each window, the part swings to the given angles and back over {@code lengthSeconds}. Parts with a
    * different {@code seed} twitch at different moments.
    */
   public Motion twitch(float pitch, float yaw, float roll, float everySeconds, float lengthSeconds, int seed) {
      this.twitchPitch = pitch;
      this.twitchYaw = yaw;
      this.twitchRoll = roll;
      this.twitchEvery = Math.max(0.5F, everySeconds);
      this.twitchLength = Math.max(0.02F, Math.min(this.twitchEvery * 0.5F, lengthSeconds));
      this.twitchSeed = seed;
      return this;
   }

   /** Angles added while the wearer is jumping (scaled by the 0..1 jump envelope). */
   public Motion jump(float pitch, float yaw, float roll) {
      this.jumpPitch = pitch;
      this.jumpYaw = yaw;
      this.jumpRoll = roll;
      return this;
   }

   /**
    * Scales a rigid part (one without {@link #bend}) about its pivot: {@code rest} normally, plus {@code onTwitch} at the
    * peak of a {@link #twitch} and {@code onJump} at the peak of a jump. A rest of 0 hides the part until it is needed
    * (a blinking eyelid, a jetpack puff). The axes say which local axes scale (1) or stay (0).
    */
   public Motion scale(float rest, float onTwitch, float onJump) {
      this.scaleRest = rest;
      this.scaleTwitch = onTwitch;
      this.scaleJump = onJump;
      return this;
   }

   /** Adds a gentle idle pulse to the scale, on the {@link #idle} clock: a breathing belly or an idle bounce. */
   public Motion breathe(float amount) {
      this.scaleIdle = amount;
      return this;
   }

   /**
    * Adds a pulse to the scale on every step while walking (twice per stride, peaking where {@link #walk} with the same
    * walkPhase peaks either way): a squash on each drum tap, a bob on each long stride.
    */
   public Motion step(float amount) {
      this.scaleStep = amount;
      return this;
   }

   /** Adds to the scale while sprinting (eased in and out with the sprint amount): a puffed-up body. */
   public Motion sprint(float amount) {
      this.scaleSprint = amount;
      return this;
   }

   /** Flaps back and forth at {@code cyclesPerSecond} while airborne after a jump (scaled by the jump envelope). */
   public Motion flap(float pitch, float roll, float cyclesPerSecond) {
      this.flapPitch = pitch;
      this.flapRoll = roll;
      this.flapRate = cyclesPerSecond;
      return this;
   }

   public Motion scaleAxes(float x, float y, float z) {
      this.scaleX = x;
      this.scaleY = y;
      this.scaleZ = z;
      return this;
   }

   public float scaleRest() {
      return this.scaleRest;
   }

   public float scaleX(float k) {
      return 1.0F + (k - 1.0F) * this.scaleX;
   }

   public float scaleY(float k) {
      return 1.0F + (k - 1.0F) * this.scaleY;
   }

   public float scaleZ(float k) {
      return 1.0F + (k - 1.0F) * this.scaleZ;
   }

   /** 0..1 pulse of the occasional twitch at {@code time} seconds. */
   float twitchPulse(float time) {
      if (this.twitchEvery <= 0.0F) {
         return 0.0F;
      } else {
         float t = time + this.twitchSeed * 1.37F;
         float window = (float)Math.floor(t / this.twitchEvery);
         float h = (float)Math.sin((window + this.twitchSeed * 7.13F) * 12.9898F) * 43758.547F;
         h -= (float)Math.floor(h);
         float start = window * this.twitchEvery + h * (this.twitchEvery - this.twitchLength);
         float local = (t - start) / this.twitchLength;
         return local > 0.0F && local < 1.0F ? (float)Math.sin(local * Math.PI) : 0.0F;
      }
   }

   public Motion mirrored() {
      Motion m = this.copy();
      m.restYaw = -this.restYaw;
      m.restRoll = -this.restRoll;
      m.flapRoll = -this.flapRoll;
      m.wagYaw = -this.wagYaw;
      m.wagRoll = -this.wagRoll;
      m.twitchYaw = -this.twitchYaw;
      m.twitchRoll = -this.twitchRoll;
      m.jumpYaw = -this.jumpYaw;
      m.jumpRoll = -this.jumpRoll;
      m.follow = this.follow == null ? null : this.follow.opposite();
      return m;
   }

   public Motion copy() {
      Motion m = new Motion();
      m.restPitch = this.restPitch;
      m.restYaw = this.restYaw;
      m.restRoll = this.restRoll;
      m.idlePitch = this.idlePitch;
      m.idleYaw = this.idleYaw;
      m.idleRoll = this.idleRoll;
      m.idleRate = this.idleRate;
      m.idlePhase = this.idlePhase;
      m.walkPitch = this.walkPitch;
      m.walkYaw = this.walkYaw;
      m.walkRoll = this.walkRoll;
      m.walkRate = this.walkRate;
      m.walkPhase = this.walkPhase;
      m.drag = this.drag;
      m.hang = this.hang;
      m.turnRoll = this.turnRoll;
      m.turnYaw = this.turnYaw;
      m.follow = this.follow;
      m.followAmount = this.followAmount;
      m.followLimit = this.followLimit;
      m.stiffness = this.stiffness;
      m.damping = this.damping;
      m.bend = this.bend;
      m.limit = this.limit;
      m.wagPitch = this.wagPitch;
      m.wagYaw = this.wagYaw;
      m.wagRoll = this.wagRoll;
      m.wagRate = this.wagRate;
      m.wagPhase = this.wagPhase;
      m.twitchPitch = this.twitchPitch;
      m.twitchYaw = this.twitchYaw;
      m.twitchRoll = this.twitchRoll;
      m.twitchEvery = this.twitchEvery;
      m.twitchLength = this.twitchLength;
      m.twitchSeed = this.twitchSeed;
      m.jumpPitch = this.jumpPitch;
      m.jumpYaw = this.jumpYaw;
      m.jumpRoll = this.jumpRoll;
      m.scaleRest = this.scaleRest;
      m.scaleTwitch = this.scaleTwitch;
      m.scaleJump = this.scaleJump;
      m.scaleIdle = this.scaleIdle;
      m.scaleStep = this.scaleStep;
      m.scaleSprint = this.scaleSprint;
      m.flapPitch = this.flapPitch;
      m.flapRoll = this.flapRoll;
      m.flapRate = this.flapRate;
      m.scaleX = this.scaleX;
      m.scaleY = this.scaleY;
      m.scaleZ = this.scaleZ;
      return m;
   }

   public float bendPower() {
      return this.bend;
   }

   public void target(Motion.Input in, Bone parent, float[] out) {
      float speed = Math.min(1.0F, Math.max(0.0F, in.walkSpeed));
      float idle = (float)Math.sin(in.time * this.idleRate * (float) (Math.PI * 2) + this.idlePhase);
      float walkWave = (float)Math.sin(in.walkPos * 0.6662F * this.walkRate + this.walkPhase);
      float walk = walkWave * speed;
      float step = speed * walkWave * walkWave * walkWave * walkWave;
      float turn = Math.max(-1.5F, Math.min(1.5F, in.turnRate / 180.0F));
      float wag = this.wagRate == 0.0F ? 0.0F : (float)Math.sin(in.beat * this.wagRate * (float) (Math.PI * 2) + this.wagPhase);
      float twitch = this.twitchPulse(in.time);
      float jump = in.jump;
      float flap = this.flapRate == 0.0F ? 0.0F : jump * (float)Math.sin(in.time * this.flapRate * (float) (Math.PI * 2));
      int p = parent.ordinal();
      float pitch = (this.restPitch + this.idlePitch * idle + this.walkPitch * walk + this.drag * speed
            + this.wagPitch * wag + this.twitchPitch * twitch + this.jumpPitch * jump + this.flapPitch * flap)
         * (float) (Math.PI / 180.0)
         - this.hang * in.pitch[p];
      float yaw = (this.restYaw + this.idleYaw * idle + this.walkYaw * walk + this.turnYaw * turn
            + this.wagYaw * wag + this.twitchYaw * twitch + this.jumpYaw * jump)
         * (float) (Math.PI / 180.0);
      float roll = (this.restRoll + this.idleRoll * idle + this.walkRoll * walk + this.turnRoll * turn
            + this.wagRoll * wag + this.twitchRoll * twitch + this.jumpRoll * jump + this.flapRoll * flap)
         * (float) (Math.PI / 180.0);
      if (this.follow != null) {
         int f = this.follow.ordinal();
         pitch += soft(this.followAmount * (in.pitch[f] - in.pitch[p]), this.followLimit);
         yaw += soft(this.followAmount * (in.yaw[f] - in.yaw[p]), this.followLimit);
         roll += soft(this.followAmount * (in.roll[f] - in.roll[p]), this.followLimit);
      }

      float lim = this.limit * (float) (Math.PI / 180.0);
      out[0] = Math.max(-lim, Math.min(lim, pitch));
      out[1] = Math.max(-lim, Math.min(lim, yaw));
      out[2] = Math.max(-lim, Math.min(lim, roll));
      if (out.length > 3) {
         out[3] = Math.max(0.0F, this.scaleRest + this.scaleTwitch * twitch + this.scaleJump * jump + this.scaleIdle * idle
               + this.scaleStep * step + this.scaleSprint * in.sprint);
      }
   }

   static float soft(float radians, float limitDegrees) {
      if (limitDegrees <= 0.0F) {
         return radians;
      } else {
         float max = limitDegrees * (float) (Math.PI / 180.0);
         return max * (float)Math.tanh(radians / max);
      }
   }

   public void step(float[] state, int offset, float[] target, float dt) {
      if (!(this.stiffness <= 0.0F) && !(dt <= 0.0F) && !(dt > 0.25F) && !Float.isNaN(state[offset])) {
         int steps = Math.max(1, (int)Math.ceil(dt * 120.0F));
         float h = dt / steps;

         for (int s = 0; s < steps; s++) {
            for (int i = 0; i < 3; i++) {
               float a = state[offset + i];
               float v = state[offset + 3 + i];
               v += (this.stiffness * (target[i] - a) - this.damping * v) * h;
               state[offset + 3 + i] = v;
               state[offset + i] = a + v * h;
            }
         }
      } else {
         for (int i = 0; i < 3; i++) {
            state[offset + i] = target[i];
            state[offset + 3 + i] = 0.0F;
         }
      }
   }

   @Environment(EnvType.CLIENT)
   public static final class Input {
      public float time;
      public float walkPos;
      public float walkSpeed;
      public float turnRate;
      /** Activity clock in seconds: runs at 1x standing, faster while walking and sprinting (drives wag). */
      public float beat;
      /** 0..1, how much the wearer is sprinting. */
      public float sprint;
      /** 0..1 envelope that rises quickly on a jump and fades out after it. */
      public float jump;
      public final float[] pitch = new float[6];
      public final float[] yaw = new float[6];
      public final float[] roll = new float[6];
   }
}
