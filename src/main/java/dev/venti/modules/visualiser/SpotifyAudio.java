package dev.venti.modules.visualiser;

import com.sun.jna.CallbackReference;
import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.platform.win32.Guid;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.Ole32;
import com.sun.jna.platform.win32.Tlhelp32;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.LongByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;
import dev.venti.modules.spotify.SpotifyHud;
import dev.venti.modules.spotify.spotify.NowPlaying;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class SpotifyAudio {
   private static final SpotifyAudio INSTANCE = new SpotifyAudio();
   private static final int RATE = 48000;
   private static final int FFT = 4096;
   private static final byte[] IID_UNKNOWN = Guid.GUID.fromString("{00000000-0000-0000-C000-000000000046}").toByteArray();
   private static final byte[] IID_HANDLER = Guid.GUID.fromString("{41D949AB-9862-444A-80F6-C261334DA5EB}").toByteArray();
   private static final byte[] IID_AGILE = Guid.GUID.fromString("{94EA2B94-E9CC-49E0-C0FF-EE64CA8F5B90}").toByteArray();
   private static final byte[] IID_AUDIO_CLIENT = Guid.GUID.fromString("{1CB9AD4C-DBFA-4C32-B178-C2F568A703B2}").toByteArray();
   private static final byte[] IID_CAPTURE_CLIENT = Guid.GUID.fromString("{C8ADBD64-E71E-48A0-A4DE-185C395CD317}").toByteArray();
   private volatile boolean wanted;
   private volatile long wantedAt;
   private Thread thread;
   private final float[] ring = new float[FFT];
   private int ringPos;
   private final float[] smooth = new float[FFT / 2];
   private final float[] window = new float[FFT];

   private SpotifyAudio() {
      for (int i = 0; i < FFT; i++) {
         this.window[i] = (float)(0.5 - 0.5 * Math.cos(2.0 * Math.PI * i / (FFT - 1)));
      }
   }

   static SpotifyAudio get() {
      return INSTANCE;
   }

   static boolean spotifyOnHud() {
      SpotifyHud hud = SpotifyHud.get();
      if (hud == null || !hud.isEnabled()) {
         return false;
      }

      NowPlaying now = hud.nowPlaying();
      return now != null && now.playing() && !now.album().startsWith("YouTube");
   }

   synchronized void setWanted(boolean value) {
      if (!Platform.isWindows()) {
         return;
      }

      this.wanted = value;
      if (value) {
         this.wantedAt = System.currentTimeMillis();
         if (this.thread == null || !this.thread.isAlive()) {
            this.thread = new Thread(this::run, "Venti Spotify Audio");
            this.thread.setDaemon(true);
            this.thread.start();
         }
      }
   }

   private boolean keepGoing() {
      return this.wanted || System.currentTimeMillis() - this.wantedAt < 3000L;
   }

   private void run() {
      Ole32.INSTANCE.CoInitializeEx(null, Ole32.COINIT_MULTITHREADED);
      try {
         while (this.keepGoing()) {
            int pid = spotifyRoot();
            if (pid <= 0) {
               sleep(2000L);
               continue;
            }

            try {
               this.capture(pid);
            } catch (RuntimeException | LinkageError e) {
               sleep(3000L);
            }
         }
      } finally {
         Ole32.INSTANCE.CoUninitialize();
      }
   }

   private void capture(int pid) {
      Pointer client = activate(pid);
      if (client == null) {
         sleep(5000L);
         return;
      }

      Pointer capture = null;
      try {
         Memory format = new Memory(18);
         format.clear();
         format.setShort(0, (short)3);
         format.setShort(2, (short)2);
         format.setInt(4, RATE);
         format.setInt(8, RATE * 8);
         format.setShort(12, (short)8);
         format.setShort(14, (short)32);
         format.setShort(16, (short)0);
         int flags = 0x00020000 | 0x80000000 | 0x08000000;
         check(call(client, 3, 0, flags, 2_000_000L, 0L, format, Pointer.NULL));
         PointerByReference service = new PointerByReference();
         check(call(client, 13, guid(IID_CAPTURE_CLIENT), service));
         capture = service.getValue();
         check(call(client, 9));
         IntByReference packet = new IntByReference();
         PointerByReference data = new PointerByReference();
         IntByReference frames = new IntByReference();
         IntByReference bufferFlags = new IntByReference();
         LongByReference devicePos = new LongByReference();
         LongByReference qpcPos = new LongByReference();
         long lastData = System.currentTimeMillis();
         long lastFft = 0L;
         while (this.keepGoing()) {
            boolean got = false;
            while (call(capture, 5, packet) == 0 && packet.getValue() > 0) {
               if (call(capture, 3, data, frames, bufferFlags, devicePos, qpcPos) != 0) {
                  break;
               }

               int n = frames.getValue();
               boolean silent = (bufferFlags.getValue() & 2) != 0;
               Pointer p = data.getValue();
               for (int i = 0; i < n; i++) {
                  float mono = silent || p == null ? 0.0F : (p.getFloat(i * 8L) + p.getFloat(i * 8L + 4)) * 0.5F;
                  this.ring[this.ringPos] = mono;
                  this.ringPos = (this.ringPos + 1) % FFT;
               }

               call(capture, 4, n);
               got = true;
            }

            long now = System.currentTimeMillis();
            if (got) {
               lastData = now;
            } else if (now - lastData > 6000L) {
               break;
            }

            if (now - lastFft >= 33L) {
               lastFft = now;
               BassFeed.submit(BassFeed.Source.SPOTIFY, this.analyse());
            }

            sleep(10L);
         }

         call(client, 10);
      } finally {
         if (capture != null) {
            call(capture, 2);
         }

         call(client, 2);
      }
   }

   private float[] analyse() {
      float[] re = new float[FFT];
      float[] im = new float[FFT];
      for (int i = 0; i < FFT; i++) {
         re[i] = this.ring[(this.ringPos + i) % FFT] * this.window[i];
      }

      fft(re, im);
      float[] db = new float[FFT / 2];
      for (int k = 0; k < FFT / 2; k++) {
         float mag = (float)Math.sqrt(re[k] * re[k] + im[k] * im[k]) / FFT;
         this.smooth[k] = this.smooth[k] * 0.55F + mag * 0.45F;
         float d = (float)(20.0 * Math.log10(Math.max(1.0E-9F, this.smooth[k])));
         db[k] = Math.max(0.0F, Math.min(1.0F, (d + 90.0F) / 65.0F));
      }

      float[] bands = new float[BassFeed.BANDS];
      for (int i = 0; i < BassFeed.BANDS; i++) {
         double f0 = 30.0 * Math.pow(8000.0 / 30.0, i / (double)BassFeed.BANDS);
         double f1 = 30.0 * Math.pow(8000.0 / 30.0, (i + 1) / (double)BassFeed.BANDS);
         int a = (int)Math.floor(f0 * FFT / RATE);
         int b = Math.max(a + 1, (int)Math.ceil(f1 * FFT / RATE));
         float m = 0.0F;
         for (int k = a; k < b && k < db.length; k++) {
            m = Math.max(m, db[k]);
         }

         bands[i] = m;
      }

      return bands;
   }

   private static void fft(float[] re, float[] im) {
      int n = re.length;
      for (int i = 1, j = 0; i < n; i++) {
         int bit = n >> 1;
         for (; (j & bit) != 0; bit >>= 1) {
            j ^= bit;
         }

         j ^= bit;
         if (i < j) {
            float t = re[i];
            re[i] = re[j];
            re[j] = t;
            t = im[i];
            im[i] = im[j];
            im[j] = t;
         }
      }

      for (int len = 2; len <= n; len <<= 1) {
         double angle = -2.0 * Math.PI / len;
         float wr = (float)Math.cos(angle);
         float wi = (float)Math.sin(angle);
         for (int i = 0; i < n; i += len) {
            float cr = 1.0F;
            float ci = 0.0F;
            for (int k = 0; k < len / 2; k++) {
               int a = i + k;
               int b = a + len / 2;
               float tr = re[b] * cr - im[b] * ci;
               float ti = re[b] * ci + im[b] * cr;
               re[b] = re[a] - tr;
               im[b] = im[a] - ti;
               re[a] += tr;
               im[a] += ti;
               float nr = cr * wr - ci * wi;
               ci = cr * wi + ci * wr;
               cr = nr;
            }
         }
      }
   }

   private static Pointer activate(int pid) {
      Memory params = new Memory(12);
      params.setInt(0, 1);
      params.setInt(4, pid);
      params.setInt(8, 0);
      Memory variant = new Memory(24);
      variant.clear();
      variant.setShort(0, (short)65);
      variant.setInt(8, 12);
      variant.setPointer(16, params);
      Handler handler = new Handler();
      PointerByReference operation = new PointerByReference();
      Function activate = NativeLibrary.getInstance("Mmdevapi").getFunction("ActivateAudioInterfaceAsync");
      int hr = activate.invokeInt(new Object[]{new WString("VAD\\Process_Loopback"), guid(IID_AUDIO_CLIENT), variant, handler.object, operation});
      if (hr != 0) {
         return null;
      }

      try {
         if (!handler.done.await(5L, TimeUnit.SECONDS)) {
            return null;
         }
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         return null;
      }

      Pointer op = operation.getValue();
      IntByReference result = new IntByReference();
      PointerByReference unknown = new PointerByReference();
      int got = call(op, 3, result, unknown);
      call(op, 2);
      if (got != 0 || result.getValue() != 0 || unknown.getValue() == null) {
         return null;
      }

      handler.keep();
      return unknown.getValue();
   }

   private static int spotifyRoot() {
      Map<Integer, Integer> parents = new HashMap<>();
      Map<Integer, Boolean> spotify = new HashMap<>();
      WinNT.HANDLE snapshot = Kernel32.INSTANCE.CreateToolhelp32Snapshot(Tlhelp32.TH32CS_SNAPPROCESS, new com.sun.jna.platform.win32.WinDef.DWORD(0));
      if (snapshot == null || WinNT.INVALID_HANDLE_VALUE.equals(snapshot)) {
         return -1;
      }

      try {
         Tlhelp32.PROCESSENTRY32.ByReference entry = new Tlhelp32.PROCESSENTRY32.ByReference();
         if (Kernel32.INSTANCE.Process32First(snapshot, entry)) {
            do {
               int pid = entry.th32ProcessID.intValue();
               parents.put(pid, entry.th32ParentProcessID.intValue());
               spotify.put(pid, "spotify.exe".equalsIgnoreCase(Native.toString(entry.szExeFile)));
            } while (Kernel32.INSTANCE.Process32Next(snapshot, entry));
         }
      } finally {
         Kernel32.INSTANCE.CloseHandle(snapshot);
      }

      for (Map.Entry<Integer, Boolean> each : spotify.entrySet()) {
         if (each.getValue() && !spotify.getOrDefault(parents.getOrDefault(each.getKey(), 0), false)) {
            return each.getKey();
         }
      }

      return -1;
   }

   private static Memory guid(byte[] bytes) {
      Memory memory = new Memory(16);
      memory.write(0, bytes, 0, 16);
      return memory;
   }

   private static int call(Pointer self, int slot, Object... args) {
      Pointer vtable = self.getPointer(0);
      Function function = Function.getFunction(vtable.getPointer((long)slot * Native.POINTER_SIZE));
      Object[] all = new Object[args.length + 1];
      all[0] = self;
      System.arraycopy(args, 0, all, 1, args.length);
      return function.invokeInt(all);
   }

   private static void check(int hr) {
      if (hr != 0) {
         throw new IllegalStateException("HRESULT " + Integer.toHexString(hr));
      }
   }

   private static void sleep(long ms) {
      try {
         Thread.sleep(ms);
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
      }
   }

   public interface QueryInterface extends StdCallLibrary.StdCallCallback {
      int invoke(Pointer self, Pointer riid, Pointer out);
   }

   public interface Counter extends StdCallLibrary.StdCallCallback {
      int invoke(Pointer self);
   }

   public interface Completed extends StdCallLibrary.StdCallCallback {
      int invoke(Pointer self, Pointer operation);
   }

   private static final class Handler {
      private static final java.util.List<Handler> KEEP = new java.util.ArrayList<>();
      final CountDownLatch done = new CountDownLatch(1);
      final Memory object = new Memory(Native.POINTER_SIZE);
      final Memory vtable = new Memory(Native.POINTER_SIZE * 4L);
      final QueryInterface query = (self, riid, out) -> {
         byte[] id = riid.getByteArray(0, 16);
         if (Arrays.equals(id, IID_UNKNOWN) || Arrays.equals(id, IID_HANDLER) || Arrays.equals(id, IID_AGILE)) {
            out.setPointer(0, self);
            return 0;
         }

         out.setPointer(0, Pointer.NULL);
         return 0x80004002;
      };
      final Counter addRef = self -> 1;
      final Counter release = self -> 1;
      final Completed completed = (self, operation) -> {
         this.done.countDown();
         return 0;
      };

      Handler() {
         this.vtable.setPointer(0, CallbackReference.getFunctionPointer(this.query));
         this.vtable.setPointer(Native.POINTER_SIZE, CallbackReference.getFunctionPointer(this.addRef));
         this.vtable.setPointer(Native.POINTER_SIZE * 2L, CallbackReference.getFunctionPointer(this.release));
         this.vtable.setPointer(Native.POINTER_SIZE * 3L, CallbackReference.getFunctionPointer(this.completed));
         this.object.setPointer(0, this.vtable);
      }

      void keep() {
         synchronized (KEEP) {
            KEEP.add(this);
            while (KEEP.size() > 8) {
               KEEP.remove(0);
            }
         }
      }
   }
}
