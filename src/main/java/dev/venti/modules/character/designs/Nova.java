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
 * Nova: a little astronaut in a white suit with orange trim, a round helmet whose visor is tinted in the Venti accent
 * violet, and a jetpack. Each nozzle puffs a glowing exhaust cloud while jumping (Motion.scale on the jump envelope) and
 * the backpack antenna springs about.
 */
@Environment(EnvType.CLIENT)
public final class Nova extends CharacterDesign {
   private static final int SUIT = 0xFFF2F4F7;
   private static final int SUIT_SHADE = 0xFFCCD3DD;
   private static final int TRIM = 0xFFF08A3C;
   private static final int ACCENT = 0xFF8B7CF7;
   private static final int VISOR_DARK = 0xFF1E1840;
   private static final int GREY = 0xFF8C94A3;
   private static final int DARK = 0xFF3A3F4A;
   private static final int LINE = 0xFF4A5060;
   private static final float HX = 0.0F;
   private static final float HY = 24.0F;
   private static final float HR = 4.25F;

   public Nova() {
      super("nova", "Nova");
   }

   @Override
   protected void define(Rig rig) {
      rig.scale(1.0F).outline(0xFF2A2E38, 0.12F).occlusion(0.3F);
      body(rig);
      helmet(rig);
      jetpack(rig);
      arms(rig);
      legs(rig);
   }

   private static int suit(float x, float y, float z) {
      return Colors.mix(SUIT, SUIT_SHADE, Toon.smooth(0.0F, -3.0F, z) * 0.55F + Toon.smooth(3.0F, 4.2F, Math.abs(x)) * 0.25F);
   }

   private static void body(Rig rig) {
      Shape torso = Shapes.blend(
            1.0F,
            Shapes.ellipsoid(0.0F, 14.4F, 0.0F, 3.9F, 4.5F, 3.1F),
            Shapes.ellipsoid(0.0F, 10.6F, 0.0F, 3.5F, 2.1F, 2.9F),
            Shapes.capsule(-2.6F, 17.6F, 0.0F, 2.6F, 17.6F, 0.0F, 1.6F)
         )
         .paint(Paint.field(Nova::suit));
      Shape belt = Shapes.torus(0.0F, 11.0F, 0.0F, 3.55F, 0.42F).color(TRIM);
      Shape panel = Shapes.box(0.0F, 15.0F, 2.75F, 1.65F, 1.15F, 0.5F, 0.3F).color(0xFFE1E5EC);
      Shape collar = Shapes.torus(0.0F, 19.3F, 0.0F, 2.7F, 0.6F).color(GREY);
      rig.part(Bone.BODY)
         .pivot(0.0F, 19.5F, 0.0F)
         .shape(Shapes.union(Shapes.blend(0.2F, torso, belt), panel, collar))
         .resolution(1.1F)
         .detail(1.2F)
         .outline(LINE, 0.12F)
         .occlusion(0.3F)
         .flatLight(0.2F)
         .decal(panel());
   }

   private static Decal panel() {
      Toon.Sheet s = new Toon.Sheet(160, 112, 0.0F, 15.0F, 48.0F);
      s.c.fill(Shape2D.box(s.u(-0.55F), s.v(15.35F), s.px(0.85F), s.px(0.5F), 5.0F), 0xFF22283A, 1.0F);
      s.c.fill(Shape2D.box(s.u(-0.55F), s.v(15.35F), s.px(0.85F), s.px(0.5F), 5.0F).outline(3.0F), DARK, 1.0F);
      for (int i = 0; i < 3; i++) {
         s.c.fill(Shape2D.box(s.u(-0.95F + i * 0.4F), s.v(15.25F + (i == 1 ? 0.15F : 0.0F)), s.px(0.12F), s.px(0.18F + i * 0.05F), 1.0F), 0xFF7CF0B0, 1.0F);
      }

      s.ellipse(0.85F, 15.5F, 0.27F, 0.27F, 0xFFE84A4A, 1.0F);
      s.ellipse(0.85F, 14.75F, 0.27F, 0.27F, ACCENT, 1.0F);
      s.c.fill(Shape2D.box(s.u(-0.2F), s.v(14.4F), s.px(1.1F), s.px(0.09F), 2.0F), 0xFF9AA3B2, 1.0F);
      return s.front(3.25F).depth(0.8F, 0.8F).maxAngle(70.0F).glow();
   }

   private static int visor(float x, float y, float z) {
      float t = Toon.smooth(21.6F, 26.6F, y);
      int base = Colors.mix(VISOR_DARK, ACCENT, t * 0.85F);
      float rim = Toon.smooth(2.4F, 3.2F, Math.abs(x)) * 0.35F;
      return Colors.mix(base, VISOR_DARK, rim);
   }

