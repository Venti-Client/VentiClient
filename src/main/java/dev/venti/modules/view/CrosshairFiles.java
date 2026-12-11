package dev.venti.modules.view;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
//? if >=26.3 {
/*import dev.venti.compat.SdlDialogs;
*///?} else {
import org.lwjgl.util.tinyfd.TinyFileDialogs;
//?}
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Environment(EnvType.CLIENT)
final class CrosshairFiles {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final long RESCAN_MS = 1500L;
   private static List<String> files = List.of();
   private static long lastScan;
   private static volatile Path picked;
   private static volatile boolean dialogOpen;

   private CrosshairFiles() {
   }

   static Path dir() {
      return FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("crosshairs");
   }

   static boolean isPicture(String name) {
      String lower = name.toLowerCase(Locale.ROOT);
      return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".gif");
   }

   static List<String> files() {
      long now = System.currentTimeMillis();
      if (now - lastScan > RESCAN_MS) {
         lastScan = now;
         files = scan();
      }

      return files;
   }

   static void rescan() {
      lastScan = 0L;
   }

   private static List<String> scan() {
      Path dir = dir();
      if (!Files.isDirectory(dir)) {
         return List.of();
      }

      try (Stream<Path> stream = Files.list(dir)) {
         return stream.filter(Files::isRegularFile)
            .map(path -> path.getFileName().toString())
            .filter(CrosshairFiles::isPicture)
            .sorted(String.CASE_INSENSITIVE_ORDER)
            .toList();
      } catch (IOException | RuntimeException e) {
         return List.of();
      }
   }

   static boolean dialogOpen() {
      return dialogOpen;
   }

   static Path takePicked() {
      Path path = picked;
      picked = null;
      return path;
   }

   static String importFile(Path source) {
      if (source == null || !Files.isRegularFile(source) || !isPicture(source.getFileName().toString())) {
         return null;
      }

      try {
         Path dir = dir();
         Files.createDirectories(dir);
         if (dir.toAbsolutePath().normalize().equals(source.toAbsolutePath().normalize().getParent())) {
            return source.getFileName().toString();
         }

         String name = source.getFileName().toString().replaceAll("[^A-Za-z0-9._-]", "_");
         int dot = name.lastIndexOf('.');
         String base = dot > 0 ? name.substring(0, dot) : name;
         String ext = dot > 0 ? name.substring(dot) : "";
         String candidate = name;
         for (int i = 2; Files.exists(dir.resolve(candidate)); i++) {
            candidate = base + "-" + i + ext;
         }

         Files.copy(source, dir.resolve(candidate));
         rescan();
         return candidate;
      } catch (IOException | RuntimeException e) {
         LOGGER.warn("[Venti] Could not import crosshair {}", source, e);
         return null;
      }
   }

   static void browse() {
      if (dialogOpen) {
         return;
      }

      dialogOpen = true;
      //? if >=26.3 {
      /*try {
         SdlDialogs.open("Pictures (png, jpg, gif)", "png;jpg;jpeg;gif", null, result -> {
            try {
               if (result != null && !result.isBlank()) {
                  picked = Path.of(result);
               }
            } catch (RuntimeException e) {
               LOGGER.warn("[Venti] File dialog failed", e);
            } finally {
               dialogOpen = false;
            }
         });
      } catch (Throwable e) {
         dialogOpen = false;
         LOGGER.warn("[Venti] File dialog failed", e);
      }
      *///?} else {
      Thread thread = new Thread(() -> {
         try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer filters = stack.mallocPointer(4);
            filters.put(stack.UTF8("*.png")).put(stack.UTF8("*.jpg")).put(stack.UTF8("*.jpeg")).put(stack.UTF8("*.gif")).flip();
            String result = TinyFileDialogs.tinyfd_openFileDialog("Choose a crosshair picture", null, filters, "Pictures (png, jpg, gif)", false);
            if (result != null && !result.isBlank()) {
               picked = Path.of(result);
            }
         } catch (Throwable e) {
            LOGGER.warn("[Venti] File dialog failed", e);
         } finally {
            dialogOpen = false;
         }
      }, "Venti crosshair picker");
      thread.setDaemon(true);
      thread.start();
      //?}
   }
}
