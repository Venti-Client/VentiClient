package dev.venti.modules.visualiser;

public final class BassFeed {
   public static final int BANDS = 32;
   private static final long STALE_MS = 400L;
   private static final Channel[] CHANNELS = {new Channel(), new Channel()};

   private BassFeed() {
   }

   public static void submit(Source source, float[] bands) {
      Channel channel = CHANNELS[source.ordinal()];
      synchronized (channel) {
         int n = Math.min(BANDS, bands.length);
         System.arraycopy(bands, 0, channel.raw, 0, n);
         channel.at = System.currentTimeMillis();
      }
   }

   public static void submitBytes(Source source, String csv) {
      String[] parts = csv.split(",");
      float[] bands = new float[BANDS];
      for (int i = 0; i < Math.min(BANDS, parts.length); i++) {
         try {
            bands[i] = Math.max(0.0F, Math.min(1.0F, Integer.parseInt(parts[i].strip()) / 255.0F));
         } catch (NumberFormatException ignored) {
         }
      }

      submit(source, bands);
   }

   public static boolean live(Source source) {
      return System.currentTimeMillis() - CHANNELS[source.ordinal()].at < STALE_MS;
   }

   static Channel frame(Source source, float sensitivity, int frame, float dt) {
      Channel channel = CHANNELS[source.ordinal()];
      if (channel.frame == frame) {
         return channel;
      }

      channel.frame = frame;
      float[] input = new float[BANDS];
      synchronized (channel) {
         if (System.currentTimeMillis() - channel.at < STALE_MS) {
            System.arraycopy(channel.raw, 0, input, 0, BANDS);
         }
      }

      float bass = 0.0F;
      for (int i = 0; i < 10; i++) {
         bass += input[i];
      }

      bass /= 10.0F;
      channel.average += (bass - channel.average) * (1.0F - (float)Math.exp(-dt / 0.7F));
      channel.sinceKick += dt;
      if (bass > channel.average * 1.18F + 0.03F && bass > 0.22F && channel.sinceKick > 0.16F) {
         channel.kick = Math.min(1.0F, 0.55F + (bass - channel.average) * 3.0F);
         channel.sinceKick = 0.0F;
      }

      float loud = 0.0F;
      for (int i = 12; i < BANDS; i++) {
         loud += input[i];
      }

      loud /= BANDS - 12;
      channel.loudAverage += (loud - channel.loudAverage) * (1.0F - (float)Math.exp(-dt / 2.5F));
      float surge = Math.max(0.0F, loud - channel.loudAverage * 0.9F) * 4.0F + Math.max(0.0F, loud - 0.45F) * 1.5F;
      float loudTarget = Math.min(1.0F, surge * sensitivity);
      channel.loud += (loudTarget - channel.loud) * (1.0F - (float)Math.exp(-dt / (loudTarget > channel.loud ? 0.03F : 0.25F)));
      float detailFall = (float)Math.exp(-dt / 0.07F);
      for (int i = 0; i < BANDS; i++) {
         channel.detail[i] = Math.max(input[i], channel.detail[i] * detailFall);
      }

      channel.time += dt;
      channel.kick *= (float)Math.exp(-dt / 0.16F);
      float fall = (float)Math.exp(-dt / 0.22F);
      for (int i = 0; i < BANDS; i++) {
         float weight = 1.0F - i / (float)BANDS * 0.55F;
         float shaped = (float)Math.pow(input[i], 2.2) * 0.55F;
         float target = Math.min(1.0F, (shaped + channel.kick * weight * 0.75F) * sensitivity);
         channel.levels[i] = Math.max(target, channel.levels[i] * fall);
      }

      return channel;
   }

   public enum Source {
      SPOTIFY,
      YOUTUBE;
   }

   static final class Channel {
      final float[] raw = new float[BANDS];
      final float[] levels = new float[BANDS];
      final float[] detail = new float[BANDS];
      float loudAverage;
      float loud;
      float time;
      long at;
      int frame = -1;
      float average;
      float kick;
      float sinceKick = 1.0F;

      float sample(float t) {
         float pos = Math.max(0.0F, Math.min(1.0F, t)) * (BANDS - 1);
         int a = (int)pos;
         int b = Math.min(BANDS - 1, a + 1);
         float f = pos - a;
         return this.levels[a] + (this.levels[b] - this.levels[a]) * f;
      }
   }
}