   private static void helmet(Rig rig) {
      Shape shell = Shapes.sphere(HX, HY, 0.0F, HR).intersect(Shapes.above(19.5F)).paint(Paint.field(Nova::suit));
      Shape window = Shapes.extrude(Shape2D.box(0.0F, 23.9F, 3.0F, 2.25F, 1.5F), 3.0F, 0.0F).move(0.0F, 0.0F, 3.4F);
      Shape glass = Shapes.intersect(Shapes.sphere(HX, HY, 0.0F, HR + 0.22F), window).paint(Paint.field(Nova::visor).flatLight(0.6F));
      Shape frame = Shapes.intersect(Shapes.sphere(HX, HY, 0.0F, HR + 0.12F), Shapes.extrude(Shape2D.box(0.0F, 23.9F, 3.45F, 2.7F, 1.8F), 3.0F, 0.0F).move(0.0F, 0.0F, 3.4F)).color(TRIM);
      Shape lamps = Shapes.union(
            Shapes.cylinder(-HR + 0.3F, 24.3F, 0.3F, -HR - 0.45F, 24.3F, 0.3F, 0.75F, 0.2F),
            Shapes.cylinder(HR - 0.3F, 24.3F, 0.3F, HR + 0.45F, 24.3F, 0.3F, 0.75F, 0.2F)
         )
         .color(GREY);
      Shape bulbs = Shapes.union(Shapes.sphere(-HR - 0.45F, 24.3F, 0.3F, 0.42F), Shapes.sphere(HR + 0.45F, 24.3F, 0.3F, 0.42F)).paint(Paint.of(0xFFB9AEFF).glow());
      rig.part(Bone.HEAD)
         .pivot(0.0F, 19.6F, 0.0F)
         .shape(Shapes.union(shell, frame, glass, lamps, bulbs))
         .detail(1.6F)
         .resolution(0.9F)
         .flatLight(0.3F)
         .occlusion(0.2F)
         .outline(LINE, 0.11F)
         .decal(gloss());
   }

   private static Decal gloss() {
      Toon.Sheet s = new Toon.Sheet(224, 160, 0.0F, 23.9F, 36.0F);
      s.curve(-2.3F, 24.1F, -2.0F, 25.6F, -0.6F, 25.75F, 0.32F, 0.12F, 0xCCFFFFFF);
      s.ellipse(-2.25F, 23.4F, 0.18F, 0.25F, 0xBBFFFFFF, 2.0F);
      s.curve(1.3F, 22.6F, 2.1F, 22.85F, 2.45F, 23.6F, 0.12F, 0.05F, 0x88FFFFFF);
      return s.front(4.3F).depth(1.0F, 1.0F).maxAngle(70.0F).flatLight(1.0F).glow();
   }

   private static void jetpack(Rig rig) {
      Shape pack = Shapes.box(0.0F, 15.0F, -3.95F, 2.9F, 3.4F, 1.25F, 0.65F).paint(Paint.of(0xFFDDE2EA).band(TRIM, 0.0F, 17.2F, 0.0F, 0.0F, 1.0F, 0.0F, 0.3F, 0.05F));
      Shape nozzles = Shapes.union(
            Shapes.cone(-1.4F, 11.9F, -4.0F, 0.6F, -1.4F, 10.7F, -4.0F, 0.8F), Shapes.cone(1.4F, 11.9F, -4.0F, 0.6F, 1.4F, 10.7F, -4.0F, 0.8F)
         )
         .color(DARK);
      Shape glow = Shapes.union(
            Shapes.cylinder(-1.4F, 10.75F, -4.0F, -1.4F, 10.6F, -4.0F, 0.55F, 0.05F), Shapes.cylinder(1.4F, 10.75F, -4.0F, 1.4F, 10.6F, -4.0F, 0.55F, 0.05F)
         )
         .paint(Paint.of(0xFFFFB46A).glow());
      Shape straps = Shapes.union(Shapes.box(-2.2F, 17.0F, -1.0F, 0.45F, 0.9F, 2.4F, 0.2F), Shapes.box(2.2F, 17.0F, -1.0F, 0.45F, 0.9F, 2.4F, 0.2F))
         .intersect(Shapes.ellipsoid(0.0F, 14.4F, 0.0F, 4.25F, 4.85F, 3.45F))
         .color(GREY);
      rig.extra("jetpack", Bone.BODY)
         .shape(Shapes.union(pack, nozzles, glow, straps))
         .resolution(0.8F)
         .flatLight(0.2F)
         .outline(LINE, 0.11F)
         .occlusion(0.3F);
      Shape antenna = Shapes.union(Shapes.capsule(2.1F, 18.0F, -4.4F, 2.4F, 21.6F, -4.7F, 0.17F).color(GREY), Shapes.sphere(2.4F, 21.75F, -4.7F, 0.36F).paint(Paint.of(0xFFFF6A5A).glow()));
      rig.extra("antenna", Bone.BODY)
         .pivot(2.1F, 18.2F, -4.4F)
         .shape(antenna)
         .resolution(0.4F)
         .outline(LINE, 0.07F)
         .motion(Motion.hair().idle(2.0F, 0.0F, 3.0F, 0.5F).walk(6.0F, 0.0F, 5.0F, 2.0F).drag(-12.0F).jump(16.0F, 0.0F, 0.0F).spring(60.0F, 4.0F).bend(1.0F));
      Part puff = rig.extra("puff_r", Bone.BODY)
         .pivot(-1.4F, 10.6F, -4.0F)
         .shape(puff(-1.4F))
         .resolution(0.6F)
         .noOutline()
         .occlusion(0.0F)
         .flatLight(1.0F)
         .motion(Motion.none().jump(-8.0F, 0.0F, 0.0F).scale(0.0F, 0.0F, 1.25F));
      rig.extra("puff_l", Bone.BODY).mirrorOf(puff);
   }

