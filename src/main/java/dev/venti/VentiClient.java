package dev.venti;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;
import dev.venti.compat.Fapi;
import dev.venti.compat.Mc;
import dev.venti.gui.ClickGuiScreen;
import dev.venti.gui.Theme;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Modules;
import dev.venti.modules.character.AvatarModule;
import dev.venti.modules.combatfx.DamageNumbersModule;
import dev.venti.modules.combatfx.HitColorModule;
import dev.venti.modules.combatfx.HitMarkersModule;
import dev.venti.modules.chatformat.ChatFormatModule;
import dev.venti.modules.commands.CommandsModule;
import dev.venti.modules.discord.DiscordPresenceModule;
import dev.venti.modules.emoji.EmojiModule;
import dev.venti.modules.friends.FriendsModule;
import dev.venti.modules.misc.WordAlertModule;
import dev.venti.modules.party.PartyModule;
import dev.venti.modules.glow.PlayerGlowModule;
import dev.venti.modules.hand.CustomGlintModule;
import dev.venti.modules.hand.HandGlowModule;
import dev.venti.modules.hand.SwingAnimationModule;
import dev.venti.modules.hand.SwingSpeedModule;
import dev.venti.modules.hand.ViewmodelArmModule;
import dev.venti.modules.hand.ViewmodelModule;
import dev.venti.modules.hitfx.HitFxModule;
import dev.venti.modules.killfx.KillEffectsModule;
import dev.venti.modules.rivals.RivalsModule;
import dev.venti.modules.hud.FpsCounterModule;
import dev.venti.modules.hud.HotkeysModule;
import dev.venti.modules.hud.HudModule;
import dev.venti.modules.hud.HudRenderer;
import dev.venti.modules.hud.KillstreakModule;
import dev.venti.modules.hud.MentionsModule;
import dev.venti.modules.hud.ToggleToastModule;
import dev.venti.modules.hud.WeatherNotifierModule;
import dev.venti.modules.sky.CustomSkyModule;
import dev.venti.modules.staff.StaffHelperModule;
import dev.venti.modules.spotify.SpotifyHud;
import dev.venti.modules.spotify.hud.SpotifyHudRenderer;
import dev.venti.modules.spotify.spotify.SpotifyWindow;
import dev.venti.modules.streamhider.StreamHiderModule;
import dev.venti.modules.totem.CustomTotemModule;
import dev.venti.modules.view.CopyCoordsModule;
import dev.venti.modules.view.CustomCrosshairModule;
import dev.venti.modules.view.CustomFovModule;
import dev.venti.modules.view.FreelookModule;
import dev.venti.modules.view.FullbrightModule;
import dev.venti.modules.view.NameProtectModule;
import dev.venti.modules.view.HideArmorModule;
import dev.venti.modules.view.NametagBadgesModule;
import dev.venti.modules.view.NametagsModule;
import dev.venti.modules.view.NoRenderModule;
import dev.venti.modules.view.SkinChangeModule;
import dev.venti.modules.view.SprintModule;
import dev.venti.modules.view.ZoomModule;
import dev.venti.modules.waypoints.WaypointsModule;
import dev.venti.modules.world.AuroraSkyModule;
import dev.venti.modules.world.BlockBreakingModule;
import dev.venti.modules.world.BlockOverlayModule;
import dev.venti.modules.world.ChunkBordersModule;
import dev.venti.modules.world.ColorGradingModule;
import dev.venti.modules.world.EffectParticlesModule;
import dev.venti.modules.world.EntityTrailsModule;
import dev.venti.modules.world.MotionBlurModule;
import dev.venti.modules.world.TimeChangerModule;
import dev.venti.modules.world.TotemGhostModule;
import dev.venti.modules.player.LowFireModule;
import dev.venti.modules.player.LowShieldModule;
import dev.venti.modules.player.ShieldTotemStatusModule;
import dev.venti.util.VentiChat;
import dev.venti.util.VentiRanks;
import dev.venti.modules.friends.VentiRanksModule;
import dev.venti.modules.friends.CustomRanksModule;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
//? if >=26.3 {
//?} else {
import org.lwjgl.glfw.GLFW;
//?}

