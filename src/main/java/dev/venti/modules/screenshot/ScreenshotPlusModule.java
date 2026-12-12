package dev.venti.modules.screenshot;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import dev.venti.compat.Fapi;
import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.StringSetting;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.util.VentiChat;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public final class ScreenshotPlusModule extends Module {
   private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath("venti", "keys"));
   private static final int THUMB_W = 320;
   private static final int KEEP = 16;
   private final BooleanSetting useVanillaKey = this.add("use-vanilla-key", new BooleanSetting("Use Screenshot Key (F2)", true));
   private final BooleanSetting copy = this.add("copy", new BooleanSetting("Copy To Clipboard", true));
   private final BooleanSetting save = this.add("save", new BooleanSetting("Save File", true));
   private final BooleanSetting hideHud = this.add("hide-hud", new BooleanSetting("Hide HUD In Shot", false));
   private final StringSetting folder = this.add("folder", new StringSetting("Folder (empty = screenshots)", ""));
   private final StringSetting pattern = this.add("name-pattern", new StringSetting("File Name", "{date}_{time}"));
   private final BooleanSetting toast = this.add("toast", new BooleanSetting("Preview Toast", true));
   private final ModeSetting toastPosition = this.add("toast-position", new ModeSetting("Toast Position", "Bottom Right", "Top Right", "Bottom Right", "Top Left", "Bottom Left"));
   private final NumberSetting toastTime = this.add("toast-time", new NumberSetting("Toast Time (s)", 3.5F, 1.0F, 10.0F).step(0.5F));
   private final NumberSetting toastScale = this.add("toast-scale", new NumberSetting("Toast Scale", 1.0F, 0.6F, 2.0F).step(0.05F));
   private final BooleanSetting chatLine = this.add("chat-line", new BooleanSetting("Chat Message", true));
   private final KeyMapping key;
   private final ShotToast toastView = new ShotToast();
   private final Deque<Shot> shots = new ArrayDeque<>();
   private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
      Thread thread = new Thread(runnable, "Venti Screenshot Plus");
      thread.setDaemon(true);
      return thread;
   });
   private int framesLeft = -1;
   private boolean restoreHud;
   private boolean inFlight;
   private long requestedAt;
   private int nextId = 1;
   private volatile int[] lastPixels;
   private volatile int lastW;
   private volatile int lastH;
   private volatile int lastId;

   public ScreenshotPlusModule() {
      super(
         "screenshot-plus",
         "Screenshot Plus",
         "Better screenshots: copies them to your clipboard so they paste straight into Discord, can hide the HUD for the shot, saves to your own folder and shows a preview.",
         ModuleCategory.MISC
      );
      this.folder.visibleWhen(this.save::get);
      this.pattern.visibleWhen(this.save::get);
      this.toastPosition.visibleWhen(this.toast::get);
      this.toastTime.visibleWhen(this.toast::get);
      this.toastScale.visibleWhen(this.toast::get);
      this.group("Shot/Capture", this.useVanillaKey, this.hideHud);
      this.group("Shot/Output", this.copy, this.save, this.folder, this.pattern);
      this.group("Preview/Toast", this.toast, this.toastPosition, this.toastTime, this.toastScale);
      this.group("Preview/Chat", this.chatLine);
      this.key = Fapi.registerKey(new KeyMapping("key.venti.screenshot_plus", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY));
      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         while (this.key.consumeClick()) {
            if (this.isEnabled()) {
               this.request();
            }
         }
      });
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
         Fapi.literal("ventishot")
            .then(Fapi.literal("copy").then(Fapi.argument("id", IntegerArgumentType.integer(0)).executes(ctx -> {
               this.copyAgain(IntegerArgumentType.getInteger(ctx, "id"));
               return 1;
            })))
            .then(Fapi.literal("take").executes(ctx -> {
               this.request();
               return 1;
            }))
      ));
      ImGuiManager.getInstance().addHudRenderer(this::renderToast, this::toastHasWork);
   }

   public static ScreenshotPlusModule get() {
      return Modules.get(ScreenshotPlusModule.class);
   }

   public static boolean handleKey() {
      ScreenshotPlusModule m = get();
      if (m == null || !m.isEnabled() || !m.useVanillaKey.get()) {
         return false;
      }

      try {
         return m.request();
      } catch (RuntimeException e) {
         LOGGER.error("[Venti] Screenshot Plus failed to start a screenshot", e);
         m.reset();
         return false;
      }
   }

   public static void frame() {
      ScreenshotPlusModule m = get();
      if (m != null && m.framesLeft >= 0) {
         try {
            m.stepFrame();
         } catch (RuntimeException e) {
            LOGGER.error("[Venti] Screenshot Plus failed to take a screenshot", e);
            m.reset();
         }
      }
   }

   public boolean request() {
      Minecraft mc = Minecraft.getInstance();
      if (this.inFlight && System.currentTimeMillis() - this.requestedAt < 4000L) {
         return true;
      }

      if (!this.copy.get() && !this.save.get()) {
         return false;
      }

      this.inFlight = true;
      this.requestedAt = System.currentTimeMillis();
      if (this.hideHud.get() && mc.level != null && !mc.options.hideGui) {
         mc.options.hideGui = true;
         this.restoreHud = true;
         this.framesLeft = 2;
      } else {
         this.framesLeft = -1;
         this.capture();
      }

      return true;
   }

   private void stepFrame() {
      if (this.framesLeft > 0) {
         this.framesLeft--;
         return;
      }

      this.framesLeft = -1;
      this.capture();
   }

   private void capture() {
      Minecraft mc = Minecraft.getInstance();
      long window = 0L;
      try {
         window = org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(mc.getWindow().handle());
      } catch (Throwable ignored) {
      }

      long hwnd = window;
      try {
         Screenshot.takeScreenshot(Mc.mainTarget(), image -> this.onImage(image, hwnd));
      } finally {
         this.restore();
      }
   }

   private void restore() {
      if (this.restoreHud) {
         this.restoreHud = false;
         Minecraft.getInstance().options.hideGui = false;
      }
   }

   private void reset() {
      this.framesLeft = -1;
      this.inFlight = false;
      this.restore();
   }

   @Override
   protected void onDisable() {
      this.reset();
   }

   private void onImage(NativeImage image, long window) {
      int w = image.getWidth();
      int h = image.getHeight();
      int[] abgr;
      ShotToast.Thumb thumb;
      try {
         abgr = image.getPixelsABGR();
         thumb = thumbnail(abgr, w, h);
      } catch (RuntimeException e) {
         image.close();
         this.inFlight = false;
         throw e;
      }

      boolean doSave = this.save.get();
      boolean doCopy = this.copy.get();
      File target = doSave ? this.target() : null;
      int id = this.nextId++;
      this.worker.execute(() -> {
         boolean saved = false;
         boolean copied = false;
         byte[] png = null;
         try {
            if (target != null) {
               try {
                  File dir = target.getParentFile();
                  if (dir != null) {
                     Files.createDirectories(dir.toPath());
                  }

                  image.writeToFile(target);
                  saved = true;
                  png = Files.readAllBytes(target.toPath());
               } catch (IOException | RuntimeException e) {
                  LOGGER.warn("[Venti] Screenshot Plus could not save {}", target, e);
               }
            }
         } finally {
            image.close();
         }

         if (doCopy) {
            copied = ShotClipboard.copy(abgr, w, h, png, window);
         }

         this.lastPixels = abgr;
         this.lastW = w;
         this.lastH = h;
         this.lastId = id;
         boolean savedFinal = saved;
         boolean copiedFinal = copied;
         Minecraft.getInstance().execute(() -> this.finished(new Shot(id, savedFinal ? target : null, w, h), thumb, savedFinal, copiedFinal, doCopy, doSave));
      });
   }

   private void finished(Shot shot, ShotToast.Thumb thumb, boolean saved, boolean copied, boolean wantedCopy, boolean wantedSave) {
      this.inFlight = false;
      this.shots.addLast(shot);
      while (this.shots.size() > KEEP) {
         this.shots.removeFirst();
      }

      if (this.toast.get()) {
         this.toastView.show(thumb, copied, saved, wantedCopy && !copied, wantedSave && !saved, shot.file != null ? shot.file.getName() : shot.width + " x " + shot.height);
      }

      if (this.chatLine.get()) {
         this.chatLine(shot, saved, copied, wantedCopy, wantedSave);
      }
   }

   private void chatLine(Shot shot, boolean saved, boolean copied, boolean wantedCopy, boolean wantedSave) {
      MutableComponent line = Component.empty();
      if (saved) {
         line.append(Component.literal("Saved ").withStyle(VentiChat.color(0xFFFFFF)))
            .append(Component.literal(shot.file.getName()).withStyle(VentiChat.color(VentiChat.accentLight())));
      } else if (wantedSave) {
         line.append(Component.literal("Could not save the screenshot").withStyle(VentiChat.color(VentiChat.RED)));
      } else {
         line.append(Component.literal("Screenshot taken").withStyle(VentiChat.color(0xFFFFFF)));
      }

      if (copied) {
         line.append(Component.literal(" · copied to clipboard").withStyle(VentiChat.color(VentiChat.GREEN)));
      } else if (wantedCopy) {
         line.append(Component.literal(" · could not copy").withStyle(VentiChat.color(VentiChat.RED)));
      }

      if (shot.file != null) {
         line.append(Component.literal("  "));
         line.append(button("[Open]", "Open the picture", new ClickEvent.OpenFile(shot.file.getAbsoluteFile())));
         File dir = shot.file.getAbsoluteFile().getParentFile();
         if (dir != null) {
            line.append(Component.literal(" "));
            line.append(button("[Open folder]", "Open " + dir.getName(), new ClickEvent.OpenFile(dir)));
         }
      }

      line.append(Component.literal(" "));
      line.append(button("[Copy again]", "Copy this screenshot to the clipboard again", new ClickEvent.RunCommand("ventishot copy " + shot.id)));
      this.chat(line);
   }

   private static MutableComponent button(String label, String hover, ClickEvent click) {
      Style style = Style.EMPTY.withColor(TextColor.fromRgb(0x8FD0FF)).withUnderlined(true).withClickEvent(click)
         .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover).withStyle(VentiChat.color(0xD8D4E6))));
      return Component.literal(label).withStyle(style);
   }

   private void copyAgain(int id) {
      Shot shot = null;
      for (Shot each : this.shots) {
         if (each.id == id) {
            shot = each;
         }
      }

      int[] pixels = this.lastId == id ? this.lastPixels : null;
      int w = this.lastW;
      int h = this.lastH;
      File file = shot != null ? shot.file : null;
      if (pixels == null && (file == null || !file.isFile())) {
         VentiChat.error("That screenshot is no longer available to copy.");
         return;
      }

      long window = 0L;
      try {
         window = org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(Minecraft.getInstance().getWindow().handle());
      } catch (Throwable ignored) {
      }

      long hwnd = window;
      this.worker.execute(() -> {
         boolean ok = false;
         try {
            byte[] png = file != null && file.isFile() ? Files.readAllBytes(file.toPath()) : null;
            if (pixels != null) {
               ok = ShotClipboard.copy(pixels, w, h, png, hwnd);
            } else if (png != null) {
               try (InputStream in = new FileInputStream(file); NativeImage image = NativeImage.read(in)) {
                  ok = ShotClipboard.copy(image.getPixelsABGR(), image.getWidth(), image.getHeight(), png, hwnd);
               }
            }
         } catch (IOException | RuntimeException e) {
            LOGGER.warn("[Venti] Screenshot Plus could not copy the screenshot again", e);
         }

         boolean result = ok;
         Minecraft.getInstance().execute(() -> {
            if (result) {
               VentiChat.success("Screenshot copied to the clipboard.");
            } else {
               VentiChat.error("Could not copy the screenshot.");
            }
         });
      });
   }

   private File target() {
      Minecraft mc = Minecraft.getInstance();
      String raw = this.folder.get().strip();
      File dir;
      if (raw.isEmpty()) {
         dir = new File(mc.gameDirectory, "screenshots");
      } else {
         if (raw.startsWith("~")) {
            raw = System.getProperty("user.home") + raw.substring(1);
         }

         dir = new File(raw);
         if (!dir.isAbsolute()) {
            dir = new File(mc.gameDirectory, raw);
         }
      }

      LocalDateTime now = LocalDateTime.now();
      String name = this.pattern.get().isBlank() ? "{date}_{time}" : this.pattern.get();
      name = name.replace("{date}", now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")))
         .replace("{time}", now.format(DateTimeFormatter.ofPattern("HH.mm.ss")))
         .replace("{server}", server())
         .replace("{player}", mc.getUser() != null ? mc.getUser().getName() : "player")
         .replace("{n}", Integer.toString(this.nextId));
      name = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").strip();
      if (name.toLowerCase(Locale.ROOT).endsWith(".png")) {
         name = name.substring(0, name.length() - 4);
      }

      if (name.isEmpty()) {
         name = "screenshot";
      }

      File file = new File(dir, name + ".png");
      for (int i = 2; file.exists() && i < 1000; i++) {
         file = new File(dir, name + "_" + i + ".png");
      }

      return file;
   }

   private static String server() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.getSingleplayerServer() != null) {
         return "singleplayer";
      }

      ServerData data = mc.getCurrentServer();
      return data != null && data.ip != null && !data.ip.isBlank() ? data.ip.trim().toLowerCase(Locale.ROOT) : "menu";
   }

   private static ShotToast.Thumb thumbnail(int[] abgr, int w, int h) {
      int tw = Math.min(THUMB_W, w);
      int th = Math.max(1, Math.round((float)h * tw / w));
      ByteBuffer buffer = ByteBuffer.allocateDirect(tw * th * 4).order(ByteOrder.LITTLE_ENDIAN);
      float sx = (float)w / tw;
      float sy = (float)h / th;
      for (int y = 0; y < th; y++) {
         int y0 = (int)(y * sy);
         int y1 = Math.max(y0 + 1, Math.min(h, (int)((y + 1) * sy)));
         int stepY = Math.max(1, (y1 - y0) / 3);
         for (int x = 0; x < tw; x++) {
            int x0 = (int)(x * sx);
            int x1 = Math.max(x0 + 1, Math.min(w, (int)((x + 1) * sx)));
            int stepX = Math.max(1, (x1 - x0) / 3);
            int r = 0;
            int g = 0;
            int b = 0;
            int n = 0;
            for (int yy = y0; yy < y1; yy += stepY) {
               int row = yy * w;
               for (int xx = x0; xx < x1; xx += stepX) {
                  int p = abgr[row + xx];
                  r += p & 0xFF;
                  g += p >> 8 & 0xFF;
                  b += p >> 16 & 0xFF;
                  n++;
               }
            }

            buffer.putInt(0xFF000000 | (b / n) << 16 | (g / n) << 8 | r / n);
         }
      }

      buffer.flip();
      return new ShotToast.Thumb(buffer, tw, th);
   }

   public boolean toastHasWork() {
      return this.toastView.hasWork(this.toastTime.get());
   }

   public void renderToast() {
      this.toastView.render(this.toastTime.get(), this.toastScale.get(), this.toastPosition.get());
   }

   private record Shot(int id, File file, int width, int height) {
   }
}