   private static Shape puff(float x) {
      Shape flame = Shapes.cone(x, 10.6F, -4.0F, 0.6F, x, 7.4F, -4.1F, 0.2F).paint(Paint.vertical(0xFFFF7A2A, 8.4F, 0xFFFFE9A8, 10.4F).glow());
      Shape cloud = Shapes.blend(
            0.5F,
            Shapes.sphere(x - 0.7F, 6.9F, -4.4F, 0.9F),
            Shapes.sphere(x + 0.7F, 6.8F, -4.2F, 0.85F),
            Shapes.sphere(x + 0.1F, 6.0F, -4.5F, 0.8F),
            Shapes.sphere(x - 0.3F, 5.2F, -4.6F, 0.55F)
         )
         .paint(Paint.vertical(0xFFC9BEFF, 5.2F, 0xFFFFFFFF, 7.6F).glow());
      return Shapes.union(cloud, flame);
   }

   private static void arms(Rig rig) {
      Shape sleeve = Shapes.blend(
            0.45F,
            Shapes.sphere(-4.0F, 17.6F, 0.0F, 1.6F),
            Shapes.cone(-4.15F, 17.3F, 0.0F, 1.45F, -4.6F, 14.6F, 0.2F, 1.35F),
            Shapes.cone(-4.6F, 14.6F, 0.2F, 1.35F, -4.9F, 12.4F, 0.5F, 1.3F)
         )
         .paint(Paint.field(Nova::suit));
      Shape elbowRing = Shapes.torus(0.0F, 0.0F, 0.0F, 1.3F, 0.32F).rotate(5.0F, 0.0F, 10.0F).move(-4.6F, 14.6F, 0.2F).color(TRIM);
      Shape cuff = Shapes.cylinder(-4.9F, 12.6F, 0.5F, -4.95F, 11.7F, 0.6F, 1.38F, 0.3F).color(TRIM);
      Shape glove = Shapes.blend(
            0.3F, Shapes.ellipsoid(-5.0F, 10.8F, 0.7F, 1.05F, 1.2F, 1.05F), Shapes.capsule(-4.4F, 11.2F, 1.2F, -4.25F, 10.7F, 1.5F, 0.36F)
         )
         .color(0xFFD8DDE5);
      Part right = rig.part(Bone.RIGHT_ARM)
         .pivot(-4.0F, 17.6F, 0.0F)
         .grip(-5.05F, 10.1F, 1.0F)
         .shape(Shapes.union(sleeve, elbowRing, Shapes.blend(0.2F, cuff, glove)))
         .resolution(0.95F)
         .flatLight(0.2F)
         .outline(LINE, 0.11F)
         .occlusion(0.3F)
         .swing(0.6F, 40.0F)
         .joint(-4.6F, 14.6F, 0.2F, 0.7F);
      rig.part(Bone.LEFT_ARM).mirrorOf(right);
   }

   private static void legs(Rig rig) {
      Shape leg = Shapes.blend(
            0.5F,
            Shapes.sphere(-1.95F, 9.3F, 0.0F, 1.85F),
            Shapes.cone(-2.0F, 9.0F, 0.0F, 1.75F, -2.05F, 5.6F, 0.2F, 1.6F),
            Shapes.cone(-2.05F, 5.6F, 0.2F, 1.6F, -2.1F, 3.0F, 0.2F, 1.55F)
         )
         .paint(Paint.field(Nova::suit));
      Shape knee = Shapes.torus(-2.05F, 5.6F, 0.2F, 1.55F, 0.34F).color(TRIM);
      Shape boot = Shapes.blend(
            0.45F, Shapes.box(-2.1F, 1.6F, 0.2F, 1.6F, 1.6F, 1.65F, 0.6F), Shapes.ellipsoid(-2.1F, 1.0F, 1.5F, 1.45F, 1.0F, 1.2F)
         )
         .intersect(Shapes.above(0.0F))
         .paint(Paint.of(GREY).band(TRIM, 0.0F, 0.35F, 0.0F, 0.0F, 1.0F, 0.0F, 0.32F, 0.05F));
      Part right = rig.part(Bone.RIGHT_LEG)
         .pivot(-1.95F, 9.8F, 0.0F)
         .shape(Shapes.union(Shapes.blend(0.3F, leg, boot), knee))
         .resolution(1.0F)
         .flatLight(0.2F)
         .outline(LINE, 0.11F)
         .occlusion(0.35F)
         .swing(0.5F, 30.0F)
         .joint(-2.05F, 5.6F, 0.2F, 0.8F);
      rig.part(Bone.LEFT_LEG).mirrorOf(right);
   }
}
