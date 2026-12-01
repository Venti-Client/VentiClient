package dev.venti.gui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.Modules;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiInputTextFlags;
import imgui.flag.ImGuiStyleVar;
import imgui.type.ImString;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;

/**
 * The Configs page of the Venti GUI: lists everything under config/venti, opens JSON files in an editor that checks
 * the JSON before saving (and reloads a module's settings after saving its file), and saves or loads named profiles
 * of all module settings. Every path is checked to stay inside config/venti.
 */
final class ConfigsPage {
   private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
   private static final long MAX_EDIT_BYTES = 2L * 1024L * 1024L;
   private static final int MAX_FILES = 3000;
   private static final int ERROR_INK = 0xFFF0707A;
   private static final int OK_INK = 0xFF7EE0A0;
   private final ImString search = new ImString(64);
   private final ImString profileName = new ImString(40);
   private ImString editor = new ImString(1024);
   private List<Entry> entries = new ArrayList<>();
   private List<Profile> profiles = new ArrayList<>();
   private long scannedAt;
   private String selected;
   private String original = "";
   private boolean editable;
   private String info = "";
   private String error;
   private String status;
   private boolean statusGood;
   private String armedDelete;
   private long armedAt;

   record Entry(String rel, String group, String label, long size, long modified) {
   }

   record Profile(String name, int files, long modified) {
   }

   static Path root() {
      return FabricLoader.getInstance().getConfigDir().resolve("venti").toAbsolutePath().normalize();
   }

   /** Resolves a path relative to config/venti, refusing anything that leaves it (.., absolute paths, links out). */
   static Path inside(String rel) {
      if (rel == null || rel.isBlank() || rel.indexOf('\0') >= 0 || rel.contains("..") || rel.contains(":") || rel.startsWith("/") || rel.startsWith("\\")) {
         return null;
      }

      Path root = root();
      Path path = root.resolve(rel).normalize();
      if (!path.startsWith(root) || path.equals(root)) {
         return null;
      }

      try {
         if (Files.exists(path, LinkOption.NOFOLLOW_LINKS) && !path.toRealPath().startsWith(root.toRealPath())) {
            return null;
         }
      } catch (IOException e) {
         return null;
      }

      return path;
   }

   /** Escape: from the editor back to the list (true), or nothing to go back from (false). */
   boolean back() {
      if (this.selected != null) {
         this.selected = null;
         return true;
      }

      return false;
   }

   /** Opens a file in the viewer (used by the page's rows; also handy for a dev preview). */
   void select(String rel) {
      Path path = inside(rel);
      this.error = null;
      this.status = null;
      this.info = "";
      this.selected = rel;
      this.editable = false;
      if (path == null || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
         this.info = "This file can't be opened.";
         return;
      }

      try {
         long size = Files.size(path);
         String lower = rel.toLowerCase(Locale.ROOT);
         if ((lower.endsWith(".json") || lower.endsWith(".mcmeta")) && size <= MAX_EDIT_BYTES) {
            this.original = Files.readString(path, StandardCharsets.UTF_8);
            this.setEditor(this.original);
            this.editable = true;
         } else {
            this.info = describe(path, lower, size);
         }
      } catch (IOException | RuntimeException e) {
         this.info = "Could not read the file: " + e.getMessage();
      }
   }

   private void setEditor(String text) {
      int capacity = Math.max(4096, text.getBytes(StandardCharsets.UTF_8).length * 2 + 1024);
      this.editor = new ImString(text, capacity);
      this.editor.inputData.isResizable = true;
   }

   void render(ClickGui gui, float s, int accent) {
      long now = System.currentTimeMillis();
      if (now - this.scannedAt > 3000L) {
         this.scan();
      }

      if (this.armedDelete != null && now - this.armedAt > 4000L) {
         this.armedDelete = null;
      }

      float pad = 24.0F * s;
      ImGui.setCursorPos(pad, 20.0F * s);
      float width = ImGui.getContentRegionAvailX() - pad;
      if (this.selected == null) {
         this.listView(s, accent, pad, width);
      } else {
         this.fileView(s, accent, pad, width);
      }
   }

   // ---- file list ----

