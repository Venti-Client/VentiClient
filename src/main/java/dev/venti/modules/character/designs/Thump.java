package dev.venti.modules.character.designs;

import dev.venti.modules.character.kit.Bone;
import dev.venti.modules.character.kit.Canvas;
import dev.venti.modules.character.kit.CharacterDesign;
import dev.venti.modules.character.kit.Decal;
import dev.venti.modules.character.kit.Motion;
import dev.venti.modules.character.kit.Paint;
import dev.venti.modules.character.kit.Part;
import dev.venti.modules.character.kit.Rig;
import dev.venti.modules.character.kit.Shape2D;
import dev.venti.modules.character.kit.Shape;
import dev.venti.modules.character.kit.Shapes;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * Thump: a short, round drum creature with googly eyes, stubby legs and two mallets. Walking, the mallets tap the
 * drumhead on top in time with his steps (Motion.walk, a quarter stride out of phase with the legs) and the drum
 * squashes on each tap (Motion.step); standing, he taps impatiently now and then (Motion.twitch). The pupils swing
 * loosely inside the eyes.
 */
@Environment(EnvType.CLIENT)
public final class Thump extends CharacterDesign {
   private static final int SHELL = 0xFFE53935;
   private static final int SHELL_DARK = 0xFFB71C1C;
   private static final int HOOP = 0xFFFFC928;
   private static final int ROPE = 0xFFFFF3D6;
   private static final int SKIN = 0xFFF7E7C4;
   private static final int NAVY = 0xFF283593;
   private static final int SHOE = 0xFF26C6DA;
   private static final int STICK = 0xFF8D5A2B;
   private static final int FELT = 0xFFFF7AB6;
   private static final int GLOVE = 0xFFFFFFFF;
   private static final int LINE = 0xFF3A1010;
   private static final int INK = 0xFF1B1010;
   private static final float BOTTOM = 4.6F;
   private static final float TOP = 15.4F;
   private static final float R = 5.2F;
   private static final int ZIGS = 7;

   public Thump() {
      super("thump", "Thump");
   }

   @Override
   protected void define(Rig rig) {
      rig.scale(1.0F).outline(0xFF2A0E0E, 0.13F).occlusion(0.3F);
      Part drum = drum(rig);
      eyes(rig, drum);
      arms(rig);
      legs(rig);
   }

   private static Part drum(Rig rig) {
      Shape shell = Shapes.cylinder(0.0F, BOTTOM, 0.0F, 0.0F, TOP, 0.0F, R, 0.7F)
         .paint(Paint.field((x, y, z) -> y > TOP - 0.35F ? SKIN : (z < -1.0F ? SHELL_DARK : SHELL)));
      Shape hoops = Shapes.union(Shapes.torus(0.0F, TOP - 0.5F, 0.0F, R + 0.05F, 0.55F), Shapes.torus(0.0F, BOTTOM + 0.5F, 0.0F, R + 0.05F, 0.55F)).color(HOOP);
      float[] zig = new float[(ZIGS * 2 + 1) * 4];
      for (int i = 0; i <= ZIGS * 2; i++) {
         // The rope runs round the sides and back, leaving the face clear.
         double a = Math.toRadians(58.0 + 244.0 * i / (ZIGS * 2));
         zig[i * 4] = (float)Math.sin(a) * (R + 0.22F);
         zig[i * 4 + 1] = i % 2 == 0 ? TOP - 1.2F : BOTTOM + 1.2F;
         zig[i * 4 + 2] = (float)Math.cos(a) * (R + 0.22F);
         zig[i * 4 + 3] = 0.24F;
      }

      Shape rope = Shapes.tube(zig).color(ROPE);
      Shape whites = Shapes.union(Shapes.sphere(-1.95F, 11.6F, 4.55F, 1.75F), Shapes.sphere(1.95F, 11.6F, 4.55F, 1.75F)).color(0xFFFFFFFF);
      Part drum = rig.extra("drum", Bone.BODY)
         .pivot(0.0F, BOTTOM, 0.0F)
         .shape(Shapes.union(shell, hoops, rope, whites))
         .detail(1.6F)
         .resolution(1.0F)
         .flatLight(0.35F)
         .occlusion(0.25F)
         .outline(LINE, 0.12F)
         .decal(drumhead())
         .decal(mouth())
         .motion(Motion.none().scale(1.0F, -0.05F, 0.0F).twitch(0.0F, 0.0F, 0.0F, 2.6F, 0.2F, 4).step(-0.06F).walkPhase(90.0F).scaleAxes(-0.5F, 1.0F, -0.5F));
      // The body bone carries only a little seat under the drum, so the drum itself can squash.
      rig.part(Bone.BODY).pivot(0.0F, 10.0F, 0.0F).shape(Shapes.cylinder(0.0F, BOTTOM + 0.2F, 0.0F, 0.0F, BOTTOM - 0.6F, 0.0F, 3.4F, 0.4F).color(NAVY)).outline(LINE, 0.1F);
      return drum;
   }

