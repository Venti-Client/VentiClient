package dev.venti.util;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Environment(EnvType.CLIENT)
public final class SafeChat {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static long lastLog;

   private SafeChat() {
   }

   public static void run(String what, Runnable action) {
      try {
         action.run();
      } catch (VirtualMachineError e) {
         throw e;
      } catch (Throwable e) {
         log(what, e);
      }
   }

   public static boolean allow(String what, BooleanSupplier action) {
      try {
         return action.getAsBoolean();
      } catch (VirtualMachineError e) {
         throw e;
      } catch (Throwable e) {
         log(what, e);
         return true;
      }
   }

   public static <T> T modify(String what, T original, Supplier<T> action) {
      try {
         T out = action.get();
         return out == null ? original : out;
      } catch (VirtualMachineError e) {
         throw e;
      } catch (Throwable e) {
         log(what, e);
         return original;
      }
   }

   private static void log(String what, Throwable e) {
      long now = System.currentTimeMillis();
      if (now - lastLog > 2000L) {
         lastLog = now;
         LOGGER.error("[Venti] {} failed on a chat message; the message was left as is", what, e);
      }
   }
}
