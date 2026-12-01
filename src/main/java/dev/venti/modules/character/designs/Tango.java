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
 * Tango: a chunky orange tabby cat standing upright. The tail swishes on the activity clock (faster when walking and
 * sprinting), each ear flicks now and then and the eyes blink slowly (eyelids scaled in by a twitch). With the Avatar
 * module's Animal Pose set to Four Legs it walks on all fours instead ({@link #fourLegs()}).
 */
@Environment(EnvType.CLIENT)
public final class Tango extends CharacterDesign implements FourLegged {
   private static final int FUR = 0xFFF0943A;
   private static final int FUR_DARK = 0xFFC4661C;
   private static final int FUR_LIGHT = 0xFFF5AE5C;
   private static final int WHITE = 0xFFFFF6EA;
   private static final int PINK = 0xFFF59AA6;
   private static final int LINE = 0xFF7A3E17;
   private static final int INK = 0xFF2E1B12;
   private static final float HY = 23.0F;
   private static final float HRX = 4.3F;
   private static final float HRY = 3.7F;
   private static final float HRZ = 3.7F;
   /** The upright head, shrunk a little and set on the front of the four-legged body. */
   private static final Toon.Place ON_ALL_FOURS = new Toon.Place(0.85F, HY, 14.6F, 7.2F);
   private final boolean four;
   private Tango animal;

   public Tango() {
      this(false);
   }

   private Tango(boolean four) {
      super(four ? "tango_four" : "tango", four ? "Tango (Four Legs)" : "Tango");
      this.four = four;
   }

   @Override
   public CharacterDesign fourLegs() {
      if (this.animal == null) {
         this.animal = new Tango(true);
      }

      return this.animal;
   }

   @Override
   protected void define(Rig rig) {
      rig.scale(1.0F).outline(0xFF5C2E12, 0.12F).occlusion(0.3F);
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
      int c = Colors.mix(FUR_LIGHT, FUR, Toon.smooth(-1.0F, 2.0F, -z + (y < 15.0F ? 0.0F : 0.5F)));
      // Tabby bands across the back and shoulders, fading out towards the front.
      float back = Toon.smooth(0.5F, -1.5F, z);
      float band = Toon.smooth(0.45F, 0.8F, (float)Math.sin(y * 1.55F + Math.abs(x) * 0.35F));
      c = Colors.mix(c, FUR_DARK, back * band * 0.85F);
      // Forehead stripes and cheek stripes on the head.
      if (y > 20.0F) {
         float side = Toon.smooth(3.0F, 3.6F, Math.abs(x)) * Toon.smooth(-0.5F, 0.8F, z);
         float rows = Math.min(Math.abs(y - 22.4F), Math.abs(y - 23.35F));
         c = Colors.mix(c, FUR_DARK, side * (1.0F - Toon.smooth(0.12F, 0.28F, rows)));
         // White chin and lower cheeks.
         c = Colors.mix(c, WHITE, Toon.smooth(21.6F, 20.9F, y) * Toon.smooth(1.0F, 2.4F, z));
      } else {
         // White bib down the chest and belly.
         float bib = (x * x) / (2.5F * 2.5F) + (y - 13.0F) * (y - 13.0F) / (5.3F * 5.3F);
         c = Colors.mix(c, WHITE, (1.0F - Toon.smooth(0.75F, 1.0F, bib)) * Toon.smooth(0.4F, 1.6F, z));
      }

      return c;
   }

   private static Shape skull() {
      return Shapes.ellipsoid(0.0F, HY, 0.0F, HRX, HRY, HRZ);
   }