   private void listView(float s, int accent, float pad, float width) {
      float hx = ImGui.getCursorScreenPosX();
      float hy = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      float tile = 40.0F * s;
      dl.addRectFilled(hx, hy, hx + tile, hy + tile, ClickGui.withAlphaAbgr(accent, 0.16F), 11.0F * s);
      dl.addRect(hx, hy, hx + tile, hy + tile, ClickGui.withAlphaAbgr(accent, 0.30F), 11.0F * s, 0, 1.0F);
      PanelsGui.drawIcon(dl, PanelsGui.Icon.FOLDER, hx + tile * 0.5F, hy + tile * 0.5F, 8.0F * s, accent);
      ImFont title = ImGuiManager.getInstance().titleFont();
      ImFont small = ImGuiManager.getInstance().smallFont();
      dl.addText(title, Math.round(22.0F * s), hx + tile + 14.0F * s, hy - 1.0F * s, ClickGui.abgr(ClickGui.TEXT), "Configs");
      long total = this.entries.stream().mapToLong(Entry::size).sum();
      dl.addText(small, Math.round(12.5F * s), hx + tile + 14.0F * s, hy + 26.0F * s, ClickGui.abgr(ClickGui.TEXT_DIM),
         "config/venti  ·  " + this.entries.size() + " files  ·  " + size(total));
      float bw = 104.0F * s;
      ImGui.setCursorScreenPos(hx + width - bw, hy + 5.0F * s);
      ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 10.0F * s, 7.0F * s);
      ImGui.pushStyleColor(ImGuiCol.Button, ClickGui.withAlphaAbgr(accent, 0.22F));
      ImGui.pushStyleColor(ImGuiCol.ButtonHovered, ClickGui.withAlphaAbgr(accent, 0.36F));
      if (ImGui.button("Open folder", bw, 0.0F)) {
         ClickGui.openFolder(root());
      }

      ImGui.popStyleColor(2);
      ImGui.setCursorScreenPos(hx + width - bw - 8.0F * s - 74.0F * s, hy + 5.0F * s);
      if (ImGui.button("Refresh", 74.0F * s, 0.0F)) {
         this.scan();
      }

