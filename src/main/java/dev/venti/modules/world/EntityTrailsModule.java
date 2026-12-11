package dev.venti.modules.world;

import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.modules.friends.Friends;
import dev.venti.modules.friends.FriendsModule;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.phys.Vec3;

@Environment(EnvType.CLIENT)
public final class EntityTrailsModule extends Module {
   public static volatile boolean active;
   private static final IntOpenHashSet SEEN = new IntOpenHashSet();
   private static final int MAX_SAMPLES = 400;
   private static final int SUBDIVISIONS = 4;
   private static final double MIN_STEP = 0.02;
   private static final double NEAR_CLIP = 0.75;
   private static final double NEAR_FADE = 2.1;
   private static final double OWN_DROP = 0.2;
   private final BooleanSetting self = this.add("self", new BooleanSetting("Self (Third Person)", true));
   private final BooleanSetting selfFirstPerson = this.add("self-first-person", new BooleanSetting("Self In First Person", false));
   private final BooleanSetting friends = this.add("friends", new BooleanSetting("Friends", true));
   private final BooleanSetting players = this.add("players", new BooleanSetting("Players", false));
   private final BooleanSetting projectiles = this.add("projectiles", new BooleanSetting("Projectiles", true));
   private final NumberSetting length = this.add("length", new NumberSetting("Length (s)", 1.0F, 0.2F, 4.0F).step(0.1F));
   private final NumberSetting width = this.add("width", new NumberSetting("Width", 0.3F, 0.05F, 1.0F).step(0.05F));
   private final ModeSetting colorMode = this.add("color-mode", new ModeSetting("Color Mode", "Accent", "Accent", "Rainbow", "Custom", "Friend Color"));
   private final ColorSetting color = this.add("color", new ColorSetting("Color", 0xFF7AB8FF));
   private final NumberSetting opacity = this.add("opacity", new NumberSetting("Opacity", 70.0F, 10.0F, 100.0F).step(1.0F));
   private final BooleanSetting fade = this.add("fade", new BooleanSetting("Fade", true));
   private final BooleanSetting glow = this.add("glow", new BooleanSetting("Glow", true));
   private final BooleanSetting onlyMoving = this.add("only-moving", new BooleanSetting("Only While Moving", true));
   private final Int2ObjectOpenHashMap<Trail> trails = new Int2ObjectOpenHashMap<>();
   private final List<double[]> path = new ArrayList<>();
   private ClientLevel level;
   private long ticks;
   private Vec3 eye;
   private double time;

   public EntityTrailsModule() {
      super("entity-trails", "Entity Trails", "A smooth fading ribbon behind you, friends, players and projectiles.", ModuleCategory.RENDER);
      this.color.visibleWhen(() -> this.colorMode.is("Custom"));
      this.selfFirstPerson.visibleWhen(this.self::get);
      this.group("Targets/Targets", this.self, this.selfFirstPerson, this.friends, this.players, this.projectiles);
      this.group("Look/Trail", this.length, this.width, this.opacity, this.fade, this.glow, this.onlyMoving);
      this.group("Look/Color", this.colorMode, this.color);
   }

   public static void seen(Entity entity) {
      if (entity != null) {
         SEEN.add(entity.getId());
      }
   }

   @Override
   protected void onEnable() {
      this.trails.clear();
      SEEN.clear();
      active = true;
   }

   @Override
   protected void onDisable() {
      active = false;
      this.trails.clear();
      SEEN.clear();
      this.level = null;
   }

