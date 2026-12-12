package dev.venti.modules.waypoints;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.venti.compat.Fapi;
import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.gui.CustomPage;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.hud.AlertToasts;
import dev.venti.util.VentiChat;
import imgui.ImGui;
import imgui.flag.ImGuiColorEditFlags;
import imgui.type.ImInt;
import imgui.type.ImString;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class WaypointsModule extends Module implements CustomPage {
   private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath("venti", "keys"));
   private static final int DEATH_COLOR = 0xFFFF4444;
   private static final int[] PALETTE = {
      0xFF55FFFF, 0xFFFFAA00, 0xFF55FF55, 0xFFFF55FF, 0xFFFFFF55, 0xFF5599FF, 0xFFFF7777, 0xFFAAFFAA, 0xFFFFFFFF, 0xFFB088FF
   };

   private final BooleanSetting beam = this.add("beam", new BooleanSetting("Beam", true));
   private final BooleanSetting deathWaypoints = this.add("death-waypoints", new BooleanSetting("Death Waypoints", true));
   private final NumberSetting keepDeaths = this.add("keep-deaths", new NumberSetting("Keep Deaths", 3.0F, 1.0F, 10.0F).step(1.0F));
   private final BooleanSetting otherDimensions = this.add("other-dimensions", new BooleanSetting("Show Other Dimensions", false));
   private final BooleanSetting viewCone = this.add("only-in-view-cone", new BooleanSetting("Only In View Cone", false));
   private final NumberSetting coneAngle = this.add("cone-angle", new NumberSetting("Cone Angle", 30.0F, 5.0F, 90.0F).step(1.0F));
   private final NumberSetting maxDistance = this.add("max-distance", new NumberSetting("Max Distance", 0.0F, 0.0F, 20000.0F).step(50.0F));
   private final NumberSetting labelScale = this.add("label-scale", new NumberSetting("Label Scale", 1.0F, 0.5F, 2.0F).step(0.05F));
   private final BooleanSetting shareClickable = this.add("share-clickable", new BooleanSetting("Clickable Chat Coordinates", true));
   private final BooleanSetting share2D = this.add("share-2d", new BooleanSetting("Detect X Z Pairs", true));
   private final BooleanSetting shareChatLine = this.add("share-chat-line", new BooleanSetting("Waypoint Line Under Player Chat", true));
   private final BooleanSetting shareToast = this.add("share-toast", new BooleanSetting("Toast When Added", true));
   private final ModeSetting shareFormat = this.add("share-format", new ModeSetting("Share Format", "x: 1 y: 2 z: 3", "x: 1 y: 2 z: 3", "1 2 3", "1, 2, 3", "XYZ: 1 / 2 / 3"));
   private final BooleanSetting shareDimension = this.add("share-dimension", new BooleanSetting("Share Dimension", true));

   private final WaypointStore store = new WaypointStore();
   private final KeyMapping addKey;
   private final ImString nameBuffer = new ImString(128);
   private final ImInt intBuffer = new ImInt();
   private final float[] colorBuffer = new float[4];
   private long lastDeathAt;

   public WaypointsModule() {
      super("waypoints", "Waypoints", "Per-world waypoints with labels, beams and death points. Add with B (Controls > Venti) or /waypoint.", ModuleCategory.MISC, true);
      this.keepDeaths.visibleWhen(this.deathWaypoints::get);
      this.coneAngle.visibleWhen(this.viewCone::get);
      this.keepDeaths.onChange(this::trimDeaths);
      this.nameBuffer.inputData.isResizable = true;
      this.group("Waypoints/Display", this.beam, this.labelScale, this.otherDimensions, this.viewCone, this.coneAngle, this.maxDistance);
      this.group("Waypoints/Deaths", this.deathWaypoints, this.keepDeaths);
      this.group("Share/Chat", this.shareClickable, this.share2D, this.shareChatLine, this.shareToast);
      this.group("Share/Sending (-wp share)", this.shareFormat, this.shareDimension);
      WaypointShare.register();
      this.addKey = Fapi.registerKey(new KeyMapping("key.venti.add_waypoint", InputConstants.Type.KEYSYM, InputConstants.KEY_B, CATEGORY));

      ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> this.store.load(client, handler.getServerData())));
      ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(this.store::unload));
      ClientTickEvents.END_CLIENT_TICK.register(client -> this.store.tick());
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
         Fapi.literal("waypoint")
            .then(Fapi.literal("add")
               .executes(ctx -> this.commandAdd(ctx, null))
               .then(Fapi.argument("name", StringArgumentType.greedyString())
                  .executes(ctx -> this.commandAdd(ctx, StringArgumentType.getString(ctx, "name")))))
            .then(Fapi.literal("remove")
               .then(Fapi.argument("name", StringArgumentType.greedyString())
                  .suggests((ctx, builder) -> {
                     String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
                     for (Waypoint w : this.store.all()) {
                        if (w.name.toLowerCase(Locale.ROOT).startsWith(typed)) {
                           builder.suggest(w.name);
                        }
                     }

                     return builder.buildFuture();
                  })
                  .executes(ctx -> this.commandRemove(ctx, StringArgumentType.getString(ctx, "name")))))
            .then(Fapi.literal("list").executes(this::commandList))
      ));
      ImGuiManager.getInstance().addHudRenderer(() -> WaypointRenderer.renderLabels(this), () -> WaypointRenderer.hasLabelWork(this));
   }

   public static WaypointsModule get() {
      return Modules.get(WaypointsModule.class);
   }

   WaypointStore store() {
      return this.store;
   }

   boolean beam() {
      return this.beam.get();
   }

   boolean showOtherDimensions() {
      return this.otherDimensions.get();
   }

   boolean onlyInViewCone() {
      return this.viewCone.get();
   }

   float coneAngle() {
      return this.coneAngle.get();
   }

   double maxDistance() {
      return this.maxDistance.get();
   }

   float labelScale() {
      return this.labelScale.get();
   }

   boolean shareClickable() {
      return this.shareClickable.get();
   }

   boolean share2D() {
      return this.share2D.get();
   }

   boolean shareChatLine() {
      return this.shareChatLine.get();
   }

   public Waypoint addShared(String sender, int x, int y, int z, boolean flat) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null || !this.store.loaded()) {
         VentiChat.error("Join a world to add waypoints.");
         return null;
      }

      int height = flat ? mc.player.getBlockY() : y;
      String base = sender == null || sender.isBlank() ? "Shared" : sender.trim();
      String name = base;
      int n = 2;
      while (this.findByName(name) != null) {
         Waypoint same = this.findByName(name);
         if (same.x == x && same.z == z && (flat || same.y == height)) {
            this.toastShared(same, true);
            return same;
         }

         name = base + " " + n++;
      }

      int normal = 0;
      for (Waypoint w : this.store.all()) {
         if (!w.death) {
            normal++;
         }
      }

      Waypoint w = new Waypoint(name, x, height, z, mc.level.dimension().identifier().toString(), PALETTE[normal % PALETTE.length], false);
      this.store.all().add(w);
      this.store.changed();
      ImGuiManager.getInstance().requestGlyphs(w.name);
      this.toastShared(w, false);
      return w;
   }

   private void toastShared(Waypoint w, boolean existing) {
      if (this.shareToast.get()) {
         AlertToasts.show(new ItemStack(Items.RECOVERY_COMPASS), existing ? "Waypoint already saved" : "Waypoint added", w.name + "  " + w.coords() + "  " + w.dimensionTag(), w.color);
      }

      this.chat(Component.literal(existing ? "already have " : "added ").withStyle(ChatFormatting.GRAY).append(Component.literal(w.name).withColor(w.color & 0xFFFFFF))
         .append(Component.literal(" at " + w.coords() + " (" + w.dimensionTag() + ")").withStyle(ChatFormatting.GRAY)));
   }

   public String shareText(String name, int x, int y, int z, String dimension) {
      String coords = switch (this.shareFormat.get()) {
         case "1 2 3" -> x + " " + y + " " + z;
         case "1, 2, 3" -> x + ", " + y + ", " + z;
         case "XYZ: 1 / 2 / 3" -> "XYZ: " + x + " / " + y + " / " + z;
         default -> "x: " + x + " y: " + y + " z: " + z;
      };
      String out = name == null || name.isBlank() ? coords : name.trim() + " - " + coords;
      if (this.shareDimension.get() && dimension != null) {
         out += " (" + dimensionName(dimension) + ")";
      }

      return out;
   }

   private static String dimensionName(String dimension) {
      return switch (dimension) {
         case Waypoint.OVERWORLD -> "Overworld";
         case Waypoint.NETHER -> "Nether";
         case Waypoint.END -> "End";
         default -> Waypoint.tag(dimension);
      };
   }

   public void chatCommand(String p, String rest) {
      String text = rest == null ? "" : rest.strip();
      int space = text.indexOf(' ');
      String action = (space < 0 ? text : text.substring(0, space)).toLowerCase(Locale.ROOT);
      String name = space < 0 ? "" : text.substring(space + 1).strip().replace("\"", "");
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null || !this.store.loaded()) {
         VentiChat.error("Join a world first.");
         return;
      }

      switch (action) {
         case "share", "s" -> {
            String line;
            if (name.isEmpty()) {
               line = this.shareText(null, mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ(), mc.level.dimension().identifier().toString());
            } else {
               Waypoint w = this.findByName(name);
               if (w == null) {
                  VentiChat.error("No waypoint named \"" + name + "\".");
                  return;
               }

               line = this.shareText(w.name, w.x, w.y, w.z, w.dimension);
            }

            WaypointShare.openChatWith(line);
         }
         case "add", "a" -> {
            Waypoint w = this.addAtPlayer(name.isEmpty() ? null : name);
            if (w != null) {
               this.toastShared(w, false);
            }
         }
         case "remove", "del" -> {
            Waypoint w = this.findByName(name);
            if (w == null) {
               VentiChat.error("No waypoint named \"" + name + "\".");
               return;
            }

            this.store.all().remove(w);
            this.store.changed();
            VentiChat.send(Component.literal("Removed " + w.name).withStyle(ChatFormatting.GRAY));
         }
         case "list", "" -> {
            List<Waypoint> all = this.store.all();
            if (all.isEmpty()) {
               VentiChat.send(Component.literal("No waypoints in this world.").withStyle(ChatFormatting.GRAY));
               return;
            }

            VentiChat.send(Component.literal(all.size() + " waypoint(s), click one to share it:").withStyle(ChatFormatting.GRAY));
            for (Waypoint w : all) {
               Mc.chatMessage(Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY)
                  .append(dev.venti.modules.commands.ChatCommands.suggest(p + "wp share " + w.name, w.name).withColor(w.color & 0xFFFFFF))
                  .append(Component.literal(" " + w.coords() + " (" + w.dimensionTag() + ")").withStyle(ChatFormatting.GRAY)));
            }
         }
         default -> VentiChat.send(Component.literal("Usage: ").withStyle(VentiChat.color(VentiChat.RED))
            .append(dev.venti.modules.commands.ChatCommands.suggest(p + "wp <share|add|remove|list> [name]")));
      }
   }

   public List<String> names() {
      List<String> out = new ArrayList<>();
      for (Waypoint w : this.store.all()) {
         out.add(w.name.indexOf(' ') >= 0 ? "\"" + w.name + "\"" : w.name);
      }

      return out;
   }

   @Override
   protected void onEnable() {
      while (this.addKey.consumeClick()) {
      }
   }

   @Override
   protected void onTick() {
      Minecraft mc = Minecraft.getInstance();
      boolean pressed = false;
      while (this.addKey.consumeClick()) {
         pressed = true;
      }

      if (pressed && Mc.screen() == null && mc.player != null && this.store.loaded()) {
         Waypoint w = this.addAtPlayer(null);
         if (w != null) {
            this.chat(Component.literal("added ").withStyle(ChatFormatting.GRAY).append(Component.literal(w.name).withColor(w.color & 0xFFFFFF))
               .append(Component.literal(" at " + w.coords()).withStyle(ChatFormatting.GRAY)));
         }
      }
   }

   public void render3D(float partialTick) {
      WaypointRenderer.renderBeams(this, partialTick);
   }

   public void onPlayerDeath() {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (!this.isEnabled() || !this.deathWaypoints.get() || player == null || mc.level == null || !this.store.loaded()) {
         return;
      }

      long now = System.currentTimeMillis();
      if (now - this.lastDeathAt < 1000L) {
         return;
      }

      this.lastDeathAt = now;
      Waypoint w = new Waypoint(
         "Death", player.getBlockX(), player.getBlockY(), player.getBlockZ(), mc.level.dimension().identifier().toString(), DEATH_COLOR, true
      );
      this.store.all().add(w);
      this.trimDeaths();
      this.store.changed();
      this.store.saveNow();
      this.chat(Component.literal("death point saved at " + w.coords()).withStyle(ChatFormatting.GRAY));
   }

   private void trimDeaths() {
      int keep = Math.round(this.keepDeaths.get());
      List<Waypoint> deaths = new ArrayList<>();
      for (Waypoint w : this.store.all()) {
         if (w.death) {
            deaths.add(w);
         }
      }

      if (deaths.size() > keep) {
         deaths.sort((a, b) -> Long.compare(a.created, b.created));
         for (int i = 0; i < deaths.size() - keep; i++) {
            this.store.all().remove(deaths.get(i));
         }

         this.store.changed();
      }
   }

   private Waypoint addAtPlayer(String name) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player == null || mc.level == null || !this.store.loaded()) {
         return null;
      }

      int normal = 0;
      for (Waypoint w : this.store.all()) {
         if (!w.death) {
            normal++;
         }
      }

      if (name == null || name.isBlank()) {
         int n = normal + 1;
         while (this.findByName("Waypoint " + n) != null) {
            n++;
         }

         name = "Waypoint " + n;
      }

      Waypoint w = new Waypoint(
         name.trim(), player.getBlockX(), player.getBlockY(), player.getBlockZ(), mc.level.dimension().identifier().toString(), PALETTE[normal % PALETTE.length], false
      );
      this.store.all().add(w);
      this.store.changed();
      ImGuiManager.getInstance().requestGlyphs(w.name);
      return w;
   }

   private Waypoint findByName(String name) {
      for (Waypoint w : this.store.all()) {
         if (w.name.equalsIgnoreCase(name)) {
            return w;
         }
      }

      return null;
   }

   private int commandAdd(CommandContext<FabricClientCommandSource> ctx, String name) {
      if (!this.store.loaded()) {
         ctx.getSource().sendError(VentiChat.line(Component.literal("Not in a world.").withStyle(VentiChat.color(VentiChat.RED))));
         return 0;
      }

      Waypoint w = this.addAtPlayer(name);
      if (w == null) {
         ctx.getSource().sendError(VentiChat.line(Component.literal("Could not add a waypoint here.").withStyle(VentiChat.color(VentiChat.RED))));
         return 0;
      }

      ctx.getSource().sendFeedback(VentiChat.line(Component.empty().append(Component.literal("Added ").withStyle(ChatFormatting.GRAY))
         .append(Component.literal(w.name).withColor(w.color & 0xFFFFFF))
         .append(Component.literal(" at " + w.coords() + " (" + w.dimensionTag() + ")").withStyle(ChatFormatting.GRAY))));
      return Command.SINGLE_SUCCESS;
   }

   private int commandRemove(CommandContext<FabricClientCommandSource> ctx, String name) {
      Waypoint w = this.findByName(name.trim());
      if (w == null) {
         ctx.getSource().sendError(VentiChat.line(Component.literal("No waypoint named \"" + name + "\".").withStyle(VentiChat.color(VentiChat.RED))));
         return 0;
      }

      this.store.all().remove(w);
      this.store.changed();
      ctx.getSource().sendFeedback(VentiChat.line(Component.empty().append(Component.literal("Removed " + w.name).withStyle(ChatFormatting.GRAY))));
      return Command.SINGLE_SUCCESS;
   }

   private int commandList(CommandContext<FabricClientCommandSource> ctx) {
      List<Waypoint> all = this.store.all();
      if (all.isEmpty()) {
         ctx.getSource().sendFeedback(VentiChat.line(Component.empty().append(Component.literal("No waypoints in this world.").withStyle(ChatFormatting.GRAY))));
         return Command.SINGLE_SUCCESS;
      }

      ctx.getSource().sendFeedback(VentiChat.line(Component.empty().append(Component.literal(all.size() + " waypoint(s):").withStyle(ChatFormatting.GRAY))));
      LocalPlayer player = Minecraft.getInstance().player;
      String here = Minecraft.getInstance().level != null ? Minecraft.getInstance().level.dimension().identifier().toString() : "";
      for (Waypoint w : all) {
         String distance = "";
         if (player != null && here.equals(w.dimension)) {
            double dx = w.x + 0.5 - player.getX();
            double dy = w.y - player.getY();
            double dz = w.z + 0.5 - player.getZ();
            distance = ", " + WaypointRenderer.formatDistance(Math.sqrt(dx * dx + dy * dy + dz * dz));
         }

         ctx.getSource().sendFeedback(Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY)
            .append(Component.literal(w.name).withColor(w.color & 0xFFFFFF))
            .append(Component.literal(" " + w.coords() + " (" + w.dimensionTag() + distance + ")" + (w.visible ? "" : " [hidden]")).withStyle(ChatFormatting.GRAY)));
      }

      return Command.SINGLE_SUCCESS;
   }

   @Override
   public void renderPage(float width, float scale, int accent) {
      float startX = ImGui.getCursorPosX();
      float spacing = ImGui.getStyle().getItemSpacingX();
      if (!this.store.loaded()) {
         ImGui.textDisabled("Join a world to edit its waypoints.");
         return;
      }

      if (ImGui.button("Add at my position", width, 0.0F)) {
         this.addAtPlayer(null);
      }

      List<Waypoint> all = this.store.all();
      if (all.isEmpty()) {
         ImGui.setCursorPosX(startX);
         ImGui.textDisabled("No waypoints in this world yet.");
         return;
      }

      boolean wide = width >= 420.0F * scale;
      float frame = ImGui.getFrameHeight();
      Waypoint remove = null;
      for (int i = 0; i < all.size(); i++) {
         Waypoint w = all.get(i);
         ImGui.pushID(i);
         ImGui.setCursorPosX(startX);
         ImGui.separator();
         ImGui.setCursorPosX(startX);

         this.colorBuffer[0] = (w.color >> 16 & 0xFF) / 255.0F;
         this.colorBuffer[1] = (w.color >> 8 & 0xFF) / 255.0F;
         this.colorBuffer[2] = (w.color & 0xFF) / 255.0F;
         this.colorBuffer[3] = (w.color >>> 24 & 0xFF) / 255.0F;
         if (ImGui.colorEdit4("##color", this.colorBuffer, ImGuiColorEditFlags.NoInputs | ImGuiColorEditFlags.NoLabel | ImGuiColorEditFlags.AlphaBar)) {
            w.color = channel(this.colorBuffer[3]) << 24 | channel(this.colorBuffer[0]) << 16 | channel(this.colorBuffer[1]) << 8 | channel(this.colorBuffer[2]);
            this.store.changed();
         }

         ImGui.sameLine();
         if (ImGui.checkbox("##visible", w.visible)) {
            w.visible = !w.visible;
            this.store.changed();
         }

         ImGui.sameLine();
         this.nameBuffer.set(w.name);
         ImGui.setNextItemWidth(Math.max(40.0F * scale, startX + width - ImGui.getCursorPosX()));
         if (ImGui.inputText("##name", this.nameBuffer)) {
            w.name = this.nameBuffer.get();
            this.store.changed();
         }

         if (ImGui.isItemDeactivatedAfterEdit()) {
            ImGuiManager.getInstance().requestGlyphs(w.name);
         }

         ImGui.setCursorPosX(startX);
         String tag = w.dimensionTag() + (w.death ? " †" : "");
         float tagW = ImGui.calcTextSize(tag).x;
         float copyW = ImGui.calcTextSize("Copy").x + ImGui.getStyle().getFramePaddingX() * 2.0F;
         float delW = ImGui.calcTextSize("Del").x + ImGui.getStyle().getFramePaddingX() * 2.0F;
         float coordsW = wide ? width - tagW - copyW - delW - spacing * 3.0F : width;
         float fieldW = Math.max(24.0F * scale, (coordsW - spacing * 2.0F) / 3.0F);
         w.x = this.intField("##x", w.x, fieldW);
         ImGui.sameLine();
         w.y = this.intField("##y", w.y, fieldW);
         ImGui.sameLine();
         w.z = this.intField("##z", w.z, fieldW);
         if (wide) {
            ImGui.sameLine();
         } else {
            ImGui.setCursorPosX(startX);
         }

         ImGui.alignTextToFramePadding();
         ImGui.textDisabled(tag);
         ImGui.sameLine();
         if (!wide) {
            ImGui.setCursorPosX(startX + width - copyW - delW - spacing);
         }

         if (ImGui.button("Copy", copyW, frame)) {
            Minecraft.getInstance().keyboardHandler.setClipboard(w.coords());
         }

         ImGui.sameLine();
         if (ImGui.button("Del", delW, frame)) {
            remove = w;
         }

         ImGui.popID();
      }

      if (remove != null) {
         all.remove(remove);
         this.store.changed();
      }
   }

   private int intField(String id, int value, float width) {
      this.intBuffer.set(value);
      ImGui.setNextItemWidth(width);
      if (ImGui.inputInt(id, this.intBuffer, 0, 0) && this.intBuffer.get() != value) {
         this.store.changed();
         return this.intBuffer.get();
      }

      return value;
   }

   private static int channel(float v) {
      return Math.max(0, Math.min(255, Math.round(v * 255.0F)));
   }
}
