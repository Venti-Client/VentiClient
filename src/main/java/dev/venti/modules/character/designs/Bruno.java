package dev.venti.modules.character.designs;

import dev.venti.modules.character.kit.Bone;
import dev.venti.modules.character.kit.CharacterDesign;
import dev.venti.modules.character.kit.Colors;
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
 * Bruno: a big, round, cheerful gamer in a hoodie, with an over-ear headset and mic and a controller hanging from a
 * lanyard. The hoodie torso has a slight idle bounce (Motion.breathe) and the controller swings on its lanyard.
 */
@Environment(EnvType.CLIENT)
public final class Bruno extends CharacterDesign {
   private static final int SKIN = 0xFFEBB68E;
   private static final int SKIN_LINE = 0xFF9A5E3C;
   private static final int HAIR = 0xFF4E3322;
   private static final int HOODIE = 0xFF3C8E86;
   private static final int HOODIE_DARK = 0xFF2B6C66;
   private static final int RIB = 0xFF33796F;
   private static final int HOODIE_LINE = 0xFF173F3B;
   private static final int PANTS = 0xFF3A3F4A;
   private static final int PANTS_LINE = 0xFF1C1F26;
   private static final int SHOE = 0xFFF4F3EE;
   private static final int ORANGE = 0xFFF28A2E;
   private static final int GEAR = 0xFF2B2D33;
   private static final int GEAR_LINE = 0xFF101114;
   private static final int GLOW = 0xFF6FF0E0;
   private static final int PAD = 0xFFE6E9EE;
   private static final int INK = 0xFF2A1A12;

   public Bruno() {
      super("bruno", "Bruno");
   }

   @Override
   protected void define(Rig rig) {
      rig.scale(1.0F).outline(0xFF1E1A18, 0.12F).occlusion(0.3F);
      body(rig);
      head(rig);
      headset(rig);
      arms(rig);
      legs(rig);
      controller(rig);
   }

   private static int hoodie(float x, float y, float z) {
      // Soft shading along the sides and back, so the big round shape reads.
      float side = Toon.smooth(3.6F, 5.2F, Math.abs(x)) * 0.35F;
      return Colors.mix(HOODIE, HOODIE_DARK, Math.max(side, Toon.smooth(-1.0F, -4.0F, z) * 0.25F));
   }

   private static void body(Rig rig) {
      Shape hips = Shapes.ellipsoid(0.0F, 9.6F, 0.1F, 4.3F, 2.5F, 3.5F).color(PANTS);
      rig.part(Bone.BODY).pivot(0.0F, 20.0F, 0.0F).shape(hips).resolution(1.1F).outline(PANTS_LINE, 0.12F).occlusion(0.35F);
      Shape belly = Shapes.ellipsoid(0.0F, 13.9F, 0.45F, 5.3F, 5.0F, 4.45F);
      Shape chest = Shapes.ellipsoid(0.0F, 18.0F, 0.0F, 4.9F, 3.6F, 3.6F);
      Shape shoulders = Shapes.capsule(-3.5F, 19.5F, -0.1F, 3.5F, 19.5F, -0.1F, 1.7F);
      Shape hood = Shapes.ellipsoid(0.0F, 20.6F, -2.9F, 3.1F, 1.8F, 1.5F);
      Shape skirt = Shapes.ellipsoid(0.0F, 10.9F, 0.3F, 4.7F, 2.2F, 3.9F);
      Shape torso = Shapes.blend(1.4F, belly, chest, shoulders, hood, skirt).paint(Paint.field(Bruno::hoodie));
      Shape hem = Shapes.torus(0.0F, 9.5F, 0.3F, 4.2F, 0.7F).color(RIB);
      Shape pocket = Shapes.intersect(
            Shapes.ellipsoid(0.0F, 13.9F, 0.45F, 5.55F, 5.25F, 4.7F),
            Shapes.extrude(Shape2D.polygon(-2.4F, 13.6F, 2.4F, 13.6F, 3.0F, 10.6F, -3.0F, 10.6F), 3.0F, 0.0F).move(0.0F, 0.0F, 3.0F)
         )
         .color(HOODIE_DARK);
      Shape strings = Shapes.union(
            Shapes.tube(-0.85F, 20.7F, 3.0F, 0.14F, -0.95F, 19.2F, 3.75F, 0.14F, -0.9F, 17.6F, 4.25F, 0.13F),
            Shapes.tube(0.85F, 20.7F, 3.0F, 0.14F, 0.95F, 19.2F, 3.75F, 0.14F, 0.9F, 17.6F, 4.25F, 0.13F),
            Shapes.capsule(-0.9F, 17.6F, 4.25F, -0.9F, 17.0F, 4.35F, 0.2F),
            Shapes.capsule(0.9F, 17.6F, 4.25F, 0.9F, 17.0F, 4.35F, 0.2F)
         )
         .color(0xFFF3EFE6);
      Shape neckline = Shapes.torus(0.0F, 21.0F, 0.2F, 2.3F, 0.45F).color(RIB);
      rig.extra("torso", Bone.BODY)
         .pivot(0.0F, 9.0F, 0.0F)
         .shape(Shapes.union(Shapes.blend(0.25F, torso, pocket), hem, strings, neckline))
         .resolution(1.15F)
         .detail(1.4F)
         .outline(HOODIE_LINE, 0.12F)
         .occlusion(0.3F)
         .flatLight(0.2F)
         .motion(Motion.none().idle(0.0F, 0.0F, 0.0F, 0.9F).breathe(0.028F).scaleAxes(0.35F, 1.0F, 0.35F));
   }