public final class VentiClient implements ClientModInitializer {
   private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("venti", "keys"));
   private KeyMapping openGui;
   private KeyMapping openCommand;
   private KeyMapping playPause;
   private KeyMapping next;
   private KeyMapping previous;
   private static boolean openRequested;
   private boolean devOpenPending = Boolean.getBoolean("venti.openGui");
   private boolean backendNoted;

   @Override
   public void onInitializeClient() {
      VentiRanks.load();
      Modules.register(new Theme());
      Modules.register(new SpotifyHud());
      Modules.register(new dev.venti.modules.visualiser.BassVisualiserModule());
      Modules.register(new AvatarModule());
      Modules.register(new HitFxModule());
      Modules.register(new KillEffectsModule());
      Modules.register(new DamageNumbersModule());
      Modules.register(new HitColorModule());
      Modules.register(new HitMarkersModule());
      Modules.register(new DiscordPresenceModule());
      Modules.register(new CustomSkyModule());
      Modules.register(new CustomTotemModule()).prepare();
      Modules.register(new ViewmodelArmModule());
      Modules.register(new HandGlowModule());
      Modules.register(new PlayerGlowModule());
      Modules.register(new ViewmodelModule());
      Modules.register(new SwingAnimationModule());
      Modules.register(new SwingSpeedModule());
      Modules.register(new CustomGlintModule());
      Modules.register(new AuroraSkyModule());
      Modules.register(new ColorGradingModule());
      Modules.register(new MotionBlurModule());
      Modules.register(new BlockOverlayModule());
      Modules.register(new BlockBreakingModule());
      Modules.register(new ChunkBordersModule());
      Modules.register(new EntityTrailsModule());
      Modules.register(new EffectParticlesModule());
      Modules.register(new TotemGhostModule());
      Modules.register(new TimeChangerModule());
      Modules.register(new StreamHiderModule());
      Modules.register(new HudModule());
      Modules.register(new HotkeysModule());
      Modules.register(new FpsCounterModule());
      Modules.register(new RivalsModule());
      Modules.register(new WeatherNotifierModule());
      Modules.register(new KillstreakModule());
      Modules.register(new dev.venti.modules.hud.SessionStatsModule());
      Modules.register(new MentionsModule());
      Modules.register(new ToggleToastModule());
      Modules.register(new dev.venti.modules.hud.FoodPreviewModule());
      Modules.register(new dev.venti.modules.hud.ArmorAlertsModule());
      Modules.register(new ZoomModule());
      Modules.register(new CustomFovModule());
      Modules.register(new FreelookModule());
      Modules.register(new FullbrightModule());
      Modules.register(new NoRenderModule());
      Modules.register(new LowFireModule());
      Modules.register(new LowShieldModule());
      Modules.register(new dev.venti.modules.totem.SmallTotemModule());
      Modules.register(new ShieldTotemStatusModule());
      Modules.register(new CustomCrosshairModule());
      Modules.register(new NametagsModule());
      Modules.register(new NametagBadgesModule());
      Modules.register(new HideArmorModule());
      Modules.register(new SprintModule());
      Modules.register(new WordAlertModule());
      Modules.register(new dev.venti.modules.misc.BullyingModule());
      Modules.register(new dev.venti.modules.youtube.YoutubeModule());
      Modules.register(new dev.venti.modules.chess.ChessModule());
      Modules.register(new dev.venti.modules.misc.WordCounterModule());
      Modules.register(new CopyCoordsModule());
      Modules.register(new dev.venti.modules.screenshot.ScreenshotPlusModule());
      Modules.register(new NameProtectModule());
      Modules.register(new SkinChangeModule());
      Modules.register(new WaypointsModule());
      Modules.register(new EmojiModule());
      Modules.register(new StaffHelperModule());
      Modules.register(new FriendsModule());
      Modules.register(new VentiRanksModule());
      Modules.register(new CustomRanksModule());
      Modules.register(new PartyModule());
      Modules.register(new CommandsModule());
      Modules.register(new ChatFormatModule());
      this.openGui = register("key.venti.gui", InputConstants.KEY_RSHIFT);
      this.openCommand = register("key.venti.command", InputConstants.KEY_MINUS);
      //? if >=26.3 {
      /*this.playPause = register("key.venti.play_pause", InputConstants.UNKNOWN.getValue());
      this.next = register("key.venti.next", InputConstants.UNKNOWN.getValue());
      this.previous = register("key.venti.previous", InputConstants.UNKNOWN.getValue());
      *///?} else {
      this.playPause = register("key.venti.play_pause", GLFW.GLFW_KEY_UNKNOWN);
      this.next = register("key.venti.next", GLFW.GLFW_KEY_UNKNOWN);
      this.previous = register("key.venti.previous", GLFW.GLFW_KEY_UNKNOWN);
      //?}
      SpotifyHudRenderer spotify = SpotifyHudRenderer.getInstance();
      ImGuiManager.getInstance().addHudRenderer(HudRenderer.getInstance()::render, HudRenderer.getInstance()::hasWork);
      FpsCounterModule fps = FpsCounterModule.get();
      ToggleToastModule toast = ToggleToastModule.get();
      ImGuiManager.getInstance().addHudRenderer(toast::render, toast::hasWork);
      dev.venti.modules.hud.ArmorAlertsModule armorAlerts = dev.venti.modules.hud.ArmorAlertsModule.get();
      ImGuiManager.getInstance().addHudRenderer(armorAlerts::render, armorAlerts::hasWork);
      ImGuiManager.getInstance().addHudRenderer(dev.venti.modules.hud.AlertToasts::render, dev.venti.modules.hud.AlertToasts::hasWork);
      dev.venti.modules.misc.WordCounterModule words = dev.venti.modules.misc.WordCounterModule.get();
      ImGuiManager.getInstance().addHudRenderer(words::render, words::hasWork);
      BlockBreakingModule breaking = BlockBreakingModule.get();
      ImGuiManager.getInstance().addHudRenderer(breaking::render, breaking::hasWork);
      ImGuiManager.getInstance().addHudRenderer(() -> fps.render(ClickGuiScreen.editingHud()), () -> fps.hasWork(ClickGuiScreen.editingHud()));
      ShieldTotemStatusModule status = ShieldTotemStatusModule.get();
      ImGuiManager.getInstance().addHudRenderer(status::render, status::hasWork);
      dev.venti.modules.hud.SessionStatsModule session = dev.venti.modules.hud.SessionStatsModule.get();
      ImGuiManager.getInstance().addHudRenderer(() -> session.render(ClickGuiScreen.editingHud()), () -> session.hasWork(ClickGuiScreen.editingHud()));
      RivalsModule rivals = RivalsModule.get();
      ImGuiManager.getInstance().addHudRenderer(() -> rivals.render(ClickGuiScreen.editingHud()), () -> rivals.hasWork(ClickGuiScreen.editingHud()));
      ImGuiManager.getInstance().addHudRenderer(() -> spotify.render(ClickGuiScreen.editingHud()), () -> spotify.hasWork(ClickGuiScreen.editingHud()));
      //? if >=26.1 {
      dev.venti.compat.LevelHooks.register();
      //?}
      ClientLifecycleEvents.CLIENT_STARTED.register(client -> Modules.startAll());
      ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Modules.stopAll());
      ClientTickEvents.END_CLIENT_TICK.register(this::tick);
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
         Fapi.literal("venti").executes(context -> {
            openRequested = true;
            return Command.SINGLE_SUCCESS;
         })
      ));
   }

   public static void requestMenu() {
      openRequested = true;
   }

   private static KeyMapping register(String name, int key) {
      return Fapi.registerKey(new KeyMapping(name, InputConstants.Type.KEYSYM, key, CATEGORY));
   }

   private void tick(Minecraft client) {
      while (this.openGui.consumeClick()) {
         openRequested = true;
      }

      while (this.openCommand.consumeClick()) {
         dev.venti.modules.commands.CommandsModule commands = dev.venti.modules.commands.CommandsModule.get();
         if (commands != null && commands.isEnabled() && Mc.screen() == null && client.player != null) {
            Mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen(commands.prefix(), false));
         }
      }

      if (this.devOpenPending && Mc.screen() instanceof net.minecraft.client.gui.screens.TitleScreen) {
         this.devOpenPending = false;
         ImGuiManager.getInstance().requestGlyphs("가나다 あいう 漢字");
         Mc.setScreen(new ClickGuiScreen());
      }

      if (!this.backendNoted && client.player != null && !Mc.openGl()) {
         this.backendNoted = true;
         VentiChat.info("Venti's menu and HUD need the OpenGL renderer, so they are hidden on this graphics API. Switch to OpenGL in Video Settings > Graphics API.");
      }

      if (openRequested && Mc.screen() == null) {
         openRequested = false;
         if (Mc.openGl()) {
            Mc.setScreen(new ClickGuiScreen());
         } else if (client.player != null) {
            VentiChat.error("The menu needs the OpenGL renderer (Video Settings > Graphics API).");
         }
      }

      press(this.playPause, SpotifyWindow.MediaKey.PLAY_PAUSE);
      press(this.next, SpotifyWindow.MediaKey.NEXT);
      press(this.previous, SpotifyWindow.MediaKey.PREVIOUS);
      Modules.tick(client);
      CustomTotemModule.get().tickReload();
   }

   private static void press(KeyMapping binding, SpotifyWindow.MediaKey key) {
      while (binding.consumeClick()) {
         SpotifyHud.hudButton(key);
      }
   }
}
