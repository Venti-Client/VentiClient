package dev.venti.modules.chess;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;

final class ChessPieces {
   private static final int CELL = 256;
   private static final java.util.Map<String, Integer> TEXTURES = new java.util.HashMap<>();
   private static final java.util.Set<String> FAILED = new java.util.HashSet<>();

   private ChessPieces() {
   }

   static int texture(String style) {
      Integer id = TEXTURES.get(style);
      if (id == null && !FAILED.contains(style)) {
         try {
            id = upload(render(style));
            TEXTURES.put(style, id);
         } catch (Throwable e) {
            FAILED.add(style);
         }
      }

      return id == null ? 0 : id;
   }

   static float u0(int piece) {
      return piece / 6.0F;
   }

   static float u1(int piece) {
      return (piece + 1) / 6.0F;
   }

   static float v0(int color) {
      return color * 0.5F;
   }

   static float v1(int color) {
      return color * 0.5F + 0.5F;
   }

   private static BufferedImage render(String style) {
      BufferedImage img = new BufferedImage(CELL * 6, CELL * 2, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = img.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      for (int c = 0; c < 2; c++) {
         for (int p = 0; p < 6; p++) {
            Graphics2D cg = (Graphics2D)g.create();
            cg.translate(p * CELL, c * CELL);
            cg.scale(CELL / 100.0, CELL / 100.0);
            draw(cg, p, c == 0, style);
            cg.dispose();
         }
      }

      g.dispose();
      return img;
   }

   private static void draw(Graphics2D g, int piece, boolean white, String style) {
      Color top;
      Color bottom;
      Color ink;
      Color detail;
      int shine;
      Color glow = null;
      float outline = 3.4F;
      switch (style) {
         case "Flat" -> {
            top = white ? new Color(0xF6F6F4) : new Color(0x3E3E40);
            bottom = top;
            ink = white ? new Color(0x2E2E30) : new Color(0x0E0E10);
            detail = white ? new Color(0x2E2E30) : new Color(0xE6E6E6);
            shine = 0;
            outline = 4.2F;
         }
         case "Frost" -> {
            top = white ? new Color(0xFFFFFF) : new Color(0x4C6C8E);
            bottom = white ? new Color(0xB9D6EE) : new Color(0x101E33);
            ink = white ? new Color(0x1C3650) : new Color(0x08111E);
            detail = white ? new Color(0x1C3650) : new Color(0xCFE6FF);
            shine = white ? 110 : 55;
         }
         case "Royal" -> {
            top = white ? new Color(0xFFEFB8) : new Color(0x8C2635);
            bottom = white ? new Color(0xC28E2A) : new Color(0x2A080F);
            ink = white ? new Color(0x4A3410) : new Color(0x120308);
            detail = white ? new Color(0x4A3410) : new Color(0xF0C25A);
            shine = white ? 100 : 45;
         }
         case "Neon" -> {
            top = white ? new Color(0x1A2E3A) : new Color(0x2E1A36);
            bottom = white ? new Color(0x0A141C) : new Color(0x14081A);
            ink = white ? new Color(0x5BE8FF) : new Color(0xFF5BD6);
            detail = ink;
            glow = white ? new Color(0x5BE8FF) : new Color(0xFF5BD6);
            shine = 30;
            outline = 3.0F;
         }
         default -> {
            top = white ? new Color(0xFBF8F1) : new Color(0x4A4541);
            bottom = white ? new Color(0xD9D1C3) : new Color(0x1B1816);
            ink = white ? new Color(0x2B2622) : new Color(0x0B0A09);
            detail = white ? new Color(0x2B2622) : new Color(0xD9D1C3);
            shine = white ? 90 : 40;
         }
      }

      Area shape = shape(piece);
      if (glow != null) {
         for (int i = 4; i >= 1; i--) {
            g.setColor(new Color(glow.getRed(), glow.getGreen(), glow.getBlue(), 26));
            g.setStroke(new BasicStroke(outline + i * 3.0F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(shape);
         }
      } else {
         g.setColor(new Color(0, 0, 0, 60));
         Graphics2D sg = (Graphics2D)g.create();
         sg.translate(1.2, 2.0);
         sg.fill(shape);
         sg.dispose();
      }

      g.setPaint(new GradientPaint(30, 10, top, 70, 92, bottom));
      g.fill(shape);
      if (shine > 0) {
         Graphics2D hl = (Graphics2D)g.create();
         hl.clip(shape);
         hl.setColor(new Color(255, 255, 255, shine));
         hl.fill(new Ellipse2D.Double(18, 6, 34, 70));
         hl.dispose();
      }

      g.setColor(ink);
      g.setStroke(new BasicStroke(outline, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      g.draw(shape);
      g.setColor(detail);
      g.setStroke(new BasicStroke(2.4F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      switch (piece) {
         case 0 -> g.draw(line(36, 70, 64, 70));
         case 1 -> {
            g.fill(new Ellipse2D.Double(34.5, 30.5, 5.5, 5.5));
            g.draw(curve(24, 47, 27, 46, 29, 47));
            g.draw(curve(56, 22, 63, 32, 64, 44));
         }
         case 2 -> {
            g.draw(line(47, 34, 56, 25));
            g.draw(line(37, 66, 63, 66));
         }
         case 3 -> {
            g.draw(line(34, 38, 66, 38));
            g.draw(line(36, 72, 64, 72));
         }
         case 4 -> {
            g.draw(curve(31, 56, 50, 62, 69, 56));
            g.draw(line(38, 72, 62, 72));
         }
         default -> {
            g.draw(curve(31, 56, 50, 62, 69, 56));
            g.draw(line(38, 72, 62, 72));
         }
      }
   }

   private static Shape line(double x0, double y0, double x1, double y1) {
      return new java.awt.geom.Line2D.Double(x0, y0, x1, y1);
   }

   private static Shape curve(double x0, double y0, double cx, double cy, double x1, double y1) {
      return new java.awt.geom.QuadCurve2D.Double(x0, y0, cx, cy, x1, y1);
   }

   private static Area base() {
      Area a = new Area(new RoundRectangle2D.Double(22, 80, 56, 10, 6, 6));
      a.add(new Area(new RoundRectangle2D.Double(28, 74, 44, 9, 4, 4)));
      return a;
   }

   private static Area shape(int piece) {
      Area a = base();
      switch (piece) {
         case 0 -> {
            Path2D body = new Path2D.Double();
            body.moveTo(32, 76);
            body.curveTo(33, 62, 40, 54, 44, 48);
            body.lineTo(56, 48);
            body.curveTo(60, 54, 67, 62, 68, 76);
            body.closePath();
            a.add(new Area(body));
            a.add(new Area(new RoundRectangle2D.Double(38, 42, 24, 8, 6, 6)));
            a.add(new Area(new Ellipse2D.Double(37, 17, 26, 26)));
         }
         case 1 -> {
            Path2D p = new Path2D.Double();
            p.moveTo(32, 76);
            p.curveTo(32, 66, 40, 60, 46, 54);
            p.curveTo(41, 51, 36, 53, 30, 56);
            p.curveTo(25, 58, 19, 55, 19, 49);
            p.curveTo(19, 44, 23, 40, 27, 36);
            p.curveTo(31, 31, 35, 26, 39, 23);
            p.lineTo(40, 13);
            p.lineTo(47, 20);
            p.lineTo(53, 11);
            p.lineTo(56, 21);
            p.curveTo(68, 26, 76, 40, 75, 56);
            p.curveTo(74, 66, 70, 72, 70, 76);
            p.closePath();
            a.add(new Area(p));
         }
         case 2 -> {
            Path2D p = new Path2D.Double();
            p.moveTo(50, 20);
            p.curveTo(62, 28, 68, 40, 66, 50);
            p.curveTo(65, 57, 60, 61, 58, 63);
            p.lineTo(42, 63);
            p.curveTo(40, 61, 35, 57, 34, 50);
            p.curveTo(32, 40, 38, 28, 50, 20);
            p.closePath();
            a.add(new Area(p));
            a.add(new Area(new RoundRectangle2D.Double(36, 62, 28, 7, 5, 5)));
            Path2D foot = new Path2D.Double();
            foot.moveTo(40, 68);
            foot.lineTo(60, 68);
            foot.curveTo(62, 72, 66, 74, 68, 76);
            foot.lineTo(32, 76);
            foot.curveTo(34, 74, 38, 72, 40, 68);
            foot.closePath();
            a.add(new Area(foot));
            a.add(new Area(new Ellipse2D.Double(45, 10, 10, 10)));
         }
         case 3 -> {
            Path2D p = new Path2D.Double();
            p.moveTo(36, 40);
            p.lineTo(64, 40);
            p.lineTo(66, 74);
            p.lineTo(34, 74);
            p.closePath();
            a.add(new Area(p));
            Area top = new Area(new RoundRectangle2D.Double(29, 26, 42, 15, 3, 3));
            top.subtract(new Area(new java.awt.geom.Rectangle2D.Double(39, 24, 6, 8)));
            top.subtract(new Area(new java.awt.geom.Rectangle2D.Double(55, 24, 6, 8)));
            a.add(top);
         }
         case 4 -> {
            Path2D p = new Path2D.Double();
            p.moveTo(28, 74);
            p.curveTo(30, 64, 28, 50, 22, 32);
            p.lineTo(36, 46);
            p.lineTo(40, 26);
            p.lineTo(50, 44);
            p.lineTo(60, 26);
            p.lineTo(64, 46);
            p.lineTo(78, 32);
            p.curveTo(72, 50, 70, 64, 72, 74);
            p.closePath();
            a.add(new Area(p));
            double[][] balls = {{22, 30}, {40, 24}, {60, 24}, {78, 30}, {50, 17}};
            for (double[] b : balls) {
               double r = b[1] == 17 ? 5.5 : 4.5;
               a.add(new Area(new Ellipse2D.Double(b[0] - r, b[1] - r, r * 2, r * 2)));
            }

            Path2D mid = new Path2D.Double();
            mid.moveTo(46, 40);
            mid.lineTo(50, 20);
            mid.lineTo(54, 40);
            mid.closePath();
            a.add(new Area(mid));
         }
         default -> {
            Path2D p = new Path2D.Double();
            p.moveTo(28, 74);
            p.curveTo(29, 64, 24, 52, 20, 44);
            p.curveTo(18, 36, 26, 30, 34, 34);
            p.curveTo(40, 37, 46, 42, 50, 46);
            p.curveTo(54, 42, 60, 37, 66, 34);
            p.curveTo(74, 30, 82, 36, 80, 44);
            p.curveTo(76, 52, 71, 64, 72, 74);
            p.closePath();
            a.add(new Area(p));
            a.add(new Area(new RoundRectangle2D.Double(44, 30, 12, 18, 4, 4)));
            a.add(new Area(new RoundRectangle2D.Double(46.5, 8, 7, 24, 2, 2)));
            a.add(new Area(new RoundRectangle2D.Double(40, 14, 20, 7, 2, 2)));
         }
      }

      return a;
   }

   private static int upload(BufferedImage img) {
      int w = img.getWidth();
      int h = img.getHeight();
      int[] argb = img.getRGB(0, 0, w, h, null, 0, w);
      ByteBuffer buf = BufferUtils.createByteBuffer(w * h * 4);
      for (int v : argb) {
         buf.put((byte)(v >> 16)).put((byte)(v >> 8)).put((byte)v).put((byte)(v >>> 24));
      }

      buf.flip();
      int prevTexture = GL11.glGetInteger(32873);
      int prevUnpack = GL11.glGetInteger(35055);
      int prevAlign = GL11.glGetInteger(3317);
      int prevRow = GL11.glGetInteger(3314);
      int prevSkipPixels = GL11.glGetInteger(3316);
      int prevSkipRows = GL11.glGetInteger(3315);
      try {
         GL15.glBindBuffer(35052, 0);
         GL11.glPixelStorei(3317, 4);
         GL11.glPixelStorei(3314, 0);
         GL11.glPixelStorei(3316, 0);
         GL11.glPixelStorei(3315, 0);
         int id = GL11.glGenTextures();
         GL11.glBindTexture(3553, id);
         GL11.glTexParameteri(3553, 10241, 9987);
         GL11.glTexParameteri(3553, 10240, 9729);
         GL11.glTexParameteri(3553, 10242, 33071);
         GL11.glTexParameteri(3553, 10243, 33071);
         GL11.glTexImage2D(3553, 0, 32856, w, h, 0, 6408, 5121, buf);
         GL30.glGenerateMipmap(3553);
         return id;
      } finally {
         GL11.glBindTexture(3553, prevTexture);
         GL15.glBindBuffer(35052, prevUnpack);
         GL11.glPixelStorei(3317, prevAlign);
         GL11.glPixelStorei(3314, prevRow);
         GL11.glPixelStorei(3316, prevSkipPixels);
         GL11.glPixelStorei(3315, prevSkipRows);
      }
   }
}