   private static void head(Rig rig) {
      Shape face = Shapes.blend(
            1.0F,
            Shapes.ellipsoid(0.0F, 24.7F, 0.3F, 3.1F, 3.35F, 3.0F),
            Shapes.ellipsoid(0.0F, 23.3F, 0.75F, 3.15F, 2.0F, 2.65F),
            Shapes.sphere(-2.95F, 24.3F, 0.1F, 0.7F),
            Shapes.sphere(2.95F, 24.3F, 0.1F, 0.7F)
         )
         .color(SKIN);
      Shape nose = Shapes.ellipsoid(0.0F, 24.15F, 3.25F, 0.5F, 0.45F, 0.4F).color(0xFFE6A47D);
      Shape hair = Shapes.intersect(
            Shapes.ellipsoid(0.0F, 25.1F, -0.1F, 3.4F, 3.65F, 3.35F),
            Shapes.union(Shapes.above(25.9F), Shapes.plane(0.0F, 25.0F, -0.5F, 0.0F, -0.5F, -1.0F).intersect(Shapes.above(23.2F)))
         )
         .paint(Paint.of(HAIR).noise(0xFF3E281A, 0.35F, 0.35F));
      Shape tuft = Shapes.strand(0.55F, 0.12F, -0.4F, 28.35F, 1.6F, 0.2F, 28.9F, 2.4F, 0.9F, 28.6F, 2.9F).color(HAIR);
      rig.part(Bone.HEAD)
         .pivot(0.0F, 21.4F, 0.0F)
         .shape(Shapes.union(Shapes.blend(0.25F, face, nose), Shapes.blend(0.2F, hair, tuft)))
         .detail(1.5F)
         .flatLight(0.8F)
         .occlusion(0.25F)
         .outline(SKIN_LINE, 0.1F)
         .decal(face());
      rig.extra("neck", Bone.BODY).shape(Shapes.capsule(0.0F, 19.5F, 0.0F, 0.0F, 22.0F, 0.2F, 1.7F).color(SKIN)).outline(SKIN_LINE, 0.08F);
   }

   private static Decal face() {
      Toon.Sheet s = new Toon.Sheet(288, 224, 0.0F, 24.0F, 48.0F);
      for (int side = -1; side <= 1; side += 2) {
         s.eye(side * 1.15F, 24.95F, 0.42F, 0.55F, 0xFF7A4A28, 0xFF3A2112, 0.5F, 0.5F, INK);
         s.curve(side * 0.55F, 25.95F, side * 1.15F, 26.45F, side * 1.85F, 26.05F, 0.2F, 0.13F, HAIR);
         s.ellipse(side * 2.0F, 23.65F, 0.6F, 0.35F, 0x55F06A5A, 8.0F);
      }

      // Big open grin: dark mouth, top teeth and a tongue.
      Shape2D mouth = Shape2D.path(s.px(0.06F), s.px(0.06F), s.u(-1.25F), s.v(23.3F), s.u(0.0F), s.v(23.25F), s.u(1.25F), s.v(23.3F))
         .union(Shape2D.ellipse(s.u(0.0F), s.v(23.3F), s.px(1.25F), s.px(0.95F)).intersect(Shape2D.box(s.u(0.0F), s.v(22.6F), s.px(1.4F), s.px(0.7F), 0.0F)));
      s.c.fill(mouth, 0xFF5E1F1F, 1.0F);
      s.c.fill(Shape2D.ellipse(s.u(0.0F), s.v(22.6F), s.px(0.6F), s.px(0.32F)).intersect(mouth), 0xFFE8737A, 1.0F);
      s.c.fill(Shape2D.box(s.u(0.0F), s.v(23.18F), s.px(0.95F), s.px(0.13F), 2.0F).intersect(mouth), 0xFFFFFFFF, 1.0F);
      s.c.fill(mouth.outline(s.px(0.07F)), INK, 1.0F);
      return s.front(3.0F).depth(2.4F, 2.4F).maxAngle(75.0F).flatLight(1.0F).occlusion(0.3F);
   }

