package dev.venti.modules.hitfx;

import com.mojang.blaze3d.audio.SoundBuffer;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hit FX's "Custom File" sound: a .ogg or .wav the user picks from disk. Nothing is bundled and no resource
 * reload is needed. The file is decoded off the render thread into 16-bit mono PCM, and the sound plays through
 * Minecraft's own sound engine (so Sound Volume %, Ignore Game Volume and the game's sliders all apply):
 * {@link Instance} resolves to a {@link Sound} at a made-up path, and SoundBufferLibraryMixin hands the sound
 * engine a buffer of the decoded PCM for that path instead of reading it from a resource pack.
 */
@Environment(EnvType.CLIENT)
public final class CustomHitSound {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   public static final String[] TYPES = {"ogg", "wav"};
   /** Marker returned by Hit FX's sound picker for the custom file; never played directly. */
   public static final SoundEvent EVENT = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("venti", "hitfx.custom-file"));
   private static final int MAX_SECONDS = 15;
   private static String wanted = "";
   private static CompletableFuture<Pcm> loading;
   private static Pcm loaded;
   /** Bumped for every newly loaded file so the sound engine's buffer cache never serves the previous one. */
   private static int generation;

   private CustomHitSound() {
   }

   private record Pcm(byte[] data, float sampleRate, int generation) {
   }

   /**
    * Starts (re)loading when the chosen path changed and picks up a finished load. Call on the client thread.
    * Returns true when the sound is ready to play.
    */
   public static boolean ready(String path, Consumer<String> error) {
      if (!path.equals(wanted)) {
         wanted = path;
         loaded = null;
         loading = path.isBlank() ? null : CompletableFuture.supplyAsync(() -> decode(path));
      }

      if (loading != null && loading.isDone()) {
         try {
            Pcm pcm = loading.join();
            loaded = new Pcm(pcm.data, pcm.sampleRate, ++generation);
         } catch (RuntimeException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            LOGGER.warn("[Venti] Hit FX could not load the custom sound {}", path, cause);
            error.accept("couldn't play " + Path.of(path).getFileName() + ": " + (cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage()));
         }

         loading = null;
      }

      return loaded != null;
   }

   /** The sound engine's request for one of our paths, or null if the path isn't ours. */
   public static SoundBuffer buffer(Identifier path) {
      Pcm pcm = loaded;
      if (pcm == null || !path.equals(pathFor(pcm.generation))) {
         return null;
      }

      ByteBuffer data = ByteBuffer.allocateDirect(pcm.data.length).order(ByteOrder.nativeOrder());
      data.put(pcm.data).flip();
      return new SoundBuffer(data, new AudioFormat(pcm.sampleRate, 16, 1, true, false));
   }

   public static boolean isOurs(Identifier path) {
      return path.getNamespace().equals("venti") && path.getPath().startsWith("sounds/hitfx/custom-file-");
   }

   private static Identifier location(int generation) {
      return Identifier.fromNamespaceAndPath("venti", "hitfx/custom-file-" + generation);
   }

   /** What {@link Sound#getPath()} makes of {@link #location}. */
   private static Identifier pathFor(int generation) {
      return Identifier.fromNamespaceAndPath("venti", "sounds/hitfx/custom-file-" + generation + ".ogg");
   }

   /** A sound instance for the loaded file, or null if nothing is loaded. */
   public static LoudSoundInstance instance(SoundSource category, float volume, float pitch, RandomSource random, double x, double y, double z, boolean ignoreGameVolume) {
      Pcm pcm = loaded;
      return pcm == null ? null : new Instance(pcm.generation, category, volume, pitch, random, x, y, z, ignoreGameVolume);
   }

   private static Pcm decode(String file) {
      Path path = Path.of(file);
      if (!Files.isRegularFile(path)) {
         throw new IllegalStateException("file not found");
      }

      String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
      try {
         return name.endsWith(".ogg") ? decodeOgg(path) : decodeWav(path);
      } catch (IOException e) {
         throw new IllegalStateException(e.getMessage() == null ? "unreadable file" : e.getMessage(), e);
      }
   }

   private static Pcm decodeOgg(Path path) throws IOException {
      try (InputStream in = new BufferedInputStream(Files.newInputStream(path)); JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
         AudioFormat format = ogg.getFormat();
         ByteBuffer all = ogg.readAll();
         byte[] bytes = new byte[all.remaining()];
         all.get(bytes);
         return toMono(bytes, format);
      }
   }

   private static Pcm decodeWav(Path path) throws IOException {
      try (AudioInputStream source = AudioSystem.getAudioInputStream(path.toFile())) {
         AudioFormat from = source.getFormat();
         AudioFormat pcm16 = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, from.getSampleRate(), 16, from.getChannels(), from.getChannels() * 2, from.getSampleRate(), false);
         try (AudioInputStream converted = AudioSystem.getAudioInputStream(pcm16, source)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] chunk = new byte[16384];
            long limit = (long)(pcm16.getSampleRate() * pcm16.getFrameSize() * MAX_SECONDS);
            int read;
            while ((read = converted.read(chunk)) > 0 && out.size() < limit) {
               out.write(chunk, 0, read);
            }

            return toMono(out.toByteArray(), pcm16);
         } catch (IllegalArgumentException e) {
            throw new IOException("unsupported WAV format (" + from + ")", e);
         }
      } catch (javax.sound.sampled.UnsupportedAudioFileException e) {
         throw new IOException("not a supported WAV file", e);
      }
   }

   /** Mixes 16-bit PCM down to mono (positional sounds must be mono) and caps it at {@link #MAX_SECONDS}. */
   private static Pcm toMono(byte[] bytes, AudioFormat format) {
      int channels = Math.max(1, format.getChannels());
      boolean big = format.isBigEndian();
      int frames = Math.min(bytes.length / (2 * channels), (int)(format.getSampleRate() * MAX_SECONDS));
      if (frames == 0) {
         throw new IllegalStateException("the file has no audio");
      }

      byte[] mono = new byte[frames * 2];
      for (int f = 0; f < frames; f++) {
         int sum = 0;
         for (int c = 0; c < channels; c++) {
            int at = (f * channels + c) * 2;
            int lo = bytes[big ? at + 1 : at] & 0xFF;
            int hi = bytes[big ? at : at + 1];
            sum += hi << 8 | lo;
         }

         int sample = sum / channels;
         mono[f * 2] = (byte)sample;
         mono[f * 2 + 1] = (byte)(sample >> 8);
      }

      return new Pcm(mono, format.getSampleRate(), 0);
   }

   /** Plays the custom file through the normal sound engine; resolves to our own {@link Sound} instead of a sounds.json entry. */
   private static final class Instance extends LoudSoundInstance {
      private final Sound file;

      Instance(int generation, SoundSource category, float volume, float pitch, RandomSource random, double x, double y, double z, boolean ignoreGameVolume) {
         super(EVENT, category, volume, pitch, random, x, y, z, ignoreGameVolume);
         this.file = new Sound(location(generation), r -> 1.0F, r -> 1.0F, 1, Sound.Type.FILE, false, false, 16);
      }

      //? if >=26.3 {
      /*@Override
      public WeighedSoundEvents getOrResolve(SoundManager manager) {
         WeighedSoundEvents events = new WeighedSoundEvents(this.getIdentifier(), null);
         events.addSound(this.file);
         this.soundEvent = events;
         this.sound = this.file;
         return events;
      }
      *///?} else {
      @Override
      public WeighedSoundEvents resolve(SoundManager manager) {
         WeighedSoundEvents events = new WeighedSoundEvents(this.getIdentifier(), null);
         events.addSound(this.file);
         this.sound = this.file;
         return events;
      }
      //?}
   }
}
