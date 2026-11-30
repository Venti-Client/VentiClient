package dev.venti.modules.sky;

import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.StringSetting;
import dev.venti.gui.Theme;
import dev.venti.gui.image.PictureFrames;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.spotify.sky.SkyCanvas;
import dev.venti.modules.spotify.sky.SkyTexture;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;

/** Replaces the overworld sky with a picture or animated GIF wrapped around the whole sky. */
public final class CustomSkyModule extends Module {
   private static final int MAX_SIDE = 2048;
   private static final int MAX_FRAMES = 120;
   private static final String OFF = "Off";
   private static final String CROSS_FADE = "Cross-Fade";
   private static final String MIRROR = "Mirror";
   private static final String STRETCH = "Stretch";
   private static final String KEEP_ASPECT = "Keep Aspect";
   /** The dome's rim, a little below the horizon (elevation in radians). */
   private static final float DOME_RIM = (0.72F - 0.95F) * (float)(Math.PI / 3.0);
   private static final float HALF_PI = (float)(Math.PI / 2.0);
   private static final float DEGREE = (float)(Math.PI / 180.0);
   private final StringSetting image = this.add("image", new StringSetting("Sky Image", "").files(Theme.IMAGE_TYPES));
   private final ModeSetting mapping = this.add("mapping", new ModeSetting("Mapping", "Dome", "Dome", "Full Sphere"));
   private final NumberSetting repeat = this.add("repeat", new NumberSetting("Repeat Around", 1.0F, 1.0F, 8.0F).step(1.0F));
   private final ModeSetting seam = this.add("seamless-wrap", new ModeSetting("Seamless Wrap", CROSS_FADE, OFF, CROSS_FADE, MIRROR));
   private final ModeSetting fit = this.add("fit", new ModeSetting("Fit", STRETCH, STRETCH, KEEP_ASPECT));
   private final NumberSetting horizonFade = this.add("horizon-fade", new NumberSetting("Horizon Fade", 12.0F, 0.0F, 45.0F).step(1.0F));
   private final NumberSetting poleFade = this.add("pole-fade", new NumberSetting("Pole Fade", 20.0F, 0.0F, 45.0F).step(1.0F));
   private final NumberSetting spin = this.add("spin", new NumberSetting("Spin Speed", 0.0F, 0.0F, 10.0F).step(0.1F));
   private final NumberSetting opacity = this.add("opacity", new NumberSetting("Opacity", 1.0F, 0.1F, 1.0F).step(0.05F));
   private final BooleanSetting darkenAtNight = this.add("darken-at-night", new BooleanSetting("Darken At Night", true));
   private final BooleanSetting hideSunMoon = this.add("hide-sun-moon", new BooleanSetting("Hide Sun And Moon", false));
   private final BooleanSetting hideStars = this.add("hide-stars", new BooleanSetting("Hide Stars", true));
   private final BooleanSetting hideSunset = this.add("hide-sunset", new BooleanSetting("Hide Sunset Glow", true));
   private final BooleanSetting gifSpeedSync = this.add("gif-speed", new BooleanSetting("Play GIF", true));
   private final List<SkyTexture> frames = new ArrayList<>();
   private final List<Integer> delays = new ArrayList<>();
   /** Per frame: the average colour of the picture's top rows and of its bottom rows (for the pole caps). */
   private final List<int[]> edgeColors = new ArrayList<>();
   private SkyCanvas canvas;
   private String loaded = "";
   private CompletableFuture<List<PictureFrames.Frame>> loading;
   private long animationStart;
   private boolean failed;

   public CustomSkyModule() {
      super("custom-sky", "Custom Sky", "Sets the sky to any picture or animated GIF you choose.", ModuleCategory.RENDER);
      this.repeat.visibleWhen(() -> !this.image.get().isBlank());
      this.seam.visibleWhen(() -> !this.image.get().isBlank());
      this.fit.visibleWhen(() -> !this.image.get().isBlank());
      this.image.onChange(() -> this.failed = false);
   }

   public static CustomSkyModule active() {
      CustomSkyModule module = Modules.get(CustomSkyModule.class);
      return module != null && module.isEnabled() && !module.image.get().isBlank() ? module : null;
   }

   public boolean hideSunMoon() {
      return this.hideSunMoon.get();
   }

   public boolean hideStars() {
      return this.hideStars.get();
   }

   public boolean hideSunset() {
      return this.hideSunset.get();
   }

   @Override
   protected void onDisable() {
      this.release();
   }

