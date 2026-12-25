package dev.venti.compat;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

@Environment(EnvType.CLIENT)
public final class Mc {
   private Mc() {
   }

   private static Minecraft mc() {
      return Minecraft.getInstance();
   }

   @Nullable
   public static Screen screen() {
      //? if >=26.2 {
      return mc().gui == null ? null : mc().gui.screen();
      //?} else {
      /*return mc().screen;
      *///?}
   }

   public static void setScreen(@Nullable Screen screen) {
      //? if >=26.2 {
      mc().gui.setScreen(screen);
      //?} else {
      /*mc().setScreen(screen);
      *///?}
   }

   @Nullable
   public static Overlay overlay() {
      //? if >=26.2 {
      return mc().gui == null ? null : mc().gui.overlay();
      //?} else {
      /*return mc().getOverlay();
      *///?}
   }

   public static ToastManager toasts() {
      //? if >=26.2 {
      return mc().gui.toastManager();
      //?} else {
      /*return mc().getToastManager();
      *///?}
   }

   public static ChatComponent chat() {
      //? if >=26.2 {
      return mc().gui.hud.getChat();
      //?} else {
      /*return mc().gui.getChat();
      *///?}
   }

   public static long dayTime(Level level) {
      //? if >=26.1 {
      return level.getOverworldClockTime();
      //?} else {
      /*return level.getDayTime();
      *///?}
   }

   public static void chatMessage(Component message) {
      //? if >=26.1 {
      chat().addClientSystemMessage(message);
      //?} else {
      /*chat().addMessage(message);
      *///?}
   }

   public static boolean hudHidden() {
      //? if >=26.2 {
      return mc().gui != null && mc().gui.hud.isHidden();
      //?} else {
      /*return mc().options.hideGui;
      *///?}
   }

   public static long win32Window() {
      try {
         //? if >=26.3 {
         /*int props = org.lwjgl.sdl.SDLVideo.SDL_GetWindowProperties(mc().getWindow().handle());
         return org.lwjgl.sdl.SDLProperties.SDL_GetPointerProperty(props, org.lwjgl.sdl.SDLVideo.SDL_PROP_WINDOW_WIN32_HWND_POINTER, 0L);
         *///?} else {
         return org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(mc().getWindow().handle());
         //?}
      } catch (Throwable e) {
         return 0L;
      }
   }

   public static void setHudHidden(boolean hidden) {
      //? if >=26.2 {
      if (mc().gui != null && mc().gui.hud.isHidden() != hidden) {
         mc().gui.hud.toggle();
      }
      //?} else {
      /*mc().options.hideGui = hidden;
      *///?}
   }

   public static RenderTarget mainTarget() {
      //? if >=26.2 {
      return mc().gameRenderer.mainRenderTarget();
      //?} else {
      /*return mc().getMainRenderTarget();
      *///?}
   }

   public static boolean panoramic() {
      //? if >=26.2 {
      return mc().gameRenderer.mainCamera().isPanoramicMode();
      //?} elif >=26.1 {
      /*return mc().gameRenderer.getMainCamera().isPanoramicMode();
      *///?} else {
      /*return mc().gameRenderer.isPanoramicMode();
      *///?}
   }

   public static boolean openGl() {
      //? if >=26.3 {
      /*      com.mojang.blaze3d.systems.GpuDevice device = com.mojang.blaze3d.systems.RenderSystem.tryGetDevice();
      return device != null && "OpenGL".equals(device.getDeviceInfo().backendName());
      *///?} elif >=26.1 {
      return mc().getWindow() != null && mc().getWindow().backend() instanceof com.mojang.blaze3d.opengl.GlBackend;
      //?} else {
      /*com.mojang.blaze3d.systems.GpuDevice device = com.mojang.blaze3d.systems.RenderSystem.tryGetDevice();
      return device == null || device instanceof com.mojang.blaze3d.opengl.GlDevice;
      *///?}
   }

   public static Camera camera() {
      //? if >=26.2 {
      return mc().gameRenderer.mainCamera();
      //?} else {
      /*return mc().gameRenderer.getMainCamera();
      *///?}
   }
}
