package dev.venti.modules.character.designs;

import dev.venti.modules.character.kit.Bone;
import dev.venti.modules.character.kit.CharacterDesign;
import dev.venti.modules.character.kit.Colors;
import dev.venti.modules.character.kit.Motion;
import dev.venti.modules.character.kit.Paint;
import dev.venti.modules.character.kit.Part;
import dev.venti.modules.character.kit.Rig;
import dev.venti.modules.character.kit.Shape2D;
import dev.venti.modules.character.kit.Shape;
import dev.venti.modules.character.kit.Shapes;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * Puffpaw: a round, spotted pufferfish on two long skinny legs in chunky high-tops, with tiny fins for arms. The legs
 * take long goofy strides while the body bobs (Motion.step); sprinting puffs the body up and pushes the spikes out
 * (Motion.sprint, easing back down when you stop), and the fins flap while jumping (Motion.flap).
 */
@Environment(EnvType.CLIENT)
public final class Puffpaw extends CharacterDesign {
   private static final int YELLOW = 0xFFFFD54F;
   private static final int ORANGE = 0xFFFFA42B;
   private static final int BELLY = 0xFFFFF4CC;
   private static final int SPOT = 0xFFD8691C;
   private static final int SPIKE = 0xFFFFF0C0;
   private static final int LIPS = 0xFFFF7F6A;
   private static final int SHOE = 0xFF8E24AA;
   private static final int WHITE = 0xFFFFFFFF;
   private static final int LINE = 0xFF6A3008;
   private static final int INK = 0xFF1A1208;
   private static final float CY = 18.6F;
   private static final float CZ = 0.3F;
   private static final float RX = 5.0F;
   private static final float RY = 4.7F;
   private static final float RZ = 5.2F;

   public Puffpaw() {
      super("puffpaw", "Puffpaw");
   }

   @Override
   protected void define(Rig rig) {
      rig.scale(1.0F).outline(0xFF4A2205, 0.12F).occlusion(0.3F);
      Part body = body(rig);
      spikes(rig, body);
      fins(rig);
      legs(rig);
   }

   private static int skin(float x, float y, float z) {
      int c = Colors.mix(ORANGE, YELLOW, Toon.smooth(CY - 2.5F, CY + 2.5F, y));
      c = Colors.mix(c, BELLY, Toon.smooth(CY - 1.2F, CY - 3.4F, y));
      float n = (float)(Math.sin(x * 1.35F + 0.4F) * Math.sin(y * 1.35F + 1.3F) * Math.sin(z * 1.35F + 2.1F));
      float spots = Toon.smooth(0.42F, 0.55F, Math.abs(n)) * Toon.smooth(CY - 1.0F, CY + 0.5F, y);
      return Colors.mix(c, SPOT, spots * 0.9F);
   }

   private static Part body(Rig rig) {
      Shape fish = Shapes.ellipsoid(0.0F, CY, CZ, RX, RY, RZ).paint(Paint.field(Puffpaw::skin));
      Shape lips = Shapes.torus(0.0F, 0.0F, 0.0F, 0.6F, 0.32F).rotate(90.0F, 0.0F, 0.0F).move(0.0F, CY - 1.0F, CZ + RZ - 0.15F).color(LIPS);
      Shape eyes = Shapes.union(Shapes.sphere(-2.35F, CY + 1.4F, CZ + 3.7F, 1.4F), Shapes.sphere(2.35F, CY + 1.4F, CZ + 3.7F, 1.4F)).color(WHITE);
      Shape pupils = Shapes.union(
            Shapes.ellipsoid(-2.25F, CY + 1.25F, CZ + 5.0F, 0.7F, 0.8F, 0.3F), Shapes.ellipsoid(2.25F, CY + 1.25F, CZ + 5.0F, 0.7F, 0.8F, 0.3F)
         )
         .color(INK);
      Shape glints = Shapes.union(Shapes.sphere(-2.05F, CY + 1.55F, CZ + 5.2F, 0.22F), Shapes.sphere(2.45F, CY + 1.55F, CZ + 5.2F, 0.22F)).color(WHITE);
      Shape top = Shapes.extrude(Shape2D.polygon(-2.0F, 0.0F, 2.6F, 0.0F, -0.6F, 1.9F), 0.18F, 0.12F)
         .rotate(0.0F, 90.0F, 0.0F)
         .move(0.0F, CY + RY - 0.5F, CZ - 0.6F)
         .color(ORANGE);
      Part body = rig.extra("fish", Bone.BODY)
         .pivot(0.0F, CY - RY + 0.2F, CZ)
         .shape(Shapes.union(fish, lips, eyes, pupils, glints, top))
         .detail(1.6F)
         .resolution(1.0F)
         .flatLight(0.35F)
         .occlusion(0.25F)
         .outline(LINE, 0.11F)
         .motion(Motion.none().walk(4.0F, 0.0F, 3.0F, 1.0F).walkPhase(90.0F).step(0.045F).sprint(0.3F).spring(60.0F, 7.0F));
      rig.part(Bone.BODY).pivot(0.0F, 16.0F, 0.0F).shape(Shapes.ellipsoid(0.0F, CY - RY + 0.6F, CZ, 2.4F, 0.9F, 2.2F).color(ORANGE)).outline(LINE, 0.1F);
      Shape tail = Shapes.extrude(Shape2D.polygon(0.0F, 0.0F, -3.2F, 2.4F, -2.6F, 0.0F, -3.2F, -2.4F), 0.2F, 0.15F)
         .rotate(0.0F, 90.0F, 0.0F)
         .move(0.0F, CY, CZ - RZ + 0.6F)
         .paint(Paint.vertical(ORANGE, CY - 2.0F, YELLOW, CY + 2.0F));
      rig.extra("tailfin", body)
         .pivot(0.0F, CY, CZ - RZ + 0.6F)
         .shape(tail)
         .resolution(0.5F)
         .flatLight(0.4F)
         .outline(LINE, 0.09F)
         .motion(Motion.none().wag(0.0F, 18.0F, 0.0F, 0.9F).spring(80.0F, 8.0F));
      return body;
   }

