package dev.venti.modules.glow;

import dev.venti.modules.world.WorldQuads;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Player Glow's hitbox outline: the 12 edges of a box as thin camera-facing ribbons with a faint glow, queued on the
 * depth-tested world quads (so they are hidden by blocks like anything else in the world).
 */
final class HitboxLines {
   private static final double NEAR = 0.05;
   private static WorldQuads quads;
   private static double camX;
   private static double camY;
   private static double camZ;
   private static float fx;
   private static float fy;
   private static float fz;
   private static double pixel;

   private HitboxLines() {
   }

   /** {@code pixel}: world size of one screen pixel at distance 1. */
   static void begin(WorldQuads target, Vec3 eye, Matrix4f viewRotation, double pixelAtOne) {
      quads = target;
      camX = eye.x;
      camY = eye.y;
      camZ = eye.z;
      // Row 2 of the view rotation: a world direction's view-space z (negative in front of the camera).
      fx = viewRotation.m02();
      fy = viewRotation.m12();
      fz = viewRotation.m22();
      pixel = pixelAtOne;
   }

   static void box(double x0, double y0, double z0, double x1, double y1, double z1, int argb, float widthPx) {
      int core = 0xF0000000 | argb & 0xFFFFFF;
      int glow = 0x38000000 | argb & 0xFFFFFF;
      for (int pass = 0; pass < 2; pass++) {
         int color = pass == 0 ? glow : core;
         float w = pass == 0 ? widthPx * 3.0F : widthPx;
         // Bottom, top, then the four uprights.
         edge(x0, y0, z0, x1, y0, z0, color, w);
         edge(x1, y0, z0, x1, y0, z1, color, w);
         edge(x1, y0, z1, x0, y0, z1, color, w);
         edge(x0, y0, z1, x0, y0, z0, color, w);
         edge(x0, y1, z0, x1, y1, z0, color, w);
         edge(x1, y1, z0, x1, y1, z1, color, w);
         edge(x1, y1, z1, x0, y1, z1, color, w);
         edge(x0, y1, z1, x0, y1, z0, color, w);
         edge(x0, y0, z0, x0, y1, z0, color, w);
         edge(x1, y0, z0, x1, y1, z0, color, w);
         edge(x1, y0, z1, x1, y1, z1, color, w);
         edge(x0, y0, z1, x0, y1, z1, color, w);
      }
   }

   private static void edge(double ax, double ay, double az, double bx, double by, double bz, int argb, float widthPx) {
      double depthA = -((ax - camX) * fx + (ay - camY) * fy + (az - camZ) * fz);
      double depthB = -((bx - camX) * fx + (by - camY) * fy + (bz - camZ) * fz);
      if (depthA < NEAR && depthB < NEAR) {
         return;
      }

      // Clip the part behind the camera's near plane.
      if (depthA < NEAR) {
         double t = (NEAR - depthA) / (depthB - depthA);
         ax += (bx - ax) * t;
         ay += (by - ay) * t;
         az += (bz - az) * t;
         depthA = NEAR;
      } else if (depthB < NEAR) {
         double t = (NEAR - depthB) / (depthA - depthB);
         bx += (ax - bx) * t;
         by += (ay - by) * t;
         bz += (az - bz) * t;
         depthB = NEAR;
      }

      double ex = bx - ax;
      double ey = by - ay;
      double ez = bz - az;
      double tx = ax - camX;
      double ty = ay - camY;
      double tz = az - camZ;
      // Sideways: perpendicular to the edge and to the line of sight.
      double sx = ty * ez - tz * ey;
      double sy = tz * ex - tx * ez;
      double sz = tx * ey - ty * ex;
      double length = Math.sqrt(sx * sx + sy * sy + sz * sz);
      if (length < 1.0E-9) {
         return;
      }

      double half = widthPx * 0.5 * pixel / length;
      double ka = half * depthA;
      double kb = half * depthB;
      quads.quad(
         ax + sx * ka, ay + sy * ka, az + sz * ka,
         bx + sx * kb, by + sy * kb, bz + sz * kb,
         bx - sx * kb, by - sy * kb, bz - sz * kb,
         ax - sx * ka, ay - sy * ka, az - sz * ka,
         argb
      );
   }
}
