package dev.venti.gui;

import dev.venti.module.Module;
import dev.venti.module.Modules;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public final class Profiles {
   public record Profile(String name, int files, long modified) {
   }

   public record Result(boolean ok, String message) {
   }

   private Profiles() {
   }

   public static String cleanName(String name) {
      String clean = (name == null ? "" : name).replaceAll("[^A-Za-z0-9 _-]", "").strip();
      return clean.length() > 32 ? clean.substring(0, 32).strip() : clean;
   }

   public static List<Profile> list() {
      List<Profile> saved = new ArrayList<>();
      Path dir = ConfigsPage.root().resolve("profiles");
      if (Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
         try (Stream<Path> list = Files.list(dir)) {
            for (Path profile : list.filter(p -> Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)).toList()) {
               try (Stream<Path> files = Files.list(profile)) {
                  int count = (int)files.filter(p -> p.getFileName().toString().endsWith(".json")).count();
                  saved.add(new Profile(profile.getFileName().toString(), count, Files.getLastModifiedTime(profile).toMillis()));
               }
            }
         } catch (IOException ignored) {
         }
      }

      saved.sort(Comparator.comparing(Profile::name, String.CASE_INSENSITIVE_ORDER));
      return saved;
   }

   public static List<String> names() {
      return list().stream().map(Profile::name).toList();
   }

   public static String find(String typed) {
      String clean = cleanName(typed);
      for (Profile profile : list()) {
         if (profile.name().equalsIgnoreCase(clean)) {
            return profile.name();
         }
      }

      return null;
   }

   public static Result save(String typed) {
      String name = cleanName(typed);
      if (name.isEmpty()) {
         return new Result(false, "Type a name first (letters, numbers, spaces, - and _).");
      }

      Path dir = ConfigsPage.inside("profiles/" + name);
      Path modules = ConfigsPage.inside("modules");
      if (dir == null || modules == null) {
         return new Result(false, "That name can't be used.");
      }

      for (Module module : Modules.all()) {
         module.settings().save();
      }

      try {
         Files.createDirectories(dir);
         int copied = 0;
         try (Stream<Path> files = Files.list(modules)) {
            for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".json") && Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).toList()) {
               Files.copy(file, dir.resolve(file.getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);
               copied++;
            }
         }

         return new Result(true, "Saved profile \"" + name + "\" (" + copied + " module files).");
      } catch (IOException e) {
         return new Result(false, "Could not save the profile: " + e.getMessage());
      }
   }

   public static Result load(String typed) {
      String name = cleanName(typed);
      Path dir = name.isEmpty() ? null : ConfigsPage.inside("profiles/" + name);
      Path modules = ConfigsPage.inside("modules");
      if (dir == null || modules == null || !Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
         return new Result(false, "That profile is gone.");
      }

      int loaded = 0;
      int skipped = 0;
      try (Stream<Path> files = Files.list(dir)) {
         Files.createDirectories(modules);
         for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".json") && Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).toList()) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (ConfigsPage.validate(text) != null) {
               skipped++;
               continue;
            }

            Files.copy(file, modules.resolve(file.getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);
            loaded++;
         }
      } catch (IOException e) {
         return new Result(false, "Could not load the profile: " + e.getMessage());
      }

      for (Module module : Modules.all()) {
         module.reloadSettings();
      }

      return new Result(true, "Loaded \"" + name + "\": " + loaded + " module files" + (skipped > 0 ? ", " + skipped + " skipped (invalid JSON)" : "") + ".");
   }

   public static Result delete(String typed) {
      String name = cleanName(typed);
      Path dir = name.isEmpty() ? null : ConfigsPage.inside("profiles/" + name);
      if (dir == null || !Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
         return new Result(false, "No profile called \"" + name + "\".");
      }

      try (Stream<Path> files = Files.list(dir)) {
         for (Path file : files.toList()) {
            if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
               Files.delete(file);
            }
         }

         Files.delete(dir);
         return new Result(true, "Deleted profile \"" + name + "\".");
      } catch (IOException e) {
         return new Result(false, "Could not delete the profile: " + e.getMessage());
      }
   }

   public static Path root() {
      return ConfigsPage.root();
   }

   public static void openFolder(Path dir) {
      ClickGui.openFolder(dir);
   }
}