   private static void headset(Rig rig) {
      Shape band = Shapes.torus(0.0F, 0.0F, 0.0F, 3.55F, 0.36F).rotate(90.0F, 0.0F, 0.0F).move(0.0F, 25.5F, 0.0F).intersect(Shapes.above(24.9F));
      Shape pad = Shapes.capsule(-1.4F, 29.0F, 0.0F, 1.4F, 29.0F, 0.0F, 0.42F).intersect(Shapes.above(28.6F));
      Shape cups = Shapes.union(
         Shapes.cylinder(-2.85F, 24.3F, 0.1F, -4.15F, 24.3F, 0.1F, 1.4F, 0.35F),
         Shapes.cylinder(2.85F, 24.3F, 0.1F, 4.15F, 24.3F, 0.1F, 1.4F, 0.35F)
      );
      Shape lights = Shapes.union(
            Shapes.torus(0.0F, 0.0F, 0.0F, 0.78F, 0.13F).rotate(0.0F, 0.0F, 90.0F).move(-4.18F, 24.3F, 0.1F),
            Shapes.torus(0.0F, 0.0F, 0.0F, 0.78F, 0.13F).rotate(0.0F, 0.0F, 90.0F).move(4.18F, 24.3F, 0.1F)
         )
         .paint(Paint.of(GLOW).glow());
      Shape boom = Shapes.tube(3.7F, 23.6F, 1.0F, 0.15F, 3.3F, 22.7F, 2.3F, 0.14F, 2.3F, 22.4F, 3.25F, 0.13F, 1.5F, 22.45F, 3.55F, 0.12F).color(GEAR);
      Shape foam = Shapes.sphere(1.25F, 22.5F, 3.62F, 0.42F).color(0xFF3A3D45);
      rig.extra("headset", Bone.HEAD)
         .shape(Shapes.union(Shapes.blend(0.2F, band, pad).color(GEAR), cups.color(GEAR), lights, boom, foam))
         .resolution(0.55F)
         .detail(1.1F)
         .flatLight(0.3F)
         .outline(GEAR_LINE, 0.09F);
   }

   private static void arms(Rig rig) {
      Shape sleeve = Shapes.blend(
            0.5F,
            Shapes.sphere(-4.55F, 19.1F, 0.0F, 1.8F),
            Shapes.cone(-4.7F, 18.8F, 0.0F, 1.7F, -5.4F, 15.6F, 0.2F, 1.55F),
            Shapes.cone(-5.4F, 15.6F, 0.2F, 1.55F, -5.75F, 12.9F, 0.6F, 1.45F)
         )
         .paint(Paint.field(Bruno::hoodie));
      Shape cuff = Shapes.cylinder(-5.75F, 13.1F, 0.6F, -5.8F, 12.2F, 0.7F, 1.35F, 0.3F).color(RIB);
      Shape hand = Shapes.blend(
            0.3F, Shapes.ellipsoid(-5.85F, 11.1F, 0.8F, 1.05F, 1.2F, 1.05F), Shapes.capsule(-5.25F, 11.6F, 1.35F, -5.1F, 11.1F, 1.65F, 0.35F)
         )
         .color(SKIN);
      Part right = rig.part(Bone.RIGHT_ARM)
         .pivot(-4.55F, 19.1F, 0.0F)
         .grip(-5.9F, 10.4F, 1.0F)
         .shape(Shapes.union(Shapes.blend(0.2F, sleeve, cuff), hand))
         .resolution(1.0F)
         .flatLight(0.2F)
         .outline(HOODIE_LINE, 0.12F)
         .occlusion(0.3F)
         .swing(0.6F, 40.0F)
         .joint(-5.4F, 15.6F, 0.2F, 0.7F);
      rig.part(Bone.LEFT_ARM).mirrorOf(right);
   }