   @Override
   protected void onTick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null) {
         this.trails.clear();
         this.level = null;
         return;
      }

      if (mc.level != this.level) {
         this.trails.clear();
         this.level = mc.level;
      }

      this.ticks++;
      for (Entity entity : mc.level.entitiesForRendering()) {
         Kind kind = this.kind(mc.player, entity);
         if (kind == null) {
            continue;
         }

         Trail trail = this.trails.get(entity.getId());
         if (trail == null) {
            trail = new Trail(entity, kind);
            this.trails.put(entity.getId(), trail);
         }

         trail.kind = kind;
         Vec3 at = anchor(entity, entity.position());
         double[] last = trail.samples.isEmpty() ? null : trail.samples.get(trail.samples.size() - 1);
         boolean moved = last == null || sq(at.x - last[0]) + sq(at.y - last[1]) + sq(at.z - last[2]) > MIN_STEP * MIN_STEP;
         if (moved || !this.onlyMoving.get()) {
            if (!moved && last != null) {
               last[3] = this.ticks;
            } else {
               trail.samples.add(new double[]{at.x, at.y, at.z, this.ticks});
            }
         }

         while (trail.samples.size() > MAX_SAMPLES) {
            trail.samples.remove(0);
         }
      }

      double keep = this.length.get() * 20.0F + 2.0;
      Iterator<Trail> it = this.trails.values().iterator();
      while (it.hasNext()) {
         Trail trail = it.next();
         while (!trail.samples.isEmpty() && this.ticks - trail.samples.get(0)[3] > keep) {
            trail.samples.remove(0);
         }

         boolean gone = trail.entity.isRemoved() || trail.entity.level() != mc.level;
         if (gone && !trail.dead) {
            trail.dead = true;
            trail.deathTick = this.ticks;
         }

         if (trail.samples.isEmpty() && (gone || this.kind(mc.player, trail.entity) == null)) {
            it.remove();
         }
      }
   }

   private Kind kind(LocalPlayer me, Entity entity) {
      if (entity == null || entity.isRemoved()) {
         return null;
      } else if (entity == me) {
         return this.self.get() ? Kind.SELF : null;
      } else if (entity instanceof Player player) {
         if (player.isSpectator()) {
            return null;
         } else if (Friends.isFriend(player)) {
            return this.friends.get() ? Kind.FRIEND : null;
         } else {
            return this.players.get() ? Kind.PLAYER : null;
         }
      } else if (entity instanceof AbstractArrow || entity instanceof ThrowableItemProjectile) {
         return this.projectiles.get() ? Kind.PROJECTILE : null;
      } else {
         return null;
      }
   }

   private static Vec3 anchor(Entity entity, Vec3 pos) {
      double up = entity instanceof Player ? entity.getBbHeight() * 0.42 : entity.getBbHeight() * 0.5;
      return pos.add(0.0, up, 0.0);
   }

   public void render3D(float partialTick) {
      Minecraft mc = Minecraft.getInstance();
      try {
         if (mc.level == null || mc.player == null || this.trails.isEmpty()) {
            return;
         }

         this.eye = Mc.camera().position();
         this.time = System.nanoTime() % 3600000000000L / 1.0E9;
         double head = this.ticks - 1.0 + partialTick;
         double lengthTicks = this.length.get() * 20.0;
         boolean firstPerson = mc.options.getCameraType().isFirstPerson();
         WorldQuads quads = WorldQuads.layer(false);
         for (Trail trail : this.trails.values()) {
            Entity entity = trail.entity;
            boolean alive = !trail.dead;
            boolean ownView = alive && entity == mc.getCameraEntity() && firstPerson;
            if (alive) {
               if (ownView) {
                  if (entity != mc.player || !this.selfFirstPerson.get()) {
                     continue;
                  }
               } else if (!SEEN.contains(entity.getId()) || entity.isInvisibleTo(mc.player)) {
                  continue;
               }

               trail.lastSeen = this.ticks;
            } else if (trail.deathTick - trail.lastSeen > 2L) {
               continue;
            }

            this.buildPath(trail, head, lengthTicks, alive ? anchor(entity, entity.getPosition(partialTick)) : null);
            if (ownView) {
               this.lowerForView(entity.getBbHeight() * OWN_DROP);
               this.trimNearEye();
            }

            if (this.path.size() >= 2) {
               this.drawRibbon(quads, trail, ownView);
            }
         }
      } finally {
         SEEN.clear();
      }
   }

   private void buildPath(Trail trail, double head, double lengthTicks, Vec3 now) {
      this.path.clear();
      List<double[]> raw = new ArrayList<>(trail.samples.size() + 1);
      for (double[] s : trail.samples) {
         if (s[3] <= head - 1.0E-4 || now == null) {
            raw.add(s);
         }
      }

      if (now != null) {
         raw.add(new double[]{now.x, now.y, now.z, head});
      }

      int n = raw.size();
      if (n < 2) {
         return;
      }

      for (int i = 0; i < n - 1; i++) {
         double[] p0 = raw.get(Math.max(0, i - 1));
         double[] p1 = raw.get(i);
         double[] p2 = raw.get(i + 1);
         double[] p3 = raw.get(Math.min(n - 1, i + 2));
         double gap = Math.sqrt(sq(p2[0] - p1[0]) + sq(p2[1] - p1[1]) + sq(p2[2] - p1[2]));
         int steps = gap < 0.25 ? 1 : SUBDIVISIONS;
         for (int k = 0; k < steps; k++) {
            double t = (double)k / steps;
            this.addPoint(catmull(p0, p1, p2, p3, t), Mth.lerp(t, p1[3], p2[3]), head, lengthTicks);
         }
      }

      double[] last = raw.get(n - 1);
      this.addPoint(new double[]{last[0], last[1], last[2]}, last[3], head, lengthTicks);
   }

   private void lowerForView(double drop) {
      for (double[] p : this.path) {
         p[1] -= drop;
      }
   }

   private void trimNearEye() {
      int cut = this.path.size();
      while (cut > 0) {
         double[] p = this.path.get(cut - 1);
         if (distance(p) >= NEAR_CLIP) {
            break;
         }

         cut--;
      }

      if (cut < this.path.size()) {
         if (cut > 0) {
            double[] outer = this.path.get(cut - 1);
            double[] inner = this.path.get(cut);
            double d0 = distance(outer);
            double d1 = distance(inner);
            double k = d0 - d1 < 1.0E-6 ? 0.0 : Mth.clamp((d0 - NEAR_CLIP) / (d0 - d1), 0.0, 1.0);
            double[] edge = new double[]{
               Mth.lerp(k, outer[0], inner[0]), Mth.lerp(k, outer[1], inner[1]), Mth.lerp(k, outer[2], inner[2]), Mth.lerp(k, outer[3], inner[3])
            };
            this.path.subList(cut, this.path.size()).clear();
            this.path.add(edge);
         } else {
            this.path.clear();
         }
      }
   }

   private double distance(double[] p) {
      return Math.sqrt(sq(p[0] - this.eye.x) + sq(p[1] - this.eye.y) + sq(p[2] - this.eye.z));
   }

   private static double nearFade(double distance) {
      double t = Mth.clamp((distance - NEAR_CLIP) / (NEAR_FADE - NEAR_CLIP), 0.0, 1.0);
      return t * t * (3.0 - 2.0 * t);
   }

   private void addPoint(double[] p, double tick, double head, double lengthTicks) {
      double age = (head - tick) / Math.max(1.0, lengthTicks);
      if (age <= 1.0) {
         this.path.add(new double[]{p[0], p[1], p[2], Math.max(0.0, age)});
      }
   }

   private static double[] catmull(double[] p0, double[] p1, double[] p2, double[] p3, double t) {
      double t2 = t * t;
      double t3 = t2 * t;
      double[] out = new double[3];
      for (int i = 0; i < 3; i++) {
         out[i] = 0.5 * (2.0 * p1[i] + (-p0[i] + p2[i]) * t + (2.0 * p0[i] - 5.0 * p1[i] + 4.0 * p2[i] - p3[i]) * t2 + (-p0[i] + 3.0 * p1[i] - 3.0 * p2[i] + p3[i]) * t3);
      }

      return out;
   }

   private void drawRibbon(WorldQuads quads, Trail trail, boolean ownView) {
      int n = this.path.size();
      double[][] left = new double[n][];
      double[][] right = new double[n][];
      float[] alpha = new float[n];
      float base = this.opacity.get() / 100.0F;
      double half = this.width.get() * 0.5 * (trail.kind == Kind.PROJECTILE ? 0.6 : 1.0);
      for (int i = 0; i < n; i++) {
         double[] p = this.path.get(i);
         double[] a = this.path.get(Math.max(0, i - 1));
         double[] b = this.path.get(Math.min(n - 1, i + 1));
         double tx = b[0] - a[0];
         double ty = b[1] - a[1];
         double tz = b[2] - a[2];
         double vx = p[0] - this.eye.x;
         double vy = p[1] - this.eye.y;
         double vz = p[2] - this.eye.z;
         double sx = ty * vz - tz * vy;
         double sy = tz * vx - tx * vz;
         double sz = tx * vy - ty * vx;
         double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
         if (len < 1.0E-9) {
            sx = 0.0;
            sy = 1.0;
            sz = 0.0;
            len = 1.0;
         }

         double age = p[3];
         double taper = this.fade.get() ? 1.0 - 0.8 * age : 1.0;
         double grow = Math.min(1.0, (1.0 - age) * 8.0);
         double w = half * taper * (0.35 + 0.65 * grow) / len;
         left[i] = new double[]{p[0] + sx * w, p[1] + sy * w, p[2] + sz * w};
         right[i] = new double[]{p[0] - sx * w, p[1] - sy * w, p[2] - sz * w};
         double f = this.fade.get() ? Math.pow(1.0 - age, 1.6) : 1.0 - Math.max(0.0, age - 0.85) / 0.15;
         if (ownView) {
            f *= nearFade(Math.sqrt(vx * vx + vy * vy + vz * vz));
         }

         alpha[i] = (float)(base * Mth.clamp(f, 0.0, 1.0));
      }

      if (trail.dead) {
         float k = Mth.clamp(1.0F - (float)(this.ticks - trail.deathTick) / Math.max(1.0F, this.length.get() * 20.0F), 0.0F, 1.0F);
         for (int i = 0; i < n; i++) {
            alpha[i] *= k;
         }
      }

      if (this.glow.get()) {
         for (int i = 0; i < n - 1; i++) {
            double[] p = this.path.get(i);
            double[] q = this.path.get(i + 1);
            int c = this.colorFor(trail, (p[3] + q[3]) * 0.5);
            float a = (alpha[i] + alpha[i + 1]) * 0.5F * 0.28F;
            double[] l0 = widen(p, left[i], 2.2);
            double[] r0 = widen(p, right[i], 2.2);
            double[] l1 = widen(q, left[i + 1], 2.2);
            double[] r1 = widen(q, right[i + 1], 2.2);
            quads.quad(l0[0], l0[1], l0[2], l1[0], l1[1], l1[2], r1[0], r1[1], r1[2], r0[0], r0[1], r0[2], ARGB.multiplyAlpha(c, a));
         }
      }

      for (int i = 0; i < n - 1; i++) {
         double[] p = this.path.get(i);
         double[] q = this.path.get(i + 1);
         int c = this.colorFor(trail, (p[3] + q[3]) * 0.5);
         float a = (alpha[i] + alpha[i + 1]) * 0.5F;
         double[] l0 = left[i];
         double[] r0 = right[i];
         double[] l1 = left[i + 1];
         double[] r1 = right[i + 1];
         quads.quad(l0[0], l0[1], l0[2], l1[0], l1[1], l1[2], r1[0], r1[1], r1[2], r0[0], r0[1], r0[2], ARGB.multiplyAlpha(c, a));
         double[] cl0 = widen(p, l0, 0.3);
         double[] cr0 = widen(p, r0, 0.3);
         double[] cl1 = widen(q, l1, 0.3);
         double[] cr1 = widen(q, r1, 0.3);
         int core = ARGB.srgbLerp(0.6F, c, 0xFFFFFFFF);
         quads.quad(cl0[0], cl0[1], cl0[2], cl1[0], cl1[1], cl1[2], cr1[0], cr1[1], cr1[2], cr0[0], cr0[1], cr0[2], ARGB.multiplyAlpha(core, a * 0.7F));
      }
   }

   private static double[] widen(double[] centre, double[] edge, double k) {
      return new double[]{centre[0] + (edge[0] - centre[0]) * k, centre[1] + (edge[1] - centre[1]) * k, centre[2] + (edge[2] - centre[2]) * k};
   }

   private int colorFor(Trail trail, double age) {
      int base;
      switch (this.colorMode.get()) {
         case "Rainbow" -> {
            double hue = age * 0.6 - this.time * 0.25 + trail.seed;
            return 0xFF000000 | Mth.hsvToRgb((float)(hue - Math.floor(hue)), 0.62F, 1.0F) & 0xFFFFFF;
         }
         case "Custom" -> base = this.color.argb() | 0xFF000000;
         case "Friend Color" -> base = trail.kind == Kind.FRIEND ? FriendsModule.friendColor() | 0xFF000000 : WorldAccent.argb();
         default -> base = WorldAccent.argb();
      }

      return ARGB.srgbLerp((float)Mth.clamp(age, 0.0, 1.0) * 0.2F, base, 0xFFFFFFFF);
   }

   private static double sq(double v) {
      return v * v;
   }

   private enum Kind {
      SELF,
      FRIEND,
      PLAYER,
      PROJECTILE
   }

   private static final class Trail {
      final Entity entity;
      final List<double[]> samples = new ArrayList<>();
      final double seed;
      Kind kind;
      boolean dead;
      long lastSeen = -100L;
      long deathTick;

      Trail(Entity entity, Kind kind) {
         this.entity = entity;
         this.kind = kind;
         this.seed = (entity.getId() * 0.6180339887) % 1.0;
      }
   }
}
