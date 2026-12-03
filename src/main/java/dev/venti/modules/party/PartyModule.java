package dev.venti.modules.party;

import com.mojang.authlib.GameProfile;
import dev.venti.compat.Mc;
import dev.venti.config.ActionSetting;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.StringListSetting;
import dev.venti.config.StringSetting;
import dev.venti.gui.CustomPage;
import dev.venti.gui.Theme;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.commands.ChatCommands;
import dev.venti.modules.commands.CommandLine;
import dev.venti.modules.commands.CommandsModule;
import dev.venti.modules.friends.Friends;
import dev.venti.modules.hitfx.HitFxSound;
import dev.venti.util.VentiChat;
import imgui.ImDrawList;
import imgui.ImGui;
import imgui.flag.ImGuiInputTextFlags;
import imgui.type.ImString;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * Party & Whispers: "-w" whispers and "-pc" party chat sent as the server's own private messages ("/msg"), and
 * restyled incoming and outgoing whispers. There is no relay: everything goes through the server like any "/msg",
 * and nothing is ever sent unless you type a command (or chat while Party Chat Mode is on).
 */
public final class PartyModule extends Module implements CustomPage {
   static final String INCOMING = "commands.message.display.incoming";
   static final String OUTGOING = "commands.message.display.outgoing";
   private static final long CONFIRM_NANOS = 5_000_000_000L;
   private static final int TEXT = 0xE6E4EE;
   private static final int GREEN = 0xFF7DE35B;
   private static final String[] SOUNDS = {"Ping", "Chime", "Bell", "Pop", "Soft", "Experience Orb"};

   private final StringSetting whisperCommand = this.add("whisper-command", new StringSetting("Whisper Command", PartyText.DEFAULT_COMMAND));
   private final StringSetting partyTag = this.add("party-tag", new StringSetting("Party Tag", "[PC]"));
   private final NumberSetting sendDelay = this.add("send-delay", new NumberSetting("Send Delay (ms)", 400.0F, 100.0F, 2000.0F).step(50.0F));
   private final NumberSetting maxRecipients = this.add("max-recipients", new NumberSetting("Max Recipients", 10.0F, 1.0F, 30.0F).step(1.0F));
   private final BooleanSetting restyle = this.add("restyle", new BooleanSetting("Restyle Whispers", true));
   private final ColorSetting partyColor = this.add("party-color", new ColorSetting("Party Color", 0xFF4FD1C5));
   private final ModeSetting whisperColorMode = this.add("whisper-color-mode", new ModeSetting("Whisper Color", "Theme Accent", "Theme Accent", "Custom"));
   private final ColorSetting whisperColor = this.add("whisper-color", new ColorSetting("Custom Whisper Color", 0xFFB794F4));
   private final BooleanSetting sound = this.add("sound", new BooleanSetting("Message Sound", true));
   private final ModeSetting soundType = this.add("sound-type", new ModeSetting("Sound", "Ping", SOUNDS));
   private final NumberSetting volume = this.add("volume", new NumberSetting("Volume %", 30.0F, 0.0F, 100.0F).step(5.0F));
   private final ActionSetting testSound = this.add("test-sound", new ActionSetting("Test Sound", () -> this.playSound(false, true)));
   private final StringListSetting patterns = this.add("whisper-patterns", new StringListSetting("Incoming Whisper Patterns", WhisperParser.DEFAULT_PATTERNS));

   private final SendQueue queue = new SendQueue();
   private final ImString addBuffer = new ImString(32);
   private List<Pattern> compiled;
   private boolean partyMode;
   private String lastWhisperer;
   private boolean connected;
   private String pageMessage = "";
   private long clearArmedAt;
   private int ticks;

