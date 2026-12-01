package dev.venti.modules.character.designs;

import dev.venti.modules.character.kit.Bone;
import dev.venti.modules.character.kit.CharacterDesign;
import dev.venti.modules.character.kit.Colors;
import dev.venti.modules.character.kit.Decal;
import dev.venti.modules.character.kit.FourLegged;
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
 * Kiko: a cream-and-orange pup standing upright, with perky ears, a blue bandana and a curly tail that wags on the
 * activity clock (quicker when walking, quickest when sprinting). With the Avatar module's Animal Pose set to Four Legs
 * it trots on all fours instead ({@link #fourLegs()}).
 */
@Environment(EnvType.CLIENT)
public final class Kiko extends CharacterDesign implements FourLegged {
   private static final int FUR = 0xFFE38B3C;
   private static final int FUR_DARK = 0xFFC26A26;
   private static final int CREAM = 0xFFFFF0DA;
   private static final int LINE = 0xFF7A3A14;
   private static final int NOSE = 0xFF2A1C16;
   private static final int BANDANA = 0xFF3F86D6;
   private static final int BANDANA_DARK = 0xFF2C64A8;
   private static final int PINK = 0xFFF28C98;
   private static final int INK = 0xFF24160F;

   /** The upright head, shrunk a little and set on the front of the four-legged body. */
   private static final Toon.Place ON_ALL_FOURS = new Toon.Place(0.85F, 23.4F, 14.8F, 7.2F);
   private final boolean four;
   private Kiko animal;

   public Kiko() {
      this(false);
   }

   private Kiko(boolean four) {
      super(four ? "kiko_four" : "kiko", four ? "Kiko (Four Legs)" : "Kiko");
      this.four = four;
   }

   @Override
   public CharacterDesign fourLegs() {
      if (this.animal == null) {
         this.animal = new Kiko(true);
      }

      return this.animal;
   }

   @Override
   protected void define(Rig rig) {
      rig.scale(1.0F).outline(0xFF5A2A10, 0.12F).occlusion(0.3F);
      if (this.four) {
         rig.fourLegs();
         head(rig, ON_ALL_FOURS);
         ears(rig, ON_ALL_FOURS);
         bodyFour(rig);
         legsFour(rig);
         tailFour(rig);
      } else {
         head(rig, Toon.Place.UPRIGHT);
         ears(rig, Toon.Place.UPRIGHT);
         body(rig);
         arms(rig);
         legs(rig);
         tail(rig);
      }
   }

   private static int fur(float x, float y, float z) {
      int c = Colors.mix(FUR, FUR_DARK, Toon.smooth(0.0F, -3.0F, z) * 0.45F);
      if (y > 19.0F) {
         // Cream cheeks and muzzle, the classic "urajiro" pattern.
         float cheek = Toon.smooth(23.0F, 22.2F, y + Math.abs(x) * 0.12F) * Toon.smooth(0.3F, 1.6F, z);
         return Colors.mix(c, CREAM, cheek);
      } else {
         float bib = (x * x) / (2.2F * 2.2F) + (y - 12.6F) * (y - 12.6F) / (5.6F * 5.6F);
         return Colors.mix(c, CREAM, (1.0F - Toon.smooth(0.7F, 1.0F, bib)) * Toon.smooth(0.2F, 1.4F, z));
      }
   }

   private static void head(Rig rig, Toon.Place at) {
      Shape skull = Shapes.blend(
            1.0F, Shapes.ellipsoid(0.0F, 23.4F, -0.2F, 3.9F, 3.5F, 3.4F), Shapes.ellipsoid(0.0F, 21.9F, 0.4F, 4.3F, 2.2F, 3.0F)
         )
         .paint(Paint.field(Kiko::fur));
      Shape muzzle = Shapes.blend(0.5F, Shapes.ellipsoid(0.0F, 22.1F, 3.0F, 1.6F, 1.15F, 1.55F), Shapes.ellipsoid(0.0F, 21.2F, 2.6F, 1.25F, 0.8F, 1.3F)).color(CREAM);
      Shape nose = Shapes.ellipsoid(0.0F, 22.75F, 4.45F, 0.58F, 0.4F, 0.4F).color(NOSE);
      rig.part(Bone.HEAD)
         .pivot(0.0F, at.moved() ? 12.8F : 19.4F, at.moved() ? 5.6F : 0.0F)
         .shape(at.apply(Shapes.union(Shapes.blend(0.4F, skull, muzzle), nose)))
         .detail(1.5F)
         .flatLight(0.8F)
         .occlusion(0.25F)
         .outline(LINE, 0.1F)
         .decal(face(at));
      if (!at.moved()) {
         rig.extra("neck", Bone.BODY).shape(Shapes.capsule(0.0F, 17.4F, -0.1F, 0.0F, 20.0F, 0.0F, 1.8F).paint(Paint.field(Kiko::fur))).outline(LINE, 0.08F);
      }
   }

   private static Decal face(Toon.Place at) {
      Toon.Sheet s = new Toon.Sheet(288, 224, 0.0F, 22.9F, 48.0F);
      for (int side = -1; side <= 1; side += 2) {
         s.eye(side * 1.5F, 23.75F, 0.5F, 0.56F, 0xFF5A3220, 0xFF26140C, 0.62F, 0.62F, INK);
         s.ellipse(side * 1.3F, 24.85F, 0.36F, 0.22F, CREAM, 3.0F);
         s.ellipse(side * 2.6F, 22.7F, 0.5F, 0.28F, 0x55F2737F, 7.0F);
      }

      // Open happy mouth with a tongue, under the nose.
      s.curve(0.0F, 22.4F, 0.0F, 22.1F, 0.0F, 21.95F, 0.07F, 0.07F, INK);
      Shape2D mouth = Shape2D.ellipse(s.u(0.0F), s.v(21.6F), s.px(0.85F), s.px(0.55F)).intersect(Shape2D.box(s.u(0.0F), s.v(21.25F), s.px(1.0F), s.px(0.4F), 0.0F));
      s.c.fill(mouth, 0xFF5A1E22, 1.0F);
      s.c.fill(Shape2D.ellipse(s.u(0.0F), s.v(21.12F), s.px(0.42F), s.px(0.36F)).intersect(mouth), PINK, 1.0F);
      s.curve(-0.95F, 22.05F, -0.5F, 21.85F, 0.0F, 21.95F, 0.07F, 0.06F, INK);
      s.curve(0.95F, 22.05F, 0.5F, 21.85F, 0.0F, 21.95F, 0.07F, 0.06F, INK);
      return s.front(3.4F, at).depth(2.4F, 2.6F).maxAngle(75.0F).flatLight(1.0F).occlusion(0.3F);
   }

   private static void ears(Rig rig, Toon.Place at) {
      Shape outer = Shapes.extrude(Shape2D.polygon(-1.3F, 0.0F, 1.3F, 0.0F, 0.2F, 3.1F), 0.48F, 0.3F).paint(Paint.vertical(FUR, 1.5F, FUR_DARK, 3.0F));
      Shape inner = Shapes.extrude(Shape2D.polygon(-0.75F, 0.3F, 0.75F, 0.3F, 0.15F, 2.3F), 0.38F, 0.15F).move(0.0F, 0.0F, 0.48F).color(CREAM);
      Shape ear = Shapes.subtract(0.1F, outer, inner).rotate(-4.0F, 10.0F, 14.0F).move(-2.2F, 25.6F, -0.3F);
      Part right = rig.extra("ear_r", Bone.HEAD)
         .pivot(at.x(-2.2F), at.y(25.9F), at.z(-0.3F))
         .shape(at.apply(ear))
         .resolution(0.6F)
         .flatLight(0.5F)
         .outline(LINE, 0.09F)
         .motion(ear(-1.0F, 2));
      rig.extra("ear_l", Bone.HEAD).mirrorOf(right).motion(ear(1.0F, 9));
   }

   private static Motion ear(float side, int seed) {
      return Motion.none()
         .idle(1.0F, 0.0F, 2.0F * side, 0.35F)
         .walk(3.0F, 0.0F, 0.0F, 2.0F)
         .drag(-8.0F)
         .twitch(-10.0F, 0.0F, 18.0F * side, 4.0F, 0.3F, seed)
         .spring(150.0F, 9.0F);
   }

   private static void body(Rig rig) {
      Shape torso = Shapes.blend(
            1.1F,
            Shapes.ellipsoid(0.0F, 13.9F, 0.0F, 3.3F, 4.2F, 2.8F),
            Shapes.ellipsoid(0.0F, 10.7F, 0.1F, 3.7F, 3.1F, 3.05F),
            Shapes.ellipsoid(0.0F, 17.0F, 0.0F, 2.5F, 1.7F, 2.1F)
         )
         .paint(Paint.field(Kiko::fur));
      Shape band = Shapes.torus(0.0F, 17.7F, 0.15F, 2.25F, 0.45F).rotate(-8.0F, 0.0F, 0.0F, 0.0F, 17.7F, 0.15F);
      Shape flap = Shapes.extrude(Shape2D.polygon(-1.9F, 17.6F, 1.9F, 17.6F, 0.0F, 14.9F), 0.18F, 0.12F)
         .rotate(-14.0F, 0.0F, 0.0F, 0.0F, 17.6F, 0.0F)
         .move(0.0F, 0.0F, 2.5F);
      Shape bandana = Shapes.union(band, flap).paint(Paint.vertical(BANDANA_DARK, 15.2F, BANDANA, 17.4F));
      Shape tag = Shapes.cylinder(0.0F, 16.0F, 3.0F, 0.0F, 16.0F, 3.2F, 0.42F, 0.08F).color(0xFFF4C542);
      rig.part(Bone.BODY)
         .pivot(0.0F, 18.5F, 0.0F)
         .shape(torso)
         .resolution(1.1F)
         .outline(LINE, 0.12F)
         .occlusion(0.3F)
         .flatLight(0.3F);
      rig.extra("bandana", Bone.BODY).shape(Shapes.union(bandana, tag)).resolution(0.5F).flatLight(0.3F).outline(0xFF1D3F6A, 0.09F).decal(dots());
   }

   private static Decal dots() {
      Toon.Sheet s = new Toon.Sheet(128, 96, 0.0F, 16.3F, 48.0F);
      float[][] at = {{-1.05F, 17.05F}, {0.0F, 17.15F}, {1.05F, 17.05F}, {-0.5F, 16.45F}, {0.5F, 16.45F}, {0.0F, 15.6F}};
      for (float[] p : at) {
         if (Math.abs(p[1] - 16.0F) > 0.3F || Math.abs(p[0]) > 0.3F) {
            s.ellipse(p[0], p[1], 0.16F, 0.16F, 0xEEFFFFFF, 1.0F);
         }
      }

      return s.front(3.0F).depth(1.0F, 1.0F).maxAngle(70.0F);
   }

   // Four legs: a horizontal body with the head in front, front legs on the arm bones and hind legs on the leg bones.

   private static int furFour(float x, float y, float z) {
      int c = Colors.mix(FUR, FUR_DARK, Toon.smooth(10.5F, 13.0F, y) * 0.35F);
      float belly = Toon.smooth(8.2F, 7.0F, y) * Toon.smooth(2.6F, 1.3F, Math.abs(x));
      float chest = Toon.smooth(4.6F, 6.0F, z) * Toon.smooth(12.2F, 10.6F, y) * Toon.smooth(2.4F, 1.1F, Math.abs(x));
      return Colors.mix(c, CREAM, Math.max(belly, chest));
   }

   private static void bodyFour(Rig rig) {
      Shape torso = Shapes.blend(
            1.3F,
            Shapes.ellipsoid(0.0F, 10.1F, 3.3F, 3.0F, 3.1F, 3.1F),
            Shapes.ellipsoid(0.0F, 9.6F, -0.5F, 3.1F, 2.8F, 4.3F),
            Shapes.ellipsoid(0.0F, 9.9F, -4.2F, 2.9F, 2.8F, 2.6F)
         )
         .paint(Paint.field(Kiko::furFour));
      rig.part(Bone.BODY).pivot(0.0F, 10.0F, 0.0F).shape(torso).resolution(1.1F).outline(LINE, 0.12F).occlusion(0.3F).flatLight(0.3F);
      rig.extra("neck", Bone.BODY)
         .shape(Shapes.capsule(0.0F, 10.6F, 4.0F, 0.0F, 13.0F, 5.9F, 2.1F).paint(Paint.field(Kiko::furFour)))
         .outline(LINE, 0.08F);
      Shape band = Shapes.torus(0.0F, 0.0F, 0.0F, 2.3F, 0.45F).rotate(38.0F, 0.0F, 0.0F).move(0.0F, 11.7F, 4.9F);
      Shape flap = Shapes.extrude(Shape2D.polygon(-1.7F, 0.0F, 1.7F, 0.0F, 0.0F, -2.4F), 0.18F, 0.12F).rotate(-18.0F, 0.0F, 0.0F).move(0.0F, 11.4F, 6.75F);
      rig.extra("bandana", Bone.BODY)
         .shape(Shapes.union(band, flap).paint(Paint.vertical(BANDANA_DARK, 9.4F, BANDANA, 11.6F)))
         .resolution(0.5F)
         .flatLight(0.3F)
         .outline(0xFF1D3F6A, 0.09F);
   }

   private static void legsFour(Rig rig) {
      Shape front = Shapes.blend(
            0.5F,
            Shapes.sphere(-1.9F, 9.2F, 4.2F, 1.45F),
            Shapes.cone(-1.9F, 9.0F, 4.2F, 1.3F, -1.9F, 4.0F, 4.3F, 1.05F),
            Shapes.cone(-1.9F, 4.0F, 4.3F, 1.05F, -1.9F, 1.4F, 4.5F, 0.95F)
         )
         .color(FUR);
      Shape frontPaw = Shapes.ellipsoid(-1.9F, 0.8F, 5.0F, 1.1F, 0.8F, 1.4F).intersect(Shapes.above(0.0F)).color(CREAM);
      Part right = rig.part(Bone.RIGHT_ARM)
         .pivot(-1.9F, 9.6F, 4.2F)
         .grip(-1.9F, 0.5F, 5.6F)
         .shape(Shapes.blend(0.4F, front, frontPaw))
         .resolution(0.9F)
         .flatLight(0.3F)
         .outline(LINE, 0.11F)
         .occlusion(0.3F)
         .joint(-1.9F, 4.0F, 4.3F, 0.7F);
      rig.part(Bone.LEFT_ARM).mirrorOf(right);
      Shape hind = Shapes.blend(
            0.6F,
            Shapes.ellipsoid(-2.0F, 8.7F, -4.2F, 1.7F, 2.3F, 2.2F),
            Shapes.cone(-2.0F, 7.5F, -4.5F, 1.4F, -2.0F, 3.8F, -5.1F, 1.05F),
            Shapes.cone(-2.0F, 3.8F, -5.1F, 1.05F, -2.0F, 1.4F, -4.6F, 0.95F)
         )
         .color(FUR);
      Shape hindPaw = Shapes.ellipsoid(-2.0F, 0.8F, -4.1F, 1.1F, 0.8F, 1.4F).intersect(Shapes.above(0.0F)).color(CREAM);
      Part hindRight = rig.part(Bone.RIGHT_LEG)
         .pivot(-1.9F, 9.6F, -4.2F)
         .shape(Shapes.blend(0.4F, hind, hindPaw))
         .resolution(0.95F)
         .flatLight(0.3F)
         .outline(LINE, 0.11F)
         .occlusion(0.35F)
         .joint(-2.0F, 3.8F, -5.1F, 0.8F);
      rig.part(Bone.LEFT_LEG).mirrorOf(hindRight);
   }

   private static int tailColorFour(float x, float y, float z) {
      float dy = y - 14.3F;
      float dz = z + 5.6F;
      return Colors.mix(FUR, CREAM, 1.0F - Toon.smooth(0.9F, 1.4F, (float)Math.sqrt(dy * dy + dz * dz)));
   }

   private static void tailFour(Rig rig) {
      Shape tail = Shapes.tube(
            0.0F, 11.2F, -6.0F, 0.85F,
            0.0F, 13.0F, -7.1F, 0.95F,
            0.0F, 15.1F, -6.8F, 1.0F,
            0.0F, 16.2F, -5.4F, 0.95F,
            0.0F, 15.7F, -4.1F, 0.82F,
            0.3F, 14.6F, -3.7F, 0.6F
         )
         .paint(Paint.field(Kiko::tailColorFour));
      rig.extra("tail", Bone.BODY)
         .pivot(0.0F, 11.2F, -6.0F)
         .shape(tail)
         .resolution(0.9F)
         .flatLight(0.3F)
         .outline(LINE, 0.1F)
         .motion(Motion.none().wag(0.0F, 10.0F, 26.0F, 0.85F).idle(1.5F, 0.0F, 0.0F, 0.3F).turn(0.0F, 12.0F).spring(70.0F, 7.0F).bend(0.8F));
   }

   private static void arms(Rig rig) {
      Shape arm = Shapes.blend(
            0.5F,
            Shapes.sphere(-3.25F, 16.5F, 0.0F, 1.25F),
            Shapes.cone(-3.3F, 16.3F, 0.0F, 1.15F, -3.95F, 13.6F, 0.2F, 1.05F),
            Shapes.cone(-3.95F, 13.6F, 0.2F, 1.05F, -4.25F, 11.3F, 0.55F, 1.0F)
         )
         .color(FUR);
      Shape paw = Shapes.ellipsoid(-4.3F, 10.6F, 0.75F, 1.15F, 1.05F, 1.2F).color(CREAM);
      Part right = rig.part(Bone.RIGHT_ARM)
         .pivot(-3.25F, 16.5F, 0.0F)
         .grip(-4.35F, 9.8F, 1.0F)
         .shape(Shapes.blend(0.4F, arm, paw))
         .resolution(0.9F)
         .flatLight(0.3F)
         .outline(LINE, 0.11F)
         .occlusion(0.3F)
         .swing(0.6F, 40.0F)
         .joint(-3.95F, 13.6F, 0.2F, 0.7F);
      rig.part(Bone.LEFT_ARM).mirrorOf(right);
   }

   private static void legs(Rig rig) {
      Shape leg = Shapes.blend(
            0.6F, Shapes.sphere(-1.9F, 7.4F, 0.1F, 1.7F), Shapes.cone(-1.95F, 7.1F, 0.1F, 1.6F, -2.0F, 2.2F, 0.2F, 1.25F)
         )
         .color(FUR);
      Shape foot = Shapes.ellipsoid(-2.0F, 0.9F, 0.8F, 1.3F, 0.95F, 1.85F).intersect(Shapes.above(0.0F)).color(CREAM);
      Part right = rig.part(Bone.RIGHT_LEG)
         .pivot(-1.85F, 7.9F, 0.0F)
         .shape(Shapes.blend(0.45F, leg, foot))
         .resolution(0.95F)
         .flatLight(0.3F)
         .outline(LINE, 0.11F)
         .occlusion(0.35F)
         .swing(0.5F, 30.0F)
         .joint(-1.95F, 4.4F, 0.2F, 0.8F);
      rig.part(Bone.LEFT_LEG).mirrorOf(right);
   }

   private static int tailColor(float x, float y, float z) {
      float dy = y - 13.4F;
      float dz = z + 3.9F;
      float inner = 1.0F - Toon.smooth(0.9F, 1.4F, (float)Math.sqrt(dy * dy + dz * dz));
      return Colors.mix(FUR, CREAM, inner);
   }

   private static void tail(Rig rig) {
      Shape tail = Shapes.tube(
            0.0F, 9.9F, -2.4F, 0.85F,
            0.0F, 10.7F, -4.1F, 0.95F,
            0.0F, 12.6F, -5.3F, 1.0F,
            0.0F, 14.7F, -5.1F, 0.98F,
            0.0F, 15.7F, -4.0F, 0.88F,
            0.25F, 15.2F, -3.1F, 0.72F,
            0.45F, 14.1F, -2.95F, 0.5F
         )
         .paint(Paint.field(Kiko::tailColor));
      rig.extra("tail", Bone.BODY)
         .pivot(0.0F, 9.9F, -2.4F)
         .shape(tail)
         .resolution(0.9F)
         .flatLight(0.3F)
         .outline(LINE, 0.1F)
         .motion(Motion.none().wag(0.0F, 10.0F, 26.0F, 0.85F).idle(1.5F, 0.0F, 0.0F, 0.3F).drag(6.0F).turn(0.0F, 12.0F).spring(70.0F, 7.0F).bend(0.8F));
   }
}