   private static void spikes(Rig rig, Part body) {
      List<Shape> list = new ArrayList<>();
      int n = 58;
      double golden = Math.PI * (3.0 - Math.sqrt(5.0));
      for (int i = 0; i < n; i++) {
         double y = 1.0 - 2.0 * (i + 0.5) / n;
         double r = Math.sqrt(1.0 - y * y);
         double a = golden * i;
         float dx = (float)(Math.cos(a) * r);
         float dy = (float)y;
         float dz = (float)(Math.sin(a) * r);
         boolean face = dz > 0.55F && dy > -0.55F && dy < 0.75F;
         if (face || dy < -0.55F) {
            continue;
         }

         list.add(Shapes.cone(dx * RX * 0.84F, CY + dy * RY * 0.84F, CZ + dz * RZ * 0.84F, 0.42F, dx * (RX + 1.25F), CY + dy * (RY + 1.25F), CZ + dz * (RZ + 1.25F), 0.04F));
      }

      rig.extra("spikes", body)
         .pivot(0.0F, CY, CZ)
         .shape(Shapes.union(list.toArray(new Shape[0])).paint(Paint.vertical(SPOT, CY - 3.0F, SPIKE, CY + 5.0F)))
         .resolution(0.45F)
         .detail(1.2F)
         .flatLight(0.4F)
         .outline(LINE, 0.06F)
         .motion(Motion.none().sprint(0.14F));
   }

   private static void fins(Rig rig) {
      Part right = rig.part(Bone.RIGHT_ARM)
         .pivot(-4.6F, CY - 0.6F, CZ + 0.8F)
         .grip(-5.4F, CY - 2.2F, CZ + 1.2F)
         .shape(Shapes.sphere(-4.6F, CY - 0.6F, CZ + 0.8F, 0.6F).color(ORANGE))
         .resolution(0.5F)
         .outline(LINE, 0.08F)
         .swing(0.3F, 15.0F);
      rig.part(Bone.LEFT_ARM).mirrorOf(right);
      Shape fin = Shapes.extrude(Shape2D.blend(0.3F, Shape2D.ellipse(0.0F, -1.7F, 1.3F, 2.0F), Shape2D.circle(0.0F, 0.0F, 0.7F)), 0.2F, 0.12F)
         .rotate(0.0F, 90.0F, 0.0F)
         .rotate(0.0F, 0.0F, -28.0F)
         .move(-4.95F, CY - 0.6F, CZ + 0.8F)
         .paint(Paint.vertical(ORANGE, CY - 3.0F, YELLOW, CY));
      Part flap = rig.extra("fin_r", Bone.RIGHT_ARM)
         .pivot(-4.7F, CY - 0.6F, CZ + 0.8F)
         .shape(fin)
         .resolution(0.45F)
         .flatLight(0.4F)
         .outline(LINE, 0.08F)
         .motion(Motion.none().idle(0.0F, 8.0F, 6.0F, 1.2F).flap(0.0F, 70.0F, 4.0F).jump(0.0F, 0.0F, 22.0F).spring(170.0F, 6.0F));
      rig.extra("fin_l", Bone.LEFT_ARM).mirrorOf(flap);
   }

   private static void legs(Rig rig) {
      Shape leg = Shapes.union(
            Shapes.capsule(-1.6F, 14.4F, 0.0F, -1.65F, 8.4F, 0.15F, 0.52F), Shapes.capsule(-1.65F, 8.4F, 0.15F, -1.7F, 3.2F, 0.15F, 0.5F)
         )
         .color(YELLOW);
      Shape sock = Shapes.cylinder(-1.7F, 4.4F, 0.15F, -1.7F, 3.2F, 0.15F, 0.68F, 0.15F).paint(Paint.of(WHITE).band(0xFFFF5252, 0.0F, 4.0F, 0.0F, 0.0F, 1.0F, 0.0F, 0.12F, 0.03F));
      Shape sole = Shapes.box(-1.7F, 0.35F, 0.8F, 1.3F, 0.35F, 2.05F, 0.3F).intersect(Shapes.above(0.0F)).color(WHITE);
      Shape toe = Shapes.ellipsoid(-1.7F, 1.05F, 1.6F, 1.2F, 0.8F, 1.35F).color(WHITE);
      Shape upper = Shapes.blend(0.4F, Shapes.ellipsoid(-1.7F, 1.3F, 0.5F, 1.25F, 1.05F, 1.5F), Shapes.cylinder(-1.7F, 1.0F, 0.1F, -1.7F, 3.3F, 0.1F, 1.1F, 0.35F)).color(SHOE);
      Shape stripe = Shapes.torus(-1.7F, 3.05F, 0.1F, 1.1F, 0.18F).color(0xFF00E5C8);
      Part right = rig.part(Bone.RIGHT_LEG)
         .pivot(-1.6F, 14.4F, 0.0F)
         .shape(Shapes.union(leg, sock, Shapes.blend(0.2F, Shapes.union(sole, toe), upper), stripe))
         .resolution(0.6F)
         .flatLight(0.3F)
         .outline(LINE, 0.1F)
         .occlusion(0.3F)
         .swing(1.15F, 62.0F)
         .joint(-1.65F, 8.4F, 0.15F, 0.6F);
      rig.part(Bone.LEFT_LEG).mirrorOf(right);
   }
}