   /**
    * Called in place of the vanilla sky dome (after the sky is cleared to the fog colour, before the sunset glow, sun,
    * moon and stars, which draw on top); draws nothing (and returns false) until the picture is ready.
    */
   public boolean render(float tickDelta) {
      SkyTexture texture = this.currentFrame();
      if (texture == null) {
         return false;
      } else {
         if (this.canvas == null) {
            this.canvas = new SkyCanvas();
         }

         float seconds = (System.nanoTime() % 3_600_000_000_000L) / 1.0E9F;
         float offset = this.spin.get() * seconds / 360.0F % 1.0F;
         boolean dome = this.mapping.is("Dome");
         float light = this.darkenAtNight.get() ? daylight(Minecraft.getInstance().level, tickDelta) : 1.0F;
         int shade = Math.round(light * 255.0F);
         int color = shade << 16 | shade << 8 | shade;
         SkyCanvas.Seam seam = this.seam.is(MIRROR) ? SkyCanvas.Seam.MIRROR : this.seam.is(CROSS_FADE) ? SkyCanvas.Seam.CROSS_FADE : SkyCanvas.Seam.OFF;
         int copies = SkyCanvas.copies(Math.round(this.repeat.get()), seam);
         float skyBottom = dome ? DOME_RIM : -HALF_PI;
         float top = HALF_PI;
         float bottom = skyBottom;
         float t0 = 0.0F;
         float t1 = 1.0F;
         if (this.fit.is(KEEP_ASPECT)) {
            // The picture's angular height follows from its width around the horizon; whatever doesn't fit is
            // cropped evenly from top and bottom, and any sky left above it is filled by the pole colour.
            float width = (float)(Math.PI * 2.0) / copies * SkyCanvas.shownWidth(seam);
            float height = width * texture.height() / Math.max(1, texture.width());
            float span = dome ? HALF_PI - skyBottom : (float)Math.PI;
            if (height > span) {
               t0 = (1.0F - span / height) * 0.5F;
               t1 = 1.0F - t0;
            } else if (dome) {
               top = skyBottom + height;
            } else {
               top = height * 0.5F;
               bottom = -top;
            }
         }

         // A short picture (Keep Aspect with many copies) would fade away entirely, so no fade takes more than a
         // quarter of its height.
         float fadeLimit = (top - bottom) * 0.25F;
         float horizonFade = Math.min(this.horizonFade.get() * DEGREE, fadeLimit);
         float poleFade = Math.min(this.poleFade.get() * DEGREE, fadeLimit);
         int[] edges = this.edgeColors.get(Math.max(0, this.frames.indexOf(texture)));
         this.canvas.wrap(
            texture,
            copies,
            offset,
            seam,
            top,
            bottom,
            t0,
            t1,
            skyBottom,
            dome,
            horizonFade,
            poleFade,
            color,
            edges[0],
            edges[1]
         );
         this.canvas.flush(this.opacity.get());
         return true;
      }
   }

   private SkyTexture currentFrame() {
      String wanted = this.image.get();
      if (!wanted.equals(this.loaded)) {
         this.release();
         this.loaded = wanted;
         if (!wanted.isBlank() && !this.failed) {
            this.loading = CompletableFuture.supplyAsync(() -> {
               try {
                  return PictureFrames.load(wanted, MAX_SIDE, MAX_FRAMES);
               } catch (Exception e) {
                  throw new RuntimeException(e);
               }
            });
         }
      }

      if (this.loading != null && this.loading.isDone()) {
         try {
            List<PictureFrames.Frame> decoded = this.loading.join();
            for (int i = 0; i < decoded.size(); i++) {
               PictureFrames.Frame frame = decoded.get(i);
               this.frames.add(SkyTexture.upload("custom_sky_" + i, frame.width(), frame.height(), frame.argb()));
               this.delays.add(frame.delayMs());
               this.edgeColors.add(new int[]{averageRows(frame, true), averageRows(frame, false)});
            }

            this.animationStart = System.currentTimeMillis();
         } catch (RuntimeException e) {
            this.failed = true;
            LOGGER.warn("[Venti] Custom Sky could not load {}", this.loaded, e);
            this.chat(Component.literal("couldn't load " + this.loaded).withStyle(ChatFormatting.RED));
         }

         this.loading = null;
      }

      if (this.frames.isEmpty()) {
         return null;
      } else if (this.frames.size() == 1 || !this.gifSpeedSync.get()) {
         return this.frames.get(0);
      } else {
         int total = 0;
         for (int delay : this.delays) {
            total += delay;
         }

         long at = (System.currentTimeMillis() - this.animationStart) % Math.max(1, total);
         for (int i = 0; i < this.frames.size(); i++) {
            at -= this.delays.get(i);
            if (at < 0L) {
               return this.frames.get(i);
            }
         }

         return this.frames.get(this.frames.size() - 1);
      }
   }

   /** Loads the picture again from disk on the next frame (the -reload chat command). */
   public void reloadPicture() {
      this.release();
      this.failed = false;
   }

   private void release() {
      this.frames.forEach(SkyTexture::close);
      this.frames.clear();
      this.delays.clear();
      this.edgeColors.clear();
      this.loaded = "";
      this.loading = null;
   }

   /** Average colour (alpha-weighted, RGB) of the top or bottom few percent of a frame's rows. */
   private static int averageRows(PictureFrames.Frame frame, boolean top) {
      int w = frame.width();
      int h = frame.height();
      int rows = Math.max(1, Math.round(h * 0.04F));
      long r = 0;
      long g = 0;
      long b = 0;
      long weight = 0;
      for (int y = 0; y < rows; y++) {
         int row = top ? y : h - 1 - y;
         for (int x = 0; x < w; x++) {
            int argb = frame.argb()[row * w + x];
            int a = argb >>> 24;
            r += (long)(argb >> 16 & 0xFF) * a;
            g += (long)(argb >> 8 & 0xFF) * a;
            b += (long)(argb & 0xFF) * a;
            weight += a;
         }
      }

      if (weight == 0) {
         return 0;
      }

      return (int)(r / weight) << 16 | (int)(g / weight) << 8 | (int)(b / weight);
   }

   /** 1 at midday, down to 0.25 at midnight, following the vanilla day cycle. */
   private static float daylight(ClientLevel world, float tickDelta) {
      if (world == null) {
         return 1.0F;
      } else {
         double day = ((Mc.dayTime(world) % 24000L) + tickDelta) / 24000.0;
         float sun = (float)Math.cos((day - 0.25) * Math.PI * 2.0);
         return Math.max(0.25F, Math.min(1.0F, 0.6F + sun * 0.6F));
      }
   }
}