   public PartyModule() {
      super(
         "party",
         "Party & Whispers",
         "Whisper players (-w) and chat with a party (-pc) through the server's own private messages. Nothing is sent "
            + "unless you type a command. Incoming whispers and party messages get their own look.",
         ModuleCategory.MISC,
         true
      );
      this.whisperColor.visibleWhen(() -> this.whisperColorMode.is("Custom"));
      this.soundType.visibleWhen(this.sound::get);
      this.volume.visibleWhen(this.sound::get);
      this.testSound.visibleWhen(this.sound::get);
      this.patterns.onChange(() -> this.compiled = null);

      ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, timestamp) -> {
         PartyModule m = get();
         return m == null || !m.isEnabled() || !m.onChat(message, signed, sender, params);
      });
      ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
         PartyModule m = get();
         return m == null || !m.isEnabled() || overlay || !m.isOwnEcho(message);
      });
      ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
         PartyModule m = get();
         return m == null || !m.isEnabled() || overlay ? message : m.onGame(message);
      });
      ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
         PartyModule m = get();
         return m == null || !m.isEnabled() || !m.routeToParty(message);
      });
      ImGuiManager.getInstance().addHudRenderer(this::renderInputHint, this::hintVisible);
   }

   public static PartyModule get() {
      return Modules.get(PartyModule.class);
   }

   @Override
   protected void onEnable() {
      Party.ensureLoaded();
   }

   @Override
   protected void onDisable() {
      this.queue.clear();
      this.partyMode = false;
   }

   @Override
   protected void onTick() {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection == null) {
         if (this.connected) {
            // Left the server: drop anything still waiting, and don't carry Party Chat Mode to the next server.
            this.connected = false;
            this.queue.clear();
            this.partyMode = false;
            this.lastWhisperer = null;
         }

         return;
      }

      this.connected = true;
      String command = this.queue.poll(System.currentTimeMillis(), Math.round(this.sendDelay.get()));
      if (command != null) {
         connection.sendCommand(command);
      }

      if (++this.ticks % 40 == 0) {
         Party.respell();
      }
   }

   // ---- sending (only ever from a command the user typed) ----

   /** "-w Steve hi": queues "/msg Steve hi". */
   void whisper(String player, String message) {
      if (!this.ready()) {
         return;
      }

      if (!this.queue.fits(1)) {
         VentiChat.error("Still sending your last messages; try again in a moment.");
         return;
      }

      PartyText.Built built = PartyText.whisper(this.whisperCommand.get(), player, message);
      this.queue.add(built.command());
      if (built.shortened()) {
         VentiChat.info("That message was too long for chat and was shortened.");
      }
   }

   /** "-pc hi": one private message, starting with the Party Tag, to each online party member (spaced out). */
   void partyChat(String message) {
      if (!this.ready()) {
         return;
      }

      List<String> party = Party.names();
      if (party.isEmpty()) {
         VentiChat.send(Component.literal("Your party is empty. Add someone with ").append(ChatCommands.suggest(prefix() + "party add ")));
         return;
      }

      PartyText.Plan plan = PartyText.plan(party, Friends.onlineNames(), selfName(), Math.round(this.maxRecipients.get()));
      if (plan.send().isEmpty()) {
         VentiChat.error("No party members are online, so nothing was sent." + (plan.offline().isEmpty() ? "" : " Offline: " + String.join(", ", plan.offline()) + "."));
         return;
      }

      if (!this.queue.fits(plan.send().size())) {
         VentiChat.error("Still sending your last party message; try again in a moment.");
         return;
      }

      String body = PartyText.tagged(this.partyTag.get(), message);
      long now = System.currentTimeMillis();
      boolean shortened = false;
      String sentBody = body;
      for (String name : plan.send()) {
         PartyText.Built built = PartyText.whisper(this.whisperCommand.get(), name, body);
         String head = PartyText.commandName(this.whisperCommand.get()) + " " + name + " ";
         sentBody = built.command().substring(head.length());
         shortened |= built.shortened();
         this.queue.add(built.command());
         this.queue.expectEcho(name, sentBody, now);
      }

      // One local line instead of an echo per member.
      String shown = WhisperParser.partyBody(sentBody, this.partyTag.get());
      MutableComponent line = this.partyLine("you", shown == null ? sentBody : shown, false);
      int n = plan.send().size();
      String to = n == 1 ? " · to " + plan.send().get(0) : " · sending to " + n + " members…";
      line.append(Component.literal(to).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(VentiChat.MUTED))
         .withHoverEvent(new HoverEvent.ShowText(Component.literal("Sent as /" + PartyText.commandName(this.whisperCommand.get()) + " to: " + String.join(", ", plan.send()))))));
      Mc.chatMessage(line);
      if (!plan.offline().isEmpty()) {
         VentiChat.send(Component.literal("Skipped (not online): " + String.join(", ", plan.offline())).withStyle(VentiChat.color(VentiChat.MUTED)));
      }

      if (!plan.overCap().isEmpty()) {
         VentiChat.send(Component.literal("Not sent, over the " + Math.round(this.maxRecipients.get()) + "-member cap: " + String.join(", ", plan.overCap())).withStyle(VentiChat.color(VentiChat.RED)));
      }

      if (shortened) {
         VentiChat.info("That message was too long for chat and was shortened.");
      }
   }

   private boolean ready() {
      if (Minecraft.getInstance().getConnection() == null) {
         VentiChat.error("Join a world first.");
         return false;
      }

      return true;
   }

   String lastWhisperer() {
      return this.lastWhisperer;
   }

   boolean partyMode() {
      return this.partyMode;
   }

   void setPartyMode(boolean on) {
      this.partyMode = on;
      if (on) {
         int online = PartyText.plan(Party.names(), Friends.onlineNames(), selfName(), 1000).send().size();
         VentiChat.send(
            Component.literal("Party Chat Mode ")
               .append(Component.literal("on").withStyle(VentiChat.color(VentiChat.GREEN)))
               .append(Component.literal(": what you type now goes to your party (" + online + " online). "))
               .append(ChatCommands.suggest(prefix() + "pc"))
               .append(Component.literal(" turns it off; "))
               .append(ChatCommands.suggest(prefix() + "say ", prefix() + "say"))
               .append(Component.literal(" sends one public message."))
         );
      } else {
         VentiChat.send(Component.literal("Party Chat Mode ").append(Component.literal("off").withStyle(VentiChat.color(VentiChat.RED))).append(Component.literal(": chat goes to everyone again.")));
      }
   }

   /** Party Chat Mode: ordinary chat (not "-" commands, not "-say") goes to the party instead. */
   private boolean routeToParty(String message) {
      if (!this.partyMode || ChatCommands.sendingRaw() || message == null || message.isBlank()) {
         return false;
      }

      CommandsModule commands = CommandsModule.get();
      if (commands != null && commands.isEnabled() && CommandLine.isCommand(message, commands.prefix())) {
         return false;
      }

      this.partyChat(message);
      return true;
   }

   // ---- receiving ----

   /** Signed chat: vanilla "/msg" arrives this way. Returns true when the original line should be hidden. */
   private boolean onChat(Component message, PlayerChatMessage signed, GameProfile sender, ChatType.Bound params) {
      String key = key(message, params);
      long now = System.currentTimeMillis();
      if (INCOMING.equals(key)) {
         String name = sender != null ? sender.name() : params != null ? WhisperParser.strip(params.name().getString()) : arg(message, 0);
         String body = arg(message, 1);
         if (body == null) {
            body = signed != null ? signed.decoratedContent().getString() : message.getString();
         }

         Component styled = this.received(name, body);
         if (this.restyle.get()) {
            Mc.chatMessage(styled);
            return true;
         }
      } else if (OUTGOING.equals(key)) {
         String target = params != null && params.targetName().isPresent() ? WhisperParser.strip(params.targetName().get().getString()) : arg(message, 0);
         String body = arg(message, 1);
         if (body == null) {
            body = signed != null ? signed.decoratedContent().getString() : message.getString();
         }

         if (this.restyle.get()) {
            if (!this.queue.takeEcho(target, body, now)) {
               Mc.chatMessage(this.outgoingLine(target, body));
            }

            return true;
         }
      }

      return false;
   }

   /** System messages: vanilla's keys sent as system text, and server formats matched by the patterns. */
   private Component onGame(Component message) {
      String key = key(message, null);
      if (INCOMING.equals(key)) {
         Component styled = this.received(arg(message, 0), String.valueOf(arg(message, 1)));
         return this.restyle.get() ? styled : message;
      } else if (OUTGOING.equals(key)) {
         return this.restyle.get() ? this.outgoingLine(arg(message, 0), String.valueOf(arg(message, 1))) : message;
      }

      WhisperParser.Whisper whisper = WhisperParser.parse(message.getString(), this.patterns());
      if (whisper == null || whisper.sender().equalsIgnoreCase(selfName())) {
         return message;
      }

      Component styled = this.received(whisper.sender(), whisper.message());
      return this.restyle.get() ? styled : message;
   }

   /** Whether a system line is the server's echo of a party message we just sent (hidden; we showed one line). */
   private boolean isOwnEcho(Component message) {
      if (!this.restyle.get()) {
         return false;
      }

      long now = System.currentTimeMillis();
      String key = key(message, null);
      if (OUTGOING.equals(key)) {
         return this.queue.takeEcho(arg(message, 0), arg(message, 1), now);
      } else if (INCOMING.equals(key)) {
         return false;
      }

      String text = WhisperParser.strip(message.getString());
      return WhisperParser.parse(text, this.patterns()) == null && this.queue.takeEchoLine(text, now);
   }

   /** Records an incoming whisper (for -r), plays the sound and returns the styled line. */
   private Component received(String sender, String body) {
      String name = sender == null || sender.isBlank() ? "?" : WhisperParser.strip(sender);
      this.lastWhisperer = name;
      String party = WhisperParser.partyBody(body, this.partyTag.get());
      this.playSound(party != null, false);
      return party != null ? this.partyLine(name, party, true) : this.whisperLine(name, WhisperParser.strip(body));
   }

   private static String key(Component message, ChatType.Bound params) {
      if (message != null && message.getContents() instanceof TranslatableContents t) {
         return t.getKey();
      }

      return params == null ? null : params.chatType().value().chat().translationKey();
   }

   /** The text of a translatable message's argument, or null. */
   private static String arg(Component message, int index) {
      if (message != null && message.getContents() instanceof TranslatableContents t && index < t.getArgs().length) {
         Object a = t.getArgs()[index];
         return a instanceof Component c ? c.getString() : String.valueOf(a);
      }

      return null;
   }

   private List<Pattern> patterns() {
      if (this.compiled == null) {
         this.compiled = WhisperParser.compile(this.patterns.get(), (source, error) -> LOGGER.warn("[Venti] Party & Whispers: bad whisper pattern {}: {}", source, error));
      }

      return this.compiled;
   }

   // ---- chat lines (local only) ----

   /** "◆ Party Steve: hi". */
   MutableComponent partyLine(String sender, String body, boolean clickable) {
      int color = this.partyColor.argb() & 0xFFFFFF;
      MutableComponent out = Component.empty()
         .append(Component.literal("◆ Party ").withStyle(Style.EMPTY.withColor(TextColor.fromRgb(color)).withBold(true)))
         .append(this.name(sender, mix(color, 0xFFFFFF, 0.45F), clickable))
         .append(Component.literal(": ").withStyle(VentiChat.color(VentiChat.MUTED)))
         .append(Component.literal(body).withStyle(VentiChat.color(TEXT)));
      return out;
   }

   /** "✉ Steve → you: hi". */
   private MutableComponent whisperLine(String sender, String body) {
      int color = this.whisperRgb();
      return Component.empty()
         .append(Component.literal("✉ ").withStyle(VentiChat.color(color)))
         .append(this.name(sender, mix(color, 0xFFFFFF, 0.4F), true))
         .append(Component.literal(" → ").withStyle(VentiChat.color(color)))
         .append(Component.literal("you").withStyle(VentiChat.color(VentiChat.MUTED)))
         .append(Component.literal(": ").withStyle(VentiChat.color(VentiChat.MUTED)))
         .append(Component.literal(body).withStyle(VentiChat.color(TEXT)));
   }

   /** "✉ you → Steve: hi" (or the party look when you typed the tag yourself). */
   private MutableComponent outgoingLine(String target, String body) {
      String name = target == null ? "?" : WhisperParser.strip(target);
      String text = WhisperParser.strip(body);
      String party = WhisperParser.partyBody(text, this.partyTag.get());
      if (party != null) {
         return this.partyLine("you", party, false).append(Component.literal(" · to " + name).withStyle(VentiChat.color(VentiChat.MUTED)));
      }

      int color = this.whisperRgb();
      return Component.empty()
         .append(Component.literal("✉ ").withStyle(VentiChat.color(color)))
         .append(Component.literal("you").withStyle(VentiChat.color(VentiChat.MUTED)))
         .append(Component.literal(" → ").withStyle(VentiChat.color(color)))
         .append(this.name(name, mix(color, 0xFFFFFF, 0.4F), true))
         .append(Component.literal(": ").withStyle(VentiChat.color(VentiChat.MUTED)))
         .append(Component.literal(text).withStyle(VentiChat.color(TEXT)));
   }

   /** A player name; clicking it types "-w Name " to answer. */
   private MutableComponent name(String name, int rgb, boolean clickable) {
      Style style = Style.EMPTY.withColor(TextColor.fromRgb(rgb));
      if (clickable && !"you".equals(name)) {
         String command = prefix() + "w " + name + " ";
         style = style.withClickEvent(new ClickEvent.SuggestCommand(command)).withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to whisper " + name)));
      }

      return Component.literal(name).withStyle(style);
   }

   private int whisperRgb() {
      if (this.whisperColorMode.is("Custom")) {
         return this.whisperColor.argb() & 0xFFFFFF;
      }

      Theme theme = Theme.get();
      return theme == null ? VentiChat.BLUE : theme.accentRgb();
   }

   private void playSound(boolean party, boolean test) {
      if (!test && !this.sound.get()) {
         return;
      }

      float vol = this.volume.get() / 100.0F;
      if (vol <= 0.0F) {
         return;
      }

      SoundEvent event = switch (this.soundType.get()) {
         case "Chime" -> SoundEvents.NOTE_BLOCK_CHIME.value();
         case "Bell" -> SoundEvents.NOTE_BLOCK_BELL.value();
         case "Pop" -> HitFxSound.POP.random();
         case "Soft" -> HitFxSound.SOFT.random();
         case "Experience Orb" -> SoundEvents.EXPERIENCE_ORB_PICKUP;
         default -> SoundEvents.NOTE_BLOCK_PLING.value();
      };
      // Party messages sound a little lower than whispers, so the two can be told apart.
      float pitch = party ? 1.5F : 2.0F;
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, vol));
   }

   static String prefix() {
      CommandsModule c = CommandsModule.get();
      return c == null ? CommandLine.DEFAULT_PREFIX : c.prefix();
   }

   static String selfName() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player != null ? mc.player.getGameProfile().name() : mc.getUser().getName();
   }

   /** Tab-list names with online friends first, without you. */
   public static List<String> playersFriendsFirst() {
      List<String> online = Friends.onlineNames();
      List<String> out = new ArrayList<>();
      for (String name : online) {
         if (Friends.isFriendName(name)) {
            out.add(name);
         }
      }

      for (String name : online) {
         if (!Friends.isFriendName(name)) {
            out.add(name);
         }
      }

      return out;
   }

   private static int mix(int a, int b, float t) {
      int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
      int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
      int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
      return r << 16 | g << 8 | bl;
   }

   // ---- the "[PC]" hint in the chat box while Party Chat Mode is on ----

   private boolean hintVisible() {
      return this.isEnabled() && this.partyMode && Mc.screen() instanceof ChatScreen;
   }

   private void renderInputHint() {
      if (!this.hintVisible()) {
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      int gui = mc.getWindow().getGuiScale();
      float right = (mc.getWindow().getGuiScaledWidth() - 2) * gui;
      float top = (mc.getWindow().getGuiScaledHeight() - 14) * gui;
      float bottom = (mc.getWindow().getGuiScaledHeight() - 2) * gui;
      String text = this.partyTag.get().isBlank() ? "[PC]" : this.partyTag.get().strip();
      float pad = 3.0F * gui;
      // Text about as tall as the chat font, whatever the ImGui font size is.
      int size = 8 * gui;
      float tw = ImGui.calcTextSizeX(text) * size / ImGui.getFontSize();
      float x1 = right - pad;
      float x0 = x1 - tw - pad * 2.0F;
      float h = bottom - top;
      float y0 = top + h * 0.06F;
      float y1 = bottom - h * 0.06F;
      int color = this.partyColor.argb();
      ImDrawList dl = ImGui.getForegroundDrawList();
      dl.addRectFilled(x0, y0, x1, y1, abgr(0xF0101418), (y1 - y0) * 0.3F);
      dl.addRect(x0, y0, x1, y1, abgr(color & 0xFFFFFF | 0xC0000000), (y1 - y0) * 0.3F, 0, 1.0F);
      dl.addText(ImGui.getFont(), size, x0 + pad, y0 + (y1 - y0 - size) * 0.5F, abgr(color | 0xFF000000), text);
   }

   private static int abgr(int argb) {
      return argb & 0xFF00FF00 | (argb & 0xFF) << 16 | (argb >> 16) & 0xFF;
   }

   // ---- module page: the party list ----

   @Override
   public void renderPage(float width, float scale, int accent) {
      float startX = ImGui.getCursorPosX();
      List<String> members = Party.names();
      ImGui.setCursorPosX(startX);
      if (ImGui.button(this.partyMode ? "Party Chat Mode: On##pc-mode" : "Party Chat Mode: Off##pc-mode", width, 0.0F)) {
         this.setPartyMode(!this.partyMode);
      }

      ImGui.setCursorPosX(startX);
      ImGui.textDisabled(members.isEmpty() ? "Your party is empty." : members.size() == 1 ? "1 party member" : members.size() + " party members");
      float addW = ImGui.calcTextSize("Add").x + ImGui.getStyle().getFramePaddingX() * 2.0F + 12.0F * scale;
      float spacing = ImGui.getStyle().getItemSpacingX();
      ImGui.setCursorPosX(startX);
      ImGui.setNextItemWidth(Math.max(60.0F * scale, width - addW - spacing));
      boolean submit = ImGui.inputTextWithHint("##party-add", "Player name", this.addBuffer, ImGuiInputTextFlags.EnterReturnsTrue);
      ImGui.sameLine();
      if (ImGui.button("Add##party-add-button", addW, 0.0F)) {
         submit = true;
      }

      if (submit) {
         this.addFromPage(this.addBuffer.get().strip());
      }

      if (!this.pageMessage.isEmpty()) {
         ImGui.setCursorPosX(startX);
         ImGui.textDisabled(this.pageMessage);
      }

      String remove = null;
      float removeW = ImGui.calcTextSize("Remove").x + ImGui.getStyle().getFramePaddingX() * 2.0F;
      for (int i = 0; i < members.size(); i++) {
         String name = members.get(i);
         ImGui.pushID("party-" + i);
         ImGui.setCursorPosX(startX);
         ImGui.alignTextToFramePadding();
         ImGui.text(name);
         if (Party.isOnline(name)) {
            ImGui.sameLine();
            ImGui.textColored(GREEN, "online");
         }

         ImGui.sameLine();
         ImGui.setCursorPosX(startX + width - removeW);
         if (ImGui.button("Remove", removeW, 0.0F)) {
            remove = name;
         }

         ImGui.popID();
      }

      if (remove != null) {
         Party.remove(remove);
         this.pageMessage = "Removed " + remove + ".";
      }

      // Online friends not in the party yet: one click adds them.
      List<String> friends = new ArrayList<>();
      for (Friends.Entry e : Friends.all()) {
         if (Friends.isOnline(e) && !Party.isMember(e.name())) {
            friends.add(e.name());
         }
      }

      if (!friends.isEmpty()) {
         ImGui.dummy(0.0F, 4.0F * scale);
         ImGui.setCursorPosX(startX);
         ImGui.textDisabled("Friends online");
         float plusW = ImGui.calcTextSize("+ Party").x + ImGui.getStyle().getFramePaddingX() * 2.0F;
         for (int i = 0; i < friends.size() && i < 24; i++) {
            String name = friends.get(i);
            ImGui.pushID("party-friend-" + i);
            ImGui.setCursorPosX(startX);
            ImGui.alignTextToFramePadding();
            ImGui.text(name);
            ImGui.sameLine();
            ImGui.setCursorPosX(startX + width - plusW);
            if (ImGui.button("+ Party", plusW, 0.0F)) {
               this.addFromPage(name);
            }

            ImGui.popID();
         }
      }

      if (!members.isEmpty()) {
         ImGui.dummy(0.0F, 4.0F * scale);
         ImGui.setCursorPosX(startX);
         boolean armed = System.nanoTime() - this.clearArmedAt < CONFIRM_NANOS;
         if (ImGui.button(armed ? "Click again to clear the party" : "Clear party", width, 0.0F)) {
            if (armed) {
               int n = Party.clear();
               this.clearArmedAt = 0L;
               this.pageMessage = "Cleared " + n + (n == 1 ? " member." : " members.");
            } else {
               this.clearArmedAt = System.nanoTime();
            }
         }
      }
   }

   private void addFromPage(String name) {
      if (!Friends.validName(name)) {
         this.pageMessage = name.isEmpty() ? "" : "\"" + name + "\" isn't a valid player name.";
         return;
      }

      String added = Party.add(name);
      this.pageMessage = added == null ? name + " is already in your party." : "Added " + added + ".";
      this.addBuffer.set("");
   }
}