   private static void legs(Rig rig) {
      Shape leg = Shapes.blend(
            0.6F,
            Shapes.sphere(-2.2F, 8.3F, 0.1F, 2.1F),
            Shapes.cone(-2.25F, 8.0F, 0.1F, 2.0F, -2.35F, 3.6F, 0.2F, 1.65F),
            Shapes.cone(-2.35F, 3.6F, 0.2F, 1.65F, -2.4F, 2.0F, 0.2F, 1.5F)
         )
         .color(PANTS);
      Shape sole = Shapes.box(-2.4F, 0.4F, 0.6F, 1.55F, 0.4F, 2.2F, 0.35F).intersect(Shapes.above(0.0F)).paint(Paint.of(SHOE).band(ORANGE, 0.0F, 0.52F, 0.0F, 0.0F, 1.0F, 0.0F, 0.1F, 0.04F));
      Shape upper = Shapes.blend(0.5F, Shapes.ellipsoid(-2.4F, 1.25F, 1.3F, 1.4F, 0.85F, 1.45F), Shapes.ellipsoid(-2.4F, 1.6F, -0.4F, 1.5F, 1.25F, 1.2F)).color(SHOE);
      Shape collar = Shapes.torus(-2.4F, 2.55F, -0.3F, 1.2F, 0.32F).color(ORANGE);
      Part right = rig.part(Bone.RIGHT_LEG)
         .pivot(-2.2F, 8.6F, 0.0F)
         .shape(Shapes.union(leg, Shapes.blend(0.25F, sole, upper), collar))
         .resolution(1.0F)
         .outline(PANTS_LINE, 0.12F)
         .occlusion(0.35F)
         .swing(0.5F, 30.0F)
         .joint(-2.35F, 4.6F, 0.2F, 0.8F);
      rig.part(Bone.LEFT_LEG).mirrorOf(right);
   }

   private static void controller(Rig rig) {
      float cy = 15.5F;
      float cz = 5.35F;
      Shape shell = Shapes.blend(
            0.45F,
            Shapes.box(0.0F, cy + 0.15F, cz, 1.25F, 0.55F, 0.42F, 0.3F),
            Shapes.ellipsoid(-1.35F, cy - 0.35F, cz, 0.78F, 1.05F, 0.5F).rotate(0.0F, 0.0F, -20.0F, -1.35F, cy - 0.35F, cz),
            Shapes.ellipsoid(1.35F, cy - 0.35F, cz, 0.78F, 1.05F, 0.5F).rotate(0.0F, 0.0F, 20.0F, 1.35F, cy - 0.35F, cz)
         )
         .color(PAD);
      Shape sticks = Shapes.union(
            Shapes.cylinder(-0.55F, cy - 0.25F, cz + 0.3F, -0.55F, cy - 0.25F, cz + 0.62F, 0.26F, 0.08F),
            Shapes.cylinder(0.55F, cy - 0.25F, cz + 0.3F, 0.55F, cy - 0.25F, cz + 0.62F, 0.26F, 0.08F)
         )
         .color(GEAR);
      Shape dpad = Shapes.union(
            Shapes.box(-1.35F, cy + 0.15F, cz + 0.42F, 0.42F, 0.13F, 0.08F, 0.03F), Shapes.box(-1.35F, cy + 0.15F, cz + 0.42F, 0.13F, 0.42F, 0.08F, 0.03F)
         )
         .color(GEAR);
      Shape buttons = Shapes.union(
            Shapes.sphere(1.15F, cy + 0.0F, cz + 0.38F, 0.2F).color(ORANGE),
            Shapes.sphere(1.6F, cy + 0.35F, cz + 0.38F, 0.2F).color(0xFF57C7E6)
         );
      Shape strap = Shapes.union(
            Shapes.tube(-1.55F, 20.9F, 2.75F, 0.13F, -1.2F, 19.0F, 4.0F, 0.12F, -0.55F, 16.4F, 5.2F, 0.12F),
            Shapes.tube(1.55F, 20.9F, 2.75F, 0.13F, 1.2F, 19.0F, 4.0F, 0.12F, 0.55F, 16.4F, 5.2F, 0.12F)
         )
         .color(ORANGE);
      Shape pad = Shapes.union(shell, sticks, dpad, buttons).rotate(-12.0F, 0.0F, 0.0F, 0.0F, cy, cz);
      rig.extra("controller", Bone.BODY)
         .pivot(0.0F, 20.9F, 2.8F)
         .shape(Shapes.union(pad, strap))
         .resolution(0.45F)
         .detail(1.0F)
         .flatLight(0.4F)
         .outline(GEAR_LINE, 0.08F)
         .motion(Motion.none().rest(-2.0F, 0.0F, 0.0F).idle(1.0F, 0.0F, 2.5F, 0.45F).walk(-4.0F, 0.0F, 5.0F, 1.0F).drag(-4.0F).jump(-10.0F, 0.0F, 0.0F).spring(40.0F, 5.0F).limit(25.0F));
   }
}