   private static void head(Rig rig, Toon.Place at) {
      Shape cheeks = Shapes.ellipsoid(0.0F, 21.7F, 0.5F, 4.7F, 2.3F, 3.2F);
      Shape fur = Shapes.blend(0.9F, skull(), cheeks).paint(Paint.field(Tango::fur));
      Shape muzzle = Shapes.blend(
            0.35F,
            Shapes.sphere(-0.75F, 21.8F, 3.25F, 0.95F),
            Shapes.sphere(0.75F, 21.8F, 3.25F, 0.95F),
            Shapes.sphere(0.0F, 21.2F, 2.95F, 0.8F)
         )
         .color(WHITE);
      Shape nose = Shapes.ellipsoid(0.0F, 22.55F, 3.95F, 0.48F, 0.32F, 0.3F).color(PINK);
      Part head = rig.part(Bone.HEAD)
         .shape(at.apply(Shapes.union(Shapes.blend(0.35F, fur, muzzle), nose)))
         .detail(1.5F)
         .flatLight(0.8F)
         .occlusion(0.25F)
         .outline(LINE, 0.1F)
         .decal(face(at));
      head.pivot(0.0F, at.moved() ? 12.6F : 19.2F, at.moved() ? 5.6F : 0.0F);

      Shape lids = Shapes.intersect(
            Shapes.ellipsoid(0.0F, HY, 0.0F, HRX + 0.14F, HRY + 0.14F, HRZ + 0.14F),
            Shapes.union(Shapes.ellipsoid(-1.75F, 23.45F, 3.3F, 1.0F, 0.95F, 1.3F), Shapes.ellipsoid(1.75F, 23.45F, 3.3F, 1.0F, 0.95F, 1.3F))
         )
         .paint(Paint.field(Tango::fur));
      rig.extra("lids", Bone.HEAD)
         .pivot(at.x(0.0F), at.y(24.35F), at.z(3.2F))
         .shape(at.apply(lids))
         .resolution(0.5F)
         .flatLight(0.8F)
         .outline(LINE, 0.06F)
         .motion(Motion.none().twitch(0.0F, 0.0F, 0.0F, 5.0F, 0.42F, 3).scale(0.0F, 1.0F, 0.0F).scaleAxes(0.0F, 1.0F, 0.0F));
      if (!at.moved()) {
         rig.extra("neck", Bone.BODY).shape(Shapes.capsule(0.0F, 17.6F, -0.1F, 0.0F, 20.2F, 0.1F, 2.45F).paint(Paint.field(Tango::fur))).outline(LINE, 0.08F);
      }
   }

   private static Decal face(Toon.Place at) {
      Toon.Sheet s = new Toon.Sheet(320, 320, 0.0F, 23.8F, 48.0F);
      for (int side = -1; side <= 1; side += 2) {
         float ex = side * 1.75F;
         s.eye(ex, 23.45F, 0.82F, 0.86F, 0xFFB8E06A, 0xFF4E9E3A, 0.22F, 0.72F, INK);
         // Whiskers on the muzzle and cheeks.
         for (int i = -1; i <= 1; i++) {
            s.curve(side * 1.55F, 21.9F + i * 0.18F, side * 2.6F, 22.0F + i * 0.32F, side * 3.6F, 21.85F + i * 0.55F, 0.05F, 0.025F, 0xCC4A2A18);
         }
      }

      // Little "w" mouth under the nose and a pink tongue tip.
      s.curve(0.0F, 22.25F, 0.0F, 21.95F, 0.0F, 21.75F, 0.07F, 0.07F, INK);
      s.curve(0.0F, 21.75F, -0.3F, 21.45F, -0.65F, 21.72F, 0.07F, 0.05F, INK);
      s.curve(0.0F, 21.75F, 0.3F, 21.45F, 0.65F, 21.72F, 0.07F, 0.05F, INK);
      // Tabby stripes on the forehead.
      for (int i = -1; i <= 1; i++) {
         s.c.fill(Shape2D.taper(s.u(i * 0.85F), s.v(26.6F), s.px(i == 0 ? 0.42F : 0.34F), s.u(i * 0.62F), s.v(24.75F - Math.abs(i) * 0.2F), s.px(0.08F)), 0xE0C4661C, 2.0F);
      }

      s.ellipse(-2.75F, 22.35F, 0.55F, 0.3F, 0x66F57F8F, 6.0F);
      s.ellipse(2.75F, 22.35F, 0.55F, 0.3F, 0x66F57F8F, 6.0F);
      return s.front(3.4F, at).depth(2.4F, 2.4F).maxAngle(75.0F).flatLight(1.0F).occlusion(0.3F);
   }