   private static Decal drumhead() {
      Canvas c = new Canvas(256, 256);
      c.fill(Shape2D.circle(128.0F, 128.0F, 96.0F).outline(10.0F), 0xFF1E88E5, 2.0F);
      c.fill(Shape2D.star(128.0F, 128.0F, 64.0F, 28.0F, 5), 0xFFFF9800, 2.0F);
      c.fill(Shape2D.circle(128.0F, 128.0F, 16.0F), 0xFFFFEB3B, 2.0F);
      for (int i = 0; i < 12; i++) {
         double a = Math.PI * 2 * i / 12;
         c.fill(Shape2D.circle(128.0F + (float)Math.cos(a) * 110.0F, 128.0F + (float)Math.sin(a) * 110.0F, 6.0F), 0xFF1E88E5, 1.5F);
      }

      return Decal.top(c, 0.0F, TOP, 0.0F, 9.6F, 9.6F).depth(0.8F, 0.8F).maxAngle(60.0F);
   }

   private static Decal mouth() {
      Toon.Sheet s = new Toon.Sheet(256, 128, 0.0F, 8.2F, 40.0F);
      Shape2D grin = Shape2D.ellipse(s.u(0.0F), s.v(8.5F), s.px(2.4F), s.px(1.5F)).intersect(Shape2D.box(s.u(0.0F), s.v(7.6F), s.px(2.6F), s.px(1.0F), 0.0F));
      s.c.fill(grin, 0xFF4A0D12, 1.0F);
      s.c.fill(Shape2D.ellipse(s.u(0.0F), s.v(6.8F), s.px(1.1F), s.px(0.55F)).intersect(grin), 0xFFFF6F87, 1.0F);
      s.c.fill(Shape2D.box(s.u(-0.55F), s.v(8.35F), s.px(0.42F), s.px(0.3F), 3.0F).intersect(grin), 0xFFFFFFFF, 1.0F);
      s.c.fill(Shape2D.box(s.u(0.55F), s.v(8.35F), s.px(0.42F), s.px(0.3F), 3.0F).intersect(grin), 0xFFFFFFFF, 1.0F);
      s.c.fill(grin.outline(s.px(0.12F)), INK, 1.0F);
      return s.front(R).depth(1.2F, 1.2F).maxAngle(70.0F).flatLight(0.6F);
   }

   private static void eyes(Rig rig, Part drum) {
      Shape pupil = Shapes.ellipsoid(-1.95F, 11.0F, 6.05F, 0.85F, 0.85F, 0.4F).color(INK);
      Shape glint = Shapes.sphere(-1.7F, 11.25F, 6.35F, 0.22F).color(0xFFFFFFFF);
      Part right = rig.extra("pupil_r", drum)
         .pivot(-1.95F, 11.6F, 4.55F)
         .shape(Shapes.union(pupil, glint))
         .resolution(0.4F)
         .noOutline()
         .motion(pupil(-1.0F));
      rig.extra("pupil_l", drum).mirrorOf(right).motion(pupil(1.0F));
   }