      ImGui.popStyleVar();
      // Search.
      ImGui.setCursorScreenPos(hx, hy + tile + 16.0F * s);
      float sx = ImGui.getCursorScreenPosX();
      float sy = ImGui.getCursorScreenPosY();
      ImGui.setNextItemWidth(width);
      ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 30.0F * s, 8.0F * s);
      ImGui.pushStyleVar(ImGuiStyleVar.FrameRounding, 16.0F * s);
      ImGui.pushStyleColor(ImGuiCol.FrameBg, ClickGui.abgr(0x14FFFFFF));
      ImGui.inputTextWithHint("##cfg_search", "Search files", this.search);
      float sh = ImGui.getItemRectSizeY();
      ImGui.popStyleColor();
      ImGui.popStyleVar(2);
      ClickGui.drawMagnifier(dl, sx + 15.0F * s, sy + sh * 0.5F, 4.5F * s, ClickGui.abgr(ClickGui.TEXT_DIM), s);
      ImGui.setCursorScreenPos(hx, sy + sh + 16.0F * s);
      ImGui.dummy(0.0F, 0.0F);
      String query = this.search.get().strip().toLowerCase(Locale.ROOT);
      if (query.isEmpty()) {
         ImGui.setCursorPosX(pad);
         this.profilesCard(s, accent, width);
      }

      Map<String, List<Entry>> groups = new LinkedHashMap<>();
      for (Entry entry : this.entries) {
         if (query.isEmpty() || entry.rel.toLowerCase(Locale.ROOT).contains(query) || entry.label.toLowerCase(Locale.ROOT).contains(query)) {
            groups.computeIfAbsent(entry.group, k -> new ArrayList<>()).add(entry);
         }
      }

      if (groups.isEmpty()) {
         ImGui.setCursorPosX(pad);
         ImGui.textColored(ClickGui.abgr(ClickGui.TEXT_DIM), query.isEmpty() ? "No config files yet. Change a setting and they appear here." : "No files match \"" + query + "\".");
         return;
      }

      for (Map.Entry<String, List<Entry>> group : groups.entrySet()) {
         ImGui.setCursorPosX(pad);
         this.fileGroup(group.getKey(), group.getValue(), s, accent, width);
      }

      ImGui.dummy(0.0F, 16.0F * s);
   }

   private void fileGroup(String name, List<Entry> files, float s, int accent, float width) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      dl.addCircleFilled(x + 4.0F * s, y + 10.0F * s, 2.5F * s, accent);
      dl.addText(small, Math.round(12.5F * s), x + 13.0F * s, y + 2.5F * s, ClickGui.abgr(ClickGui.TEXT), name);
      float nw = small.calcTextSizeAX(12.5F * s, Float.MAX_VALUE, 0.0F, name);
      dl.addText(small, Math.round(11.0F * s), x + 21.0F * s + nw, y + 4.0F * s, ClickGui.abgr(ClickGui.TEXT_FAINT), String.valueOf(files.size()));
      float top = y + 24.0F * s;
      float rowH = 34.0F * s;
      float bottom = top + rowH * files.size();
      dl.addRectFilled(x, top, x + width, bottom, ClickGui.abgr(0x0BFFFFFF), 8.0F * s);
      dl.addRect(x, top, x + width, bottom, ClickGui.abgr(0x12FFFFFF), 8.0F * s, 0, 1.0F);
      for (int i = 0; i < files.size(); i++) {
         Entry entry = files.get(i);
         float ry = top + i * rowH;
         ImGui.setCursorScreenPos(x, ry);
         if (ImGui.invisibleButton("##file_" + entry.rel, width, rowH)) {
            this.select(entry.rel);
         }

         float hover = GuiAnim.approach("##file_" + entry.rel + "#hover", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
         if (hover > 0.01F) {
            dl.addRectFilled(x + 4.0F * s, ry + 3.0F * s, x + width - 4.0F * s, ry + rowH - 3.0F * s, ClickGui.withAlphaAbgr(accent, 0.12F * hover), 6.0F * s);
         }

         float ty = ry + (rowH - 13.0F * s) * 0.5F;
         String ext = extension(entry.rel);
         dl.addText(small, Math.round(10.5F * s), x + 12.0F * s, ty + 1.0F * s, ClickGui.withAlphaAbgr(accent, 0.9F), ext.isEmpty() ? "FILE" : ext.toUpperCase(Locale.ROOT));
         String meta = size(entry.size) + "    " + WHEN.format(Instant.ofEpochMilli(entry.modified));
         float mw = small.calcTextSizeAX(12.0F * s, Float.MAX_VALUE, 0.0F, meta);
         dl.addText(small, Math.round(12.0F * s), x + width - 14.0F * s - mw, ty, ClickGui.abgr(ClickGui.TEXT_FAINT), meta);
         float labelX = x + 58.0F * s;
         float room = x + width - 28.0F * s - mw - labelX;
         String label = ClickGui.ellipsize(entry.label, room * 0.55F, 13.0F * s);
         dl.addText(small, Math.round(13.0F * s), labelX, ty, ClickGui.abgr(ClickGui.TEXT), label);
         if (!entry.label.equals(entry.rel)) {
            float lw = small.calcTextSizeAX(13.0F * s, Float.MAX_VALUE, 0.0F, label);
            dl.addText(small, Math.round(11.5F * s), labelX + lw + 10.0F * s, ty + 1.0F * s, ClickGui.abgr(ClickGui.TEXT_FAINT),
               ClickGui.ellipsize(entry.rel, Math.max(10.0F, room - lw - 10.0F * s), 11.5F * s));
         }

         if (i < files.size() - 1) {
            dl.addLine(x + 12.0F * s, ry + rowH - 0.5F, x + width - 12.0F * s, ry + rowH - 0.5F, ClickGui.abgr(0x0CFFFFFF));
         }
      }

      ImGui.setCursorScreenPos(x, bottom + 14.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   // ---- profiles ----

   private void profilesCard(float s, int accent, float width) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      dl.addCircleFilled(x + 4.0F * s, y + 10.0F * s, 2.5F * s, accent);
      dl.addText(small, Math.round(12.5F * s), x + 13.0F * s, y + 2.5F * s, ClickGui.abgr(ClickGui.TEXT), "Profiles");
      dl.addText(small, Math.round(11.5F * s), x + 74.0F * s, y + 3.5F * s, ClickGui.abgr(ClickGui.TEXT_FAINT), "snapshots of every module's settings");
      float top = y + 24.0F * s;
      dl.channelsSplit(2);
      dl.channelsSetCurrent(1);
      float inner = width - 24.0F * s;
      ImGui.setCursorScreenPos(x + 12.0F * s, top + 10.0F * s);
      float saveW = 150.0F * s;
      ImGui.setNextItemWidth(inner - saveW - 8.0F * s);
      ImGui.inputTextWithHint("##profile_name", "Profile name, e.g. PvP or Recording", this.profileName);
      ImGui.sameLine(0.0F, 8.0F * s);
      ImGui.pushStyleColor(ImGuiCol.Button, ClickGui.withAlphaAbgr(accent, 0.22F));
      ImGui.pushStyleColor(ImGuiCol.ButtonHovered, ClickGui.withAlphaAbgr(accent, 0.36F));
      if (ImGui.button("Save current setup", saveW, 0.0F)) {
         this.saveProfile(this.profileName.get());
      }

      ImGui.popStyleColor(2);
      ImGui.dummy(0.0F, 8.0F * s);
      if (this.status != null && this.selected == null) {
         ImGui.setCursorScreenPos(x + 12.0F * s, ImGui.getCursorScreenPosY());
         ImGui.textColored(ClickGui.abgr(this.statusGood ? OK_INK : ERROR_INK), this.status);
         ImGui.dummy(0.0F, 6.0F * s);
      }

      for (Profile profile : this.profiles) {
         float ry = ImGui.getCursorScreenPosY();
         float rowH = 32.0F * s;
         float ty = ry + (rowH - 13.0F * s) * 0.5F;
         dl.addLine(x + 12.0F * s, ry, x + width - 12.0F * s, ry, ClickGui.abgr(0x0CFFFFFF));
         dl.addText(small, Math.round(13.0F * s), x + 14.0F * s, ty, ClickGui.abgr(ClickGui.TEXT), profile.name);
         float nw = small.calcTextSizeAX(13.0F * s, Float.MAX_VALUE, 0.0F, profile.name);
         dl.addText(small, Math.round(11.5F * s), x + 24.0F * s + nw, ty + 1.0F * s, ClickGui.abgr(ClickGui.TEXT_FAINT),
            profile.files + " files  ·  " + WHEN.format(Instant.ofEpochMilli(profile.modified)));
         boolean armed = profile.name.equals(this.armedDelete);
         float delW = (armed ? 118.0F : 64.0F) * s;
         float loadW = 64.0F * s;
         float by = ry + (rowH - ImGui.getFrameHeight()) * 0.5F;
         ImGui.setCursorScreenPos(x + width - 12.0F * s - delW, by);
         if (armed) {
            ImGui.pushStyleColor(ImGuiCol.Button, ClickGui.withAlphaAbgr(ClickGui.abgr(ERROR_INK), 0.35F));
         }

         if (ImGui.button((armed ? "Click to delete" : "Delete") + "##del_" + profile.name, delW, 0.0F)) {
            if (armed) {
               this.deleteProfile(profile.name);
               this.armedDelete = null;
            } else {
               this.armedDelete = profile.name;
               this.armedAt = System.currentTimeMillis();
            }
         }

         if (armed) {
            ImGui.popStyleColor();
         }

         ImGui.setCursorScreenPos(x + width - 12.0F * s - delW - 6.0F * s - loadW, by);
         if (ImGui.button("Load##load_" + profile.name, loadW, 0.0F)) {
            this.loadProfile(profile.name);
         }

         ImGui.setCursorScreenPos(x, ry + rowH);
         ImGui.dummy(0.0F, 0.0F);
      }

      if (this.profiles.isEmpty()) {
         ImGui.setCursorScreenPos(x + 14.0F * s, ImGui.getCursorScreenPosY());
         ImGui.textColored(ClickGui.abgr(ClickGui.TEXT_FAINT), "No profiles yet.");
         ImGui.dummy(0.0F, 4.0F * s);
      }

      ImGui.dummy(0.0F, 8.0F * s);
      float bottom = ImGui.getCursorScreenPosY();
      dl.channelsSetCurrent(0);
      dl.addRectFilled(x, top, x + width, bottom, ClickGui.abgr(0x0BFFFFFF), 8.0F * s);
      dl.addRect(x, top, x + width, bottom, ClickGui.abgr(0x12FFFFFF), 8.0F * s, 0, 1.0F);
      dl.channelsMerge();
      ImGui.setCursorScreenPos(x, bottom + 16.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   private static String profileDirName(String name) {
      String clean = name.replaceAll("[^A-Za-z0-9 _-]", "").strip();
      return clean.length() > 32 ? clean.substring(0, 32).strip() : clean;
   }

   private void saveProfile(String typed) {
      String name = profileDirName(typed);
      if (name.isEmpty()) {
         this.report(false, "Type a name first (letters, numbers, spaces, - and _).");
         return;
      }

      Path dir = inside("profiles/" + name);
      Path modules = inside("modules");
      if (dir == null || modules == null) {
         this.report(false, "That name can't be used.");
         return;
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

         this.profileName.set("");
         this.report(true, "Saved profile \"" + name + "\" (" + copied + " module files).");
      } catch (IOException e) {
         this.report(false, "Could not save the profile: " + e.getMessage());
      }

      this.scan();
   }

   private void loadProfile(String name) {
      Path dir = inside("profiles/" + profileDirName(name));
      Path modules = inside("modules");
      if (dir == null || modules == null || !Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
         this.report(false, "That profile is gone.");
         return;
      }

      int loaded = 0;
      int skipped = 0;
      try (Stream<Path> files = Files.list(dir)) {
         Files.createDirectories(modules);
         for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".json") && Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).toList()) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (validate(text) != null) {
               skipped++;
               continue;
            }

            Files.copy(file, modules.resolve(file.getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);
            loaded++;
         }
      } catch (IOException e) {
         this.report(false, "Could not load the profile: " + e.getMessage());
         return;
      }

      for (Module module : Modules.all()) {
         module.reloadSettings();
      }

      this.report(true, "Loaded \"" + name + "\": " + loaded + " module files" + (skipped > 0 ? ", " + skipped + " skipped (invalid JSON)" : "") + ".");
      this.scan();
   }

   private void deleteProfile(String name) {
      Path dir = inside("profiles/" + profileDirName(name));
      if (dir == null || !Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
         return;
      }

      try (Stream<Path> files = Files.list(dir)) {
         for (Path file : files.toList()) {
            if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
               Files.delete(file);
            }
         }

         Files.delete(dir);
         this.report(true, "Deleted profile \"" + name + "\".");
      } catch (IOException e) {
         this.report(false, "Could not delete the profile: " + e.getMessage());
      }

      this.scan();
   }

   // ---- viewer / editor ----

   private void fileView(float s, int accent, float pad, float width) {
      Path path = inside(this.selected);
      float hx = ImGui.getCursorScreenPosX();
      float hy = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      float bs = 30.0F * s;
      ImGui.setCursorScreenPos(hx, hy + 5.0F * s);
      boolean back = ImGui.invisibleButton("##cfg_back", bs, bs);
      float backHover = GuiAnim.approach("##cfg_back#hover", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
      float cx = hx + bs * 0.5F;
      float cy = hy + 5.0F * s + bs * 0.5F;
      dl.addRectFilled(hx, hy + 5.0F * s, hx + bs, hy + 5.0F * s + bs, GuiAnim.mix(ClickGui.abgr(0x18FFFFFF), ClickGui.withAlphaAbgr(accent, 0.3F), backHover), 9.0F * s);
      dl.addLine(cx + 2.5F * s, cy - 5.0F * s, cx - 2.5F * s, cy, ClickGui.abgr(ClickGui.TEXT), 1.8F * s);
      dl.addLine(cx - 2.5F * s, cy, cx + 2.5F * s, cy + 5.0F * s, ClickGui.abgr(ClickGui.TEXT), 1.8F * s);
      ImFont title = ImGuiManager.getInstance().titleFont();
      ImFont small = ImGuiManager.getInstance().smallFont();
      String fileName = this.selected.substring(this.selected.lastIndexOf('/') + 1);
      Entry entry = this.entries.stream().filter(e -> e.rel.equals(this.selected)).findFirst().orElse(null);
      String label = entry != null && !entry.label.equals(entry.rel) ? entry.label : fileName;
      float nameX = hx + bs + 12.0F * s;
      dl.addText(title, Math.round(20.0F * s), nameX, hy, ClickGui.abgr(ClickGui.TEXT), label);
      String meta = "config/venti/" + this.selected + (entry != null ? "  ·  " + size(entry.size) + "  ·  " + WHEN.format(Instant.ofEpochMilli(entry.modified)) : "");
      dl.addText(small, Math.round(12.0F * s), nameX, hy + 25.0F * s, ClickGui.abgr(ClickGui.TEXT_DIM), ClickGui.ellipsize(meta, width - (nameX - hx) - 150.0F * s, 12.0F * s));
      if (this.editable && !this.editor.get().equals(this.original)) {
         float lw = title.calcTextSizeAX(20.0F * s, Float.MAX_VALUE, 0.0F, label);
         dl.addCircleFilled(nameX + lw + 10.0F * s, hy + 11.0F * s, 3.0F * s, accent);
         dl.addText(small, Math.round(11.5F * s), nameX + lw + 18.0F * s, hy + 4.0F * s, accent, "unsaved");
      }

      ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 10.0F * s, 7.0F * s);
      float bw = 140.0F * s;
      ImGui.setCursorScreenPos(hx + width - bw, hy + 5.0F * s);
      if (ImGui.button("Open file's folder", bw, 0.0F) && path != null) {
         ClickGui.openFolder(path.getParent());
      }

      ImGui.popStyleVar();
      if (back) {
         this.selected = null;
         return;
      }

      ImGui.setCursorScreenPos(hx, hy + 52.0F * s);
      ImGui.dummy(0.0F, 0.0F);
      if (!this.editable) {
         float x = ImGui.getCursorScreenPosX();
         float y = ImGui.getCursorScreenPosY();
         float h = 92.0F * s;
         dl.addRectFilled(x, y, x + width, y + h, ClickGui.abgr(0x0BFFFFFF), 8.0F * s);
         dl.addRect(x, y, x + width, y + h, ClickGui.abgr(0x12FFFFFF), 8.0F * s, 0, 1.0F);
         ImGui.setCursorScreenPos(x + 16.0F * s, y + 14.0F * s);
         ImGui.pushTextWrapPos(ImGui.getCursorPosX() + width - 32.0F * s);
         ImGui.textWrapped(this.info);
         ImGui.popTextWrapPos();
         ImGui.setCursorScreenPos(x + 16.0F * s, ImGui.getCursorScreenPosY() + 8.0F * s);
         ImGui.textColored(ClickGui.abgr(ClickGui.TEXT_FAINT), "Only JSON files can be edited here.");
         ImGui.setCursorScreenPos(x, Math.max(y + h, ImGui.getCursorScreenPosY() + 14.0F * s) + 10.0F * s);
         ImGui.dummy(0.0F, 0.0F);
         return;
      }

      // Toolbar: Save, Revert, Format; then the message line.
      ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 12.0F * s, 6.0F * s);
      ImGui.setCursorPosX(pad);
      ImGui.pushStyleColor(ImGuiCol.Button, ClickGui.withAlphaAbgr(accent, 0.30F));
      ImGui.pushStyleColor(ImGuiCol.ButtonHovered, ClickGui.withAlphaAbgr(accent, 0.45F));
      if (ImGui.button("Save", 80.0F * s, 0.0F)) {
         this.save();
      }

      ImGui.popStyleColor(2);
      ImGui.sameLine(0.0F, 6.0F * s);
      if (ImGui.button("Revert", 80.0F * s, 0.0F)) {
         this.setEditor(this.original);
         this.error = null;
         this.report(true, "Reverted to the saved file.");
      }

      ImGui.sameLine(0.0F, 6.0F * s);
      if (ImGui.button("Format", 80.0F * s, 0.0F)) {
         String problem = validate(this.editor.get());
         if (problem != null) {
            this.error = problem;
         } else {
            this.error = null;
            this.setEditor(PRETTY.toJson(parse(this.editor.get())));
            this.report(true, "Formatted.");
         }
      }

      ImGui.popStyleVar();
      ImGui.sameLine(0.0F, 14.0F * s);
      float msgY = ImGui.getCursorScreenPosY() + (ImGui.getFrameHeight() - ImGui.getTextLineHeight()) * 0.5F + 2.0F * s;
      ImGui.setCursorScreenPos(ImGui.getCursorScreenPosX(), msgY);
      if (this.error != null) {
         ImGui.textColored(ClickGui.abgr(ERROR_INK), ClickGui.ellipsize("Not saved: " + this.error, width - 290.0F * s, 13.0F * s));
      } else if (this.status != null) {
         ImGui.textColored(ClickGui.abgr(this.statusGood ? OK_INK : ERROR_INK), ClickGui.ellipsize(this.status, width - 290.0F * s, 13.0F * s));
      } else {
         ImGui.textColored(ClickGui.abgr(ClickGui.TEXT_FAINT), "JSON is checked before it is written.");
      }

      ImGui.dummy(0.0F, 10.0F * s);
      ImGui.setCursorPosX(pad);
      float editorH = Math.max(220.0F * s, ImGui.getContentRegionAvailY() - 16.0F * s);
      ImFont mono = ImGuiManager.getInstance().monoFont();
      if (mono != null) {
         ImGui.pushFont(mono);
      }

      ImGui.pushStyleColor(ImGuiCol.FrameBg, ClickGui.abgr(0x66000000));
      ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 10.0F * s, 8.0F * s);
      if (ImGui.inputTextMultiline("##cfg_editor", this.editor, width, editorH, ImGuiInputTextFlags.AllowTabInput)) {
         this.error = null;
         this.status = null;
      }

      ImGui.popStyleVar();
      ImGui.popStyleColor();
      if (mono != null) {
         ImGui.popFont();
      }

      if (this.error != null) {
         float ex = ImGui.getItemRectMinX();
         float ey = ImGui.getItemRectMinY();
         dl.addRect(ex, ey, ex + ImGui.getItemRectSizeX(), ey + ImGui.getItemRectSizeY(), ClickGui.abgr(ERROR_INK), 6.0F * s, 0, 1.5F * s);
      }

      ImGui.dummy(0.0F, 12.0F * s);
   }

   private void save() {
      Path path = inside(this.selected);
      String text = this.editor.get();
      String problem = validate(text);
      if (problem != null) {
         this.error = problem;
         this.status = null;
         return;
      }

      if (path == null || Files.isSymbolicLink(path)) {
         this.error = "this file is outside config/venti.";
         return;
      }

      try {
         Path temp = path.resolveSibling(path.getFileName() + ".tmp");
         Files.writeString(temp, text, StandardCharsets.UTF_8);
         Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         this.original = text;
         this.error = null;
         Module module = this.moduleFor(this.selected);
         if (module != null) {
            module.reloadSettings();
            this.report(true, "Saved. " + module.name() + "'s settings were reloaded.");
         } else {
            this.report(true, "Saved. The module that owns this file reads it when it next loads it.");
         }
      } catch (IOException e) {
         this.error = "could not write the file: " + e.getMessage();
      }

      this.scan();
   }

   private Module moduleFor(String rel) {
      if (rel.startsWith("modules/") && rel.endsWith(".json") && rel.indexOf('/', 8) < 0) {
         String id = rel.substring(8, rel.length() - 5);
         for (Module module : Modules.all()) {
            if (module.id().equals(id)) {
               return module;
            }
         }
      }

      return null;
   }

   private void report(boolean good, String message) {
      this.statusGood = good;
      this.status = message;
   }

   /** Null if the text is one strict JSON value, else a message naming the line and column. */
   static String validate(String text) {
      try {
         parse(text);
         return null;
      } catch (RuntimeException e) {
         String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
         int cut = message.indexOf("\nSee ");
         if (cut > 0) {
            message = message.substring(0, cut);
         }

         return message.replace("com.google.gson.stream.MalformedJsonException: ", "").strip();
      }
   }

   @SuppressWarnings("deprecation")
   private static JsonElement parse(String text) {
      try (JsonReader reader = new JsonReader(new StringReader(text))) {
         reader.setLenient(false);
         JsonElement element = PRETTY.getAdapter(JsonElement.class).read(reader);
         if (reader.peek() != JsonToken.END_DOCUMENT) {
            throw new IllegalStateException("Unexpected text after the JSON value at " + reader.getPath() + " (" + position(text, reader) + ")");
         }

         return element;
      } catch (IOException e) {
         throw new IllegalStateException(e.getMessage(), e);
      }
   }

   private static String position(String text, JsonReader reader) {
      String where = reader.toString();
      int at = where.indexOf(" at line ");
      return at >= 0 ? where.substring(at + 4) : "end of the text";
   }

   // ---- scanning ----

   private void scan() {
      this.scannedAt = System.currentTimeMillis();
      Path root = root();
      List<Entry> found = new ArrayList<>();
      Map<String, String> names = new LinkedHashMap<>();
      for (Module module : Modules.all()) {
         names.put(module.id(), module.name());
      }

      if (Files.isDirectory(root)) {
         try (Stream<Path> walk = Files.walk(root, 5)) {
            walk.limit(MAX_FILES).forEach(path -> {
               try {
                  BasicFileAttributes attrs = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                  if (!attrs.isRegularFile()) {
                     return;
                  }

                  String rel = root.relativize(path).toString().replace('\\', '/');
                  if (rel.startsWith("profiles/") || rel.endsWith(".tmp")) {
                     return;
                  }

                  String group = groupOf(rel);
                  String label = rel;
                  if (group.equals("Modules")) {
                     String id = rel.substring(8, rel.length() - 5);
                     label = names.getOrDefault(id, id);
                  }

                  found.add(new Entry(rel, group, label, attrs.size(), attrs.lastModifiedTime().toMillis()));
               } catch (IOException ignored) {
               }
            });
         } catch (IOException | RuntimeException ignored) {
         }
      }

      List<String> order = List.of("Modules", "HUD layout", "Rivals", "Staff Helper", "Waypoints", "Images", "Characters", "Totem pack", "Lyrics cache", "Other");
      found.sort(Comparator.<Entry>comparingInt(e -> order.indexOf(e.group)).thenComparing(Entry::label, String.CASE_INSENSITIVE_ORDER));
      this.entries = found;
      List<Profile> saved = new ArrayList<>();
      Path dir = root.resolve("profiles");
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
      this.profiles = saved;
   }

   private static String groupOf(String rel) {
      String lower = rel.toLowerCase(Locale.ROOT);
      if (lower.startsWith("modules/") && lower.endsWith(".json") && lower.indexOf('/', 8) < 0) {
         return "Modules";
      } else if (lower.startsWith("hud") || lower.contains("/hud")) {
         return "HUD layout";
      } else if (lower.startsWith("rivals")) {
         return "Rivals";
      } else if (lower.startsWith("staff") || lower.startsWith("violations")) {
         return "Staff Helper";
      } else if (lower.startsWith("waypoint")) {
         return "Waypoints";
      } else if (lower.startsWith("images/")) {
         return "Images";
      } else if (lower.startsWith("characters/") || lower.startsWith("avatar")) {
         return "Characters";
      } else if (lower.startsWith("totem-pack/")) {
         return "Totem pack";
      } else if (lower.startsWith("lyrics-cache/")) {
         return "Lyrics cache";
      } else {
         return "Other";
      }
   }

   private static String extension(String rel) {
      int dot = rel.lastIndexOf('.');
      return dot > rel.lastIndexOf('/') ? rel.substring(dot + 1) : "";
   }

   static String size(long bytes) {
      if (bytes < 1024L) {
         return bytes + " B";
      } else if (bytes < 1024L * 1024L) {
         return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
      } else {
         return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
      }
   }

   /** Type, size and, for pictures, the dimensions (read from the header only). */
   private static String describe(Path path, String lower, long size) {
      String ext = extension(lower);
      String type = switch (ext) {
         case "png", "jpg", "jpeg", "gif" -> "Image (" + ext.toUpperCase(Locale.ROOT) + ")";
         case "ogg" -> "Sound (OGG)";
         case "anc" -> "Character animation (ANC)";
         case "ini" -> "Window layout (INI)";
         case "json", "mcmeta" -> "JSON, too large to edit here";
         default -> ext.isEmpty() ? "File" : ext.toUpperCase(Locale.ROOT) + " file";
      };
      StringBuilder out = new StringBuilder("Type: ").append(type).append("\nSize: ").append(size(size));
      if (ext.equals("png") || ext.equals("jpg") || ext.equals("jpeg") || ext.equals("gif")) {
         try (javax.imageio.stream.ImageInputStream in = javax.imageio.ImageIO.createImageInputStream(path.toFile())) {
            var readers = in == null ? null : javax.imageio.ImageIO.getImageReaders(in);
            if (readers != null && readers.hasNext()) {
               javax.imageio.ImageReader reader = readers.next();
               try {
                  reader.setInput(in, true, true);
                  out.append("\nDimensions: ").append(reader.getWidth(0)).append(" x ").append(reader.getHeight(0));
               } finally {
                  reader.dispose();
               }
            }
         } catch (IOException | RuntimeException | LinkageError ignored) {
         }
      }

      return out.toString();
   }
}
