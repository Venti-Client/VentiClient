//? if >=26.3 {
/*package dev.venti.compat;

import java.nio.ByteBuffer;
import java.util.function.Consumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;

@Environment(EnvType.CLIENT)
public final class SdlDialogs {
   private SdlDialogs() {
   }

   public static void open(String filterName, String extensions, @Nullable String startIn, Consumer<String> done) {
      show(false, filterName, extensions, startIn, done);
   }

   public static void save(String filterName, String extensions, @Nullable String startIn, Consumer<String> done) {
      show(true, filterName, extensions, startIn, done);
   }

   private static void show(boolean save, String filterName, String extensions, @Nullable String startIn, Consumer<String> done) {
      ByteBuffer name = MemoryUtil.memUTF8(filterName);
      ByteBuffer pattern = MemoryUtil.memUTF8(extensions);
      ByteBuffer location = startIn == null ? null : MemoryUtil.memUTF8(startIn);
      SDL_DialogFileFilter.Buffer filters = SDL_DialogFileFilter.calloc(1);
      filters.get(0).set(name, pattern);
      SDL_DialogFileCallback[] callback = new SDL_DialogFileCallback[1];
      Runnable free = () -> {
         filters.free();
         MemoryUtil.memFree(name);
         MemoryUtil.memFree(pattern);
         MemoryUtil.memFree(location);
         callback[0].free();
      };
      callback[0] = SDL_DialogFileCallback.create((userdata, fileList, filter) -> {
         String result = null;
         try {
            long first = fileList == 0L ? 0L : MemoryUtil.memGetAddress(fileList);
            result = first == 0L ? null : MemoryUtil.memUTF8(first);
         } finally {
            Minecraft.getInstance().execute(free);
         }

         done.accept(result);
      });
      long window = Minecraft.getInstance().getWindow().handle();
      if (save) {
         SDLDialog.SDL_ShowSaveFileDialog(callback[0], 0L, window, filters, location);
      } else {
         SDLDialog.SDL_ShowOpenFileDialog(callback[0], 0L, window, filters, location, false);
      }
   }
}
*///?}