   // Googly pupils: a loose, underdamped spring that swings with walking, turning and the occasional twitch.
   private static Motion pupil(float side) {
      return Motion.none()
         .idle(0.0F, 0.0F, 10.0F * side, 0.5F)
         .walk(0.0F, 0.0F, 40.0F, 1.0F)
         .walkPhase(side > 0.0F ? 0.0F : 120.0F)
         .turn(30.0F, 0.0F)
         .twitch(0.0F, 0.0F, 35.0F * side, 2.6F, 0.2F, 4)
         .spring(40.0F, 2.5F)
         .limit(75.0F);
   }

   private static void arms(Rig rig) {
      Shape arm = Shapes.capsule(-4.9F, 10.0F, 1.0F, -6.1F, 8.9F, 2.4F, 0.75F).color(NAVY);
      Shape glove = Shapes.blend(0.25F, Shapes.sphere(-6.3F, 8.6F, 2.7F, 0.95F), Shapes.capsule(-6.3F, 9.1F, 3.3F, -5.95F, 9.4F, 3.5F, 0.32F)).color(GLOVE);
      Part right = rig.part(Bone.RIGHT_ARM)
         .pivot(-4.9F, 10.0F, 1.0F)
         .grip(-6.3F, 8.0F, 2.9F)
         .shape(Shapes.union(arm, glove))
         .resolution(0.6F)
         .flatLight(0.3F)
         .outline(LINE, 0.1F)
         .swing(0.2F, 12.0F);
      rig.part(Bone.LEFT_ARM).mirrorOf(right);
      Shape stick = Shapes.capsule(-6.3F, 8.6F, 2.7F, -3.3F, 16.4F, 2.3F, 0.22F).color(STICK);
      Shape felt = Shapes.sphere(-3.15F, 16.85F, 2.3F, 1.0F).paint(Paint.of(FELT).noise(0xFFFF4E9A, 0.3F, 0.3F));
      Part mallet = rig.extra("mallet_r", Bone.RIGHT_ARM)
         .pivot(-6.3F, 8.6F, 2.7F)
         .shape(Shapes.union(stick, felt))
         .resolution(0.45F)
         .flatLight(0.3F)
         .outline(LINE, 0.09F)
         .motion(mallet(-1.0F, 90.0F, 4));
      rig.extra("mallet_l", Bone.LEFT_ARM).mirrorOf(mallet).motion(mallet(1.0F, 270.0F, 7));
   }

   // The mallet head lifts a little above the drumhead at rest and comes down on every other step.
   private static Motion mallet(float side, float phase, int seed) {
      return Motion.none()
         .rest(0.0F, 0.0F, -6.0F * side)
         .walk(0.0F, 0.0F, 13.0F * side, 1.0F)
         .walkPhase(phase)
         .twitch(0.0F, 0.0F, 14.0F * side, 2.6F, 0.2F, seed)
         .spring(260.0F, 16.0F);
   }

   private static void legs(Rig rig) {
      Shape leg = Shapes.capsule(-2.3F, 5.0F, 0.0F, -2.35F, 1.8F, 0.2F, 1.05F).color(NAVY);
      Shape shoe = Shapes.blend(
            0.35F, Shapes.ellipsoid(-2.35F, 1.0F, 0.7F, 1.55F, 1.0F, 2.1F), Shapes.box(-2.35F, 0.3F, 0.6F, 1.5F, 0.3F, 2.0F, 0.3F)
         )
         .intersect(Shapes.above(0.0F))
         .paint(Paint.of(SHOE).band(0xFFFFFFFF, 0.0F, 0.35F, 0.0F, 0.0F, 1.0F, 0.0F, 0.3F, 0.05F));
      Part right = rig.part(Bone.RIGHT_LEG)
         .pivot(-2.3F, 5.0F, 0.0F)
         .shape(Shapes.union(leg, shoe))
         .resolution(0.7F)
         .flatLight(0.3F)
         .outline(LINE, 0.11F)
         .occlusion(0.3F)
         .swing(0.55F, 32.0F);
      rig.part(Bone.LEFT_LEG).mirrorOf(right);
   }
}