   private static void ears(Rig rig, Toon.Place at) {
      Shape outer = Shapes.extrude(Shape2D.polygon(-1.45F, 0.0F, 1.45F, 0.0F, 0.15F, 2.9F), 0.5F, 0.3F).paint(Paint.vertical(FUR, 1.4F, FUR_DARK, 2.6F));
      Shape inner = Shapes.extrude(Shape2D.polygon(-0.85F, 0.35F, 0.85F, 0.35F, 0.1F, 2.15F), 0.4F, 0.15F).move(0.0F, 0.0F, 0.5F).color(PINK);
      Shape ear = Shapes.subtract(0.1F, outer, inner).rotate(-6.0F, 12.0F, 24.0F).move(-2.55F, 25.25F, 0.2F);
      Part right = rig.extra("ear_r", Bone.HEAD)
         .pivot(at.x(-2.55F), at.y(25.6F), at.z(0.2F))
         .shape(at.apply(ear))
         .resolution(0.6F)
         .flatLight(0.5F)
         .outline(LINE, 0.09F)
         .motion(ear(-1.0F, 1));
      rig.extra("ear_l", Bone.HEAD).mirrorOf(right).motion(ear(1.0F, 6));
   }

   private static Motion ear(float side, int seed) {
      return Motion.none().idle(1.5F, 0.0F, 2.0F * side, 0.3F).twitch(-12.0F, 14.0F * side, 26.0F * side, 3.0F, 0.3F, seed).spring(170.0F, 9.0F);
   }

   private static void body(Rig rig) {
      Shape torso = Shapes.blend(
            1.2F,
            Shapes.ellipsoid(0.0F, 14.0F, 0.0F, 3.95F, 4.2F, 3.2F),
            Shapes.ellipsoid(0.0F, 10.7F, 0.15F, 4.55F, 3.6F, 3.55F),
            Shapes.ellipsoid(0.0F, 17.4F, 0.0F, 3.2F, 2.2F, 2.6F)
         )
         .paint(Paint.field(Tango::fur));
      rig.part(Bone.BODY).pivot(0.0F, 18.5F, 0.0F).shape(torso).resolution(1.1F).outline(LINE, 0.12F).occlusion(0.3F).flatLight(0.3F);
   }

   private static void arms(Rig rig) {
      Shape arm = Shapes.blend(
            0.5F,
            Shapes.sphere(-3.9F, 16.5F, 0.0F, 1.4F),
            Shapes.cone(-3.95F, 16.3F, 0.0F, 1.3F, -4.65F, 13.6F, 0.2F, 1.2F),
            Shapes.cone(-4.65F, 13.6F, 0.2F, 1.2F, -4.95F, 11.2F, 0.55F, 1.15F)
         )
         .paint(Paint.field(Tango::fur));
      Shape paw = Shapes.ellipsoid(-5.0F, 10.5F, 0.75F, 1.35F, 1.2F, 1.35F).color(WHITE);
      Part right = rig.part(Bone.RIGHT_ARM)
         .pivot(-3.9F, 16.5F, 0.0F)
         .grip(-5.05F, 9.7F, 1.0F)
         .shape(Shapes.blend(0.4F, arm, paw))
         .resolution(0.9F)
         .flatLight(0.3F)
         .outline(LINE, 0.11F)
         .occlusion(0.3F)
         .swing(0.6F, 40.0F)
         .joint(-4.65F, 13.6F, 0.2F, 0.7F);
      rig.part(Bone.LEFT_ARM).mirrorOf(right);
   }

   private static void legs(Rig rig) {
      Shape leg = Shapes.blend(
            0.6F, Shapes.sphere(-2.1F, 7.3F, 0.1F, 1.95F), Shapes.cone(-2.15F, 7.0F, 0.1F, 1.85F, -2.2F, 2.2F, 0.2F, 1.45F)
         )
         .paint(Paint.field(Tango::fur));
      Shape foot = Shapes.ellipsoid(-2.2F, 0.95F, 0.85F, 1.5F, 1.0F, 2.0F).intersect(Shapes.above(0.0F)).color(WHITE);
      Part right = rig.part(Bone.RIGHT_LEG)
         .pivot(-1.95F, 7.8F, 0.0F)
         .shape(Shapes.blend(0.45F, leg, foot))
         .resolution(0.95F)
         .flatLight(0.3F)
         .outline(LINE, 0.11F)
         .occlusion(0.35F)
         .swing(0.5F, 30.0F)
         .joint(-2.05F, 4.4F, 0.2F, 0.8F);
      rig.part(Bone.LEFT_LEG).mirrorOf(right);
   }

   // Four legs: a horizontal body with the head in front, front legs on the arm bones and hind legs on the leg bones.

   private static int furFour(float x, float y, float z) {
      int c = Colors.mix(FUR, FUR_LIGHT, Toon.smooth(10.0F, 7.5F, y) * 0.6F);
      float back = Toon.smooth(9.8F, 12.0F, y);
      float band = Toon.smooth(0.45F, 0.8F, (float)Math.sin(z * 1.5F - Math.abs(x) * 0.35F));
      c = Colors.mix(c, FUR_DARK, back * band * 0.85F);
      float belly = Toon.smooth(8.0F, 6.9F, y) * Toon.smooth(2.6F, 1.4F, Math.abs(x));
      float chest = Toon.smooth(4.8F, 6.2F, z) * Toon.smooth(11.8F, 10.4F, y) * Toon.smooth(2.4F, 1.2F, Math.abs(x));
      return Colors.mix(c, WHITE, Math.max(belly, chest));
   }

   private static void bodyFour(Rig rig) {
      Shape torso = Shapes.blend(
            1.3F,
            Shapes.ellipsoid(0.0F, 10.0F, 3.3F, 3.2F, 3.2F, 3.2F),
            Shapes.ellipsoid(0.0F, 9.4F, -0.5F, 3.4F, 3.1F, 4.3F),
            Shapes.ellipsoid(0.0F, 9.8F, -4.3F, 3.1F, 3.0F, 2.7F)
         )
         .paint(Paint.field(Tango::furFour));
      rig.part(Bone.BODY).pivot(0.0F, 10.0F, 0.0F).shape(torso).resolution(1.1F).outline(LINE, 0.12F).occlusion(0.3F).flatLight(0.3F);
      rig.extra("neck", Bone.BODY)
         .shape(Shapes.capsule(0.0F, 10.6F, 4.0F, 0.0F, 13.0F, 5.9F, 2.2F).paint(Paint.field(Tango::furFour)))
         .outline(LINE, 0.08F);
   }

   private static void legsFour(Rig rig) {
      Shape front = Shapes.blend(
            0.5F,
            Shapes.sphere(-2.0F, 9.2F, 4.2F, 1.55F),
            Shapes.cone(-2.0F, 9.0F, 4.2F, 1.4F, -2.0F, 4.0F, 4.3F, 1.15F),
            Shapes.cone(-2.0F, 4.0F, 4.3F, 1.15F, -2.0F, 1.4F, 4.5F, 1.0F)
         )
         .color(FUR);
      Shape frontPaw = Shapes.ellipsoid(-2.0F, 0.8F, 5.0F, 1.2F, 0.8F, 1.45F).intersect(Shapes.above(0.0F)).color(WHITE);
      Part right = rig.part(Bone.RIGHT_ARM)
         .pivot(-2.0F, 9.6F, 4.2F)
         .grip(-2.0F, 0.5F, 5.6F)
         .shape(Shapes.blend(0.4F, front, frontPaw))
         .resolution(0.9F)
         .flatLight(0.3F)
         .outline(LINE, 0.11F)
         .occlusion(0.3F)
         .joint(-2.0F, 4.0F, 4.3F, 0.7F);
      rig.part(Bone.LEFT_ARM).mirrorOf(right);
      Shape hind = Shapes.blend(
            0.6F,
            Shapes.ellipsoid(-2.15F, 8.6F, -4.3F, 1.8F, 2.4F, 2.3F),
            Shapes.cone(-2.1F, 7.5F, -4.6F, 1.5F, -2.1F, 3.8F, -5.2F, 1.1F),
            Shapes.cone(-2.1F, 3.8F, -5.2F, 1.1F, -2.1F, 1.4F, -4.7F, 1.0F)
         )
         .paint(Paint.field(Tango::furFour));
      Shape hindPaw = Shapes.ellipsoid(-2.1F, 0.8F, -4.2F, 1.2F, 0.8F, 1.45F).intersect(Shapes.above(0.0F)).color(WHITE);
      Part hindRight = rig.part(Bone.RIGHT_LEG)
         .pivot(-2.0F, 9.6F, -4.3F)
         .shape(Shapes.blend(0.4F, hind, hindPaw))
         .resolution(0.95F)
         .flatLight(0.3F)
         .outline(LINE, 0.11F)
         .occlusion(0.35F)
         .joint(-2.1F, 3.8F, -5.2F, 0.8F);
      rig.part(Bone.LEFT_LEG).mirrorOf(hindRight);
   }

   private static void tailFour(Rig rig) {
      Shape tail = Shapes.tube(
            0.0F, 10.6F, -6.4F, 0.8F,
            0.0F, 11.6F, -8.0F, 0.82F,
            0.0F, 13.8F, -9.0F, 0.84F,
            0.0F, 16.2F, -8.9F, 0.8F,
            0.0F, 17.8F, -8.0F, 0.68F
         )
         .paint(Paint.field(Tango::tailColor));
      rig.extra("tail", Bone.BODY)
         .pivot(0.0F, 10.6F, -6.4F)
         .shape(tail)
         .resolution(1.0F)
         .flatLight(0.3F)
         .outline(LINE, 0.1F)
         .motion(Motion.none().wag(0.0F, 8.0F, 34.0F, 0.55F).idle(2.5F, 0.0F, 0.0F, 0.3F).drag(-10.0F).turn(0.0F, 16.0F).spring(45.0F, 6.0F).bend(1.3F));
   }

   private static int tailColor(float x, float y, float z) {
      float along = y - z * 0.6F;
      float ring = Toon.smooth(0.35F, 0.7F, (float)Math.sin(along * 1.45F));
      int c = Colors.mix(FUR, FUR_DARK, ring * 0.9F);
      return Colors.mix(c, FUR_DARK, Toon.smooth(16.6F, 17.4F, y));
   }

   private static void tail(Rig rig) {
      Shape tail = Shapes.tube(
            0.0F, 8.8F, -2.7F, 0.78F,
            0.0F, 8.3F, -4.4F, 0.82F,
            0.0F, 9.5F, -5.9F, 0.85F,
            0.0F, 12.3F, -6.55F, 0.88F,
            0.0F, 15.2F, -6.25F, 0.88F,
            0.0F, 17.1F, -5.3F, 0.82F,
            0.0F, 17.9F, -4.3F, 0.68F
         )
         .paint(Paint.field(Tango::tailColor));
      rig.extra("tail", Bone.BODY)
         .pivot(0.0F, 8.8F, -2.7F)
         .shape(tail)
         .resolution(1.0F)
         .flatLight(0.3F)
         .outline(LINE, 0.1F)
         .motion(Motion.none().wag(0.0F, 8.0F, 34.0F, 0.55F).idle(2.5F, 0.0F, 0.0F, 0.3F).drag(12.0F).turn(0.0F, 16.0F).spring(45.0F, 6.0F).bend(1.3F));
   }
}
