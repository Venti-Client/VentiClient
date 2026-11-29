package dev.venti.modules.staff;

import com.mojang.authlib.GameProfile;
import dev.venti.compat.Mc;
import dev.venti.config.ActionSetting;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.Setting;
import dev.venti.config.StringListSetting;
import dev.venti.config.StringSetting;
import dev.venti.gui.CustomPage;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.hitfx.HitFxSound;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * Staff assistant: watches incoming chat for slurs and other rule breaks, plays an alert, logs each violation to
 * the Violations page and prepares a punishment command. It never sends a command or chat message itself: commands
 * and evidence only reach the clipboard when you click a Copy button (or a [Copy] link in your local alert line).
 */
public final class StaffHelperModule extends Module implements CustomPage {
   static final String DETECTION = "Detection";
   static final String ALERTS = "Alerts";
   static final String COMMANDS = "Commands";
   static final String HISTORY = "History";
   private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId(5000L);
   private static final String COPY_BAN = "Tempban command";
   private static final String COPY_MUTE = "Mute command";
   private static final String COPY_EVIDENCE = "Evidence";
   private static final String[] SOUNDS = {"Pling", "Bell", "Chime", "Experience Orb", "Anvil", "Bring", "Pop", "Glass", "Click", "Soft"};

   final ModeSetting section = this.add("section", new ModeSetting("Show Settings", DETECTION, DETECTION, ALERTS, COMMANDS, HISTORY));
   // Detection
   private final BooleanSetting slurs = this.add("slurs", new BooleanSetting("Slurs & Hate Terms", true));
   private final StringListSetting customWords = this.add("custom-words", new StringListSetting("Custom Words"));
   private final BooleanSetting threats = this.add("threats", new BooleanSetting("Threats", true));
   final StringListSetting ignoreWords = this.add("ignore-words", new StringListSetting("Ignore Words"));
   private final StringListSetting ignorePlayers = this.add("ignore-players", new StringListSetting("Ignore Players"));
   private final StringListSetting senderPatterns = this.add("sender-patterns", new StringListSetting("Sender Patterns", SenderParser.DEFAULT_PATTERNS));
   // Alerts
   private final BooleanSetting sound = this.add("sound", new BooleanSetting("Alert Sound", true));
   private final ModeSetting soundType = this.add("sound-type", new ModeSetting("Sound", "Pling", SOUNDS));
   private final NumberSetting volume = this.add("volume", new NumberSetting("Volume %", 70.0F, 0.0F, 100.0F).step(5.0F));
   private final NumberSetting soundCooldown = this.add("sound-cooldown", new NumberSetting("Alert Cooldown (s)", 3.0F, 0.0F, 30.0F).step(0.5F));
   private final ActionSetting testSound = this.add("test-sound", new ActionSetting("Test Sound", () -> this.playSound(true)));
   private final BooleanSetting autoCopy = this.add("auto-copy", new BooleanSetting("Auto Copy Command", false));
   private final ModeSetting autoCopyWhat = this.add("auto-copy-what", new ModeSetting("Copy", COPY_BAN, COPY_BAN, COPY_MUTE, COPY_EVIDENCE));
   private final BooleanSetting chatAlert = this.add("chat-alert", new BooleanSetting("Chat Alert Line", true));
   private final BooleanSetting toast = this.add("toast", new BooleanSetting("Toast", false));
   private final BooleanSetting highlight = this.add("highlight", new BooleanSetting("Highlight Message", true));
   private final BooleanSetting hudCounter = this.add("hud-counter", new BooleanSetting("HUD Counter", true));
   private final ModeSetting counterPosition = this.add(
      "counter-position", new ModeSetting("Counter Position", "Top Left", "Top Left", "Top Right", "Bottom Left", "Bottom Right")
   );
   // Commands
   private final StringSetting commandTemplate = this.add("command", new StringSetting("Command Template", "/tempban {user} 3d {reason}"));
   private final StringSetting muteTemplate = this.add("mute", new StringSetting("Mute Template", "/mute {user} 1h {reason}"));
   final NumberSetting repeatOffender = this.add("repeat-offender", new NumberSetting("Repeat Offender At", 3.0F, 2.0F, 10.0F).step(1.0F));
   private final ModeSetting editCategory;
   private final Map<StaffCategory, StringSetting> reasons = new EnumMap<>(StaffCategory.class);
   private final Map<StaffCategory, StringSetting> durations = new EnumMap<>(StaffCategory.class);
   private final Map<StaffCategory, StringSetting> commands = new EnumMap<>(StaffCategory.class);
   private final Map<StaffCategory, StringSetting> firstCommands = new EnumMap<>(StaffCategory.class);
   private final Map<StaffCategory, StringSetting> muteCommands = new EnumMap<>(StaffCategory.class);
   // History
   private final NumberSetting keep = this.add("keep", new NumberSetting("Keep Last", 500.0F, 50.0F, 5000.0F).step(50.0F));
   private final ActionSetting export = this.add("export", new ActionSetting("Export Log", this::exportLog));
   private final ActionSetting clear = this.add("clear", new ActionSetting("Clear History", this::clearHistory));

   final ViolationStore store = new ViolationStore();
   private final ViolationsPage page = new ViolationsPage(this);
   /** Chat lines to mark (looked up by the chat line mixin); weak so old lines don't pile up. */
   private final Set<Component> flagged = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
   private StaffMatcher matcher;
   private List<Pattern> patterns;
   private long lastSound;
   private long lastAutoCopy = Long.MIN_VALUE / 2;
   private Violation pendingCopy;
   private long clearArmedAt;
   private String lastKey = "";
   private long lastKeyAt;

   public StaffHelperModule() {
      super(
         "staff-helper",
         "Staff Helper",
         "For server staff: flags slurs and threats in chat, alerts you and logs them on a Violations page with ready-to-copy "
            + "punishment commands. It never sends anything itself.",
         ModuleCategory.MISC
      );
      String[] labels = new String[StaffCategory.values().length];
      for (StaffCategory c : StaffCategory.values()) {
         labels[c.ordinal()] = c.label;
      }

      this.editCategory = this.add("edit-category", new ModeSetting("Category", StaffCategory.SLUR.label, labels));
      for (StaffCategory c : StaffCategory.values()) {
         this.reasons.put(c, this.add("reason-" + c.key, new StringSetting(c.label + " Reason", c.defaultReason)));
         this.durations.put(c, this.add("durations-" + c.key, new StringSetting(c.label + " Durations", c.defaultDurations)));
         this.commands.put(c, this.add("command-" + c.key, new StringSetting(c.label + " Command", c.defaultCommand)));
         this.firstCommands.put(c, this.add("first-" + c.key, new StringSetting(c.label + " First Offence", c.defaultFirst)));
         this.muteCommands.put(c, this.add("mute-" + c.key, new StringSetting(c.label + " Mute", c.defaultMute)));
      }

      this.groups();
      Runnable rebuild = () -> this.matcher = null;
      for (Setting<?> s : List.of(this.slurs, this.customWords, this.threats, this.ignoreWords)) {
         s.onChange(rebuild);
      }

      this.senderPatterns.onChange(() -> this.patterns = null);
      this.keep.onChange(() -> this.store.trim(Math.round(this.keep.get())));
      this.store.load();

      ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, timestamp) -> {
         StaffHelperModule m = get();
         if (m != null && m.isEnabled()) {
            m.onChat(message, signed, sender, params);
         }
      });
      ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
         StaffHelperModule m = get();
         return m != null && m.isEnabled() && !overlay ? m.onGame(message) : message;
      });
      ClientTickEvents.END_CLIENT_TICK.register(client -> this.store.tick());
      ImGuiManager.getInstance().addHudRenderer(this.page::renderHudCounter, this::hasHudWork);
   }

   /** Groups the settings under "Show Settings" and hides what doesn't apply. */
   private void groups() {
      for (Setting<?> s : List.of(this.slurs, this.threats, this.ignoreWords, this.ignorePlayers, this.senderPatterns)) {
         s.visibleWhen(() -> this.section.is(DETECTION));
      }

      this.customWords.visibleWhen(() -> this.section.is(DETECTION) && this.slurs.get());
      for (Setting<?> s : List.of(this.sound, this.chatAlert, this.toast, this.highlight, this.autoCopy, this.hudCounter)) {
         s.visibleWhen(() -> this.section.is(ALERTS));
      }

      for (Setting<?> s : List.of(this.soundType, this.volume, this.testSound)) {
         s.visibleWhen(() -> this.section.is(ALERTS) && this.sound.get());
      }

      this.counterPosition.visibleWhen(() -> this.section.is(ALERTS) && this.hudCounter.get());
      this.soundCooldown.visibleWhen(() -> this.section.is(ALERTS) && (this.sound.get() || this.autoCopy.get()));
      this.autoCopyWhat.visibleWhen(() -> this.section.is(ALERTS) && this.autoCopy.get());
      for (Setting<?> s : List.of(this.commandTemplate, this.muteTemplate, this.repeatOffender, this.editCategory)) {
         s.visibleWhen(() -> this.section.is(COMMANDS));
      }

      for (StaffCategory c : StaffCategory.values()) {
         for (Setting<?> s : List.of(this.reasons.get(c), this.durations.get(c), this.commands.get(c), this.firstCommands.get(c), this.muteCommands.get(c))) {
            s.visibleWhen(() -> this.section.is(COMMANDS) && this.editCategory.is(c.label));
         }
      }

      for (Setting<?> s : List.of(this.keep, this.export, this.clear)) {
         s.visibleWhen(() -> this.section.is(HISTORY));
      }
   }

   public static StaffHelperModule get() {
      return Modules.get(StaffHelperModule.class);
   }

   @Override
   protected void onDisable() {
      this.store.saveNow();
   }

   // ---- incoming chat ----

   private void onChat(Component message, PlayerChatMessage signed, GameProfile sender, ChatType.Bound params) {
      String line = message.getString();
      String name;
      String uuid = null;
      String body;
      if (sender != null) {
         name = sender.name();
         uuid = sender.id() == null ? null : sender.id().toString();
         body = signed != null ? signed.decoratedContent().getString() : line;
      } else {
         SenderParser.Parsed parsed = SenderParser.parse(line, this.patterns());
         if (parsed != null) {
            name = parsed.name();
            body = parsed.message();
         } else {
            name = params == null ? "" : SenderParser.strip(params.name().getString());
            body = line;
         }
      }

      if (this.process(name, uuid, body) && this.highlight.get()) {
         this.flagged.add(message);
      }
   }

   private Component onGame(Component message) {
      SenderParser.Parsed parsed = SenderParser.parse(message.getString(), this.patterns());
      if (parsed != null && this.process(parsed.name(), null, parsed.message()) && this.highlight.get()) {
         return marker().append(message);
      }

      return message;
   }

   /** Checks one player message; returns true when it was logged as a violation. */
   private boolean process(String rawName, String uuid, String rawBody) {
      String name = ChatRules.cleanName(SenderParser.strip(rawName));
      String body = SenderParser.strip(rawBody);
      if (name.isEmpty() || body.isEmpty() || this.isSelf(name, uuid) || this.ignored(name)) {
         return false;
      }

      long now = System.currentTimeMillis();
      StaffMatcher.Hit hit = this.matcher().first(body);
      if (hit == null) {
         return false;
      }

      StaffCategory category = StaffCategory.byKey(hit.category());
      String word = hit.word();
      String detail = hit.term();
      // The same player tripping the same term twice within 5 s (an echo, a double send) is logged once.
      String key = name.toLowerCase(Locale.ROOT) + "|" + category + "|" + word.toLowerCase(Locale.ROOT);
      if (key.equals(this.lastKey) && now - this.lastKeyAt < 5000L) {
         return true;
      }

      this.lastKey = key;
      this.lastKeyAt = now;
      Violation v = new Violation();
      v.time = now;
      v.server = serverAddress();
      v.player = name;
      v.uuid = uuid;
      v.category = category;
      v.word = word;
      v.detail = detail;
      v.message = body;
      v.session = true;
      this.store.add(v, Math.round(this.keep.get()));
      ImGuiManager.getInstance().requestGlyphs(v.player + " " + v.message);
      this.alert(v);
      return true;
   }

   private boolean isSelf(String name, String uuid) {
      Minecraft mc = Minecraft.getInstance();
      String own = mc.player != null ? mc.player.getGameProfile().name() : mc.getUser().getName();
      if (uuid != null && mc.player != null && uuid.equals(mc.player.getUUID().toString())) {
         return true;
      }

      return own != null && own.equalsIgnoreCase(name);
   }

   private boolean ignored(String name) {
      for (String p : this.ignorePlayers.get()) {
         if (p != null && p.strip().equalsIgnoreCase(name)) {
            return true;
         }
      }

      return false;
   }

   private StaffMatcher matcher() {
      if (this.matcher == null) {
         List<StaffMatcher.Term> terms = new ArrayList<>();
         if (this.slurs.get()) {
            terms.addAll(StaffMatcher.builtIn(StaffMatcher.SLUR));
            for (String w : this.customWords.get()) {
               addTerm(terms, w, StaffCategory.SLUR.key);
            }
         }

         if (this.threats.get()) {
            terms.addAll(StaffMatcher.builtIn(StaffMatcher.THREAT));
         }

         this.matcher = new StaffMatcher(terms, this.ignoreWords.get());
      }

      return this.matcher;
   }

   private static void addTerm(List<StaffMatcher.Term> terms, String entry, String category) {
      StaffMatcher.Term t = StaffMatcher.term(entry, category);
      if (t != null) {
         terms.add(t);
      }
   }

   private List<Pattern> patterns() {
      if (this.patterns == null) {
         this.patterns = SenderParser.compile(this.senderPatterns.get(), (source, error) -> LOGGER.warn("[Venti] Staff Helper: bad sender pattern {}: {}", source, error));
      }

      return this.patterns;
   }

   static String serverAddress() {
      Minecraft mc = Minecraft.getInstance();
      ServerData server = mc.getCurrentServer();
      if (server != null && server.ip != null && !server.ip.isBlank()) {
         return server.ip;
      }

      return mc.hasSingleplayerServer() ? "singleplayer" : "";
   }

   // ---- alerts (all local: nothing here is sent to the server) ----

   private void alert(Violation v) {
      this.playSound(false);
      String copied = this.autoCopy.get() ? this.autoCopy(v) : null;
      String masked = StaffMatcher.mask(v.word);
      String what = v.category.label + (masked.isEmpty() ? (v.detail.isEmpty() ? "" : " (" + v.detail + ")") : ": " + masked);
      if (this.chatAlert.get() && Minecraft.getInstance().gui != null) {
         MutableComponent line = Component.literal("[Staff Helper] ").withStyle(ChatFormatting.RED)
            .append(Component.literal(v.player).withStyle(ChatFormatting.WHITE))
            .append(Component.literal(" · " + what).withStyle(ChatFormatting.GRAY));
         int count = this.store.count(v.player);
         if (count >= Math.round(this.repeatOffender.get())) {
            line.append(Component.literal(" ×" + count).withStyle(ChatFormatting.GOLD));
         }

         line.append(Component.literal("  "))
            .append(copyLink("[Copy command]", this.command(v), ChatFormatting.AQUA))
            .append(Component.literal(" "))
            .append(copyLink("[Copy mute]", this.mute(v), ChatFormatting.DARK_AQUA))
            .append(Component.literal(" "))
            .append(copyLink("[Evidence]", v.evidence(), ChatFormatting.DARK_GRAY));
         if (copied != null) {
            line.append(Component.literal(" (" + copied + ")").withStyle(ChatFormatting.GREEN));
         }

         Mc.chatMessage(line);
      }

      if (this.toast.get()) {
         SystemToast.addOrUpdate(Mc.toasts(), TOAST, Component.literal("Staff Helper: " + v.category.label), Component.literal(v.player + " · " + (masked.isEmpty() ? v.detail : masked)));
      }
   }

   /**
    * Auto Copy: puts the chosen text for this violation on the clipboard (never sends or types it). At most one copy
    * per Sound Cooldown window: during a wave the newest violation waits and is copied when the window ends
    * (see {@link #onTick()}). Returns the note for the chat line.
    */
   private String autoCopy(Violation v) {
      long now = System.currentTimeMillis();
      String what = this.autoCopyWhat.is(COPY_MUTE) ? "mute" : this.autoCopyWhat.is(COPY_EVIDENCE) ? "evidence" : "command";
      if (now - this.lastAutoCopy >= this.cooldownMs()) {
         this.lastAutoCopy = now;
         this.pendingCopy = null;
         copy(this.autoCopyText(v));
         return what + " copied";
      }

      this.pendingCopy = v;
      return what + " will be copied in " + Math.max(1L, (this.cooldownMs() - (now - this.lastAutoCopy) + 999L) / 1000L) + "s";
   }

   private String autoCopyText(Violation v) {
      return this.autoCopyWhat.is(COPY_MUTE) ? this.mute(v) : this.autoCopyWhat.is(COPY_EVIDENCE) ? v.evidence() : this.command(v);
   }

   private long cooldownMs() {
      return (long)(this.soundCooldown.get() * 1000.0F);
   }

   @Override
   protected void onTick() {
      if (this.pendingCopy != null && System.currentTimeMillis() - this.lastAutoCopy >= this.cooldownMs()) {
         Violation v = this.pendingCopy;
         this.pendingCopy = null;
         if (this.autoCopy.get()) {
            this.lastAutoCopy = System.currentTimeMillis();
            copy(this.autoCopyText(v));
         }
      }
   }

   /** A chat link that copies text to the clipboard when clicked; hovering shows what it copies. */
   private static MutableComponent copyLink(String label, String value, ChatFormatting color) {
      return Component.literal(label).withStyle(style -> style.withColor(color)
         .withClickEvent(new ClickEvent.CopyToClipboard(value))
         .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to copy:\n").withStyle(ChatFormatting.GRAY).append(Component.literal(value).withStyle(ChatFormatting.WHITE)))));
   }

   private void playSound(boolean test) {
      long now = System.currentTimeMillis();
      if (!test && (!this.sound.get() || now - this.lastSound < (long)(this.soundCooldown.get() * 1000.0F))) {
         return;
      }

      this.lastSound = now;
      float vol = this.volume.get() / 100.0F;
      if (vol <= 0.0F) {
         return;
      }

      SoundEvent event = switch (this.soundType.get()) {
         case "Bell" -> SoundEvents.BELL_BLOCK;
         case "Chime" -> SoundEvents.NOTE_BLOCK_CHIME.value();
         case "Experience Orb" -> SoundEvents.EXPERIENCE_ORB_PICKUP;
         case "Anvil" -> SoundEvents.ANVIL_LAND;
         case "Bring" -> HitFxSound.BRING.random();
         case "Pop" -> HitFxSound.POP.random();
         case "Glass" -> HitFxSound.GLASS.random();
         case "Click" -> HitFxSound.CLICK.random();
         case "Soft" -> HitFxSound.SOFT.random();
         default -> SoundEvents.NOTE_BLOCK_PLING.value();
      };
      float pitch = "Pling".equals(this.soundType.get()) || "Chime".equals(this.soundType.get()) ? 1.5F : 1.0F;
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, vol));
   }

   /** The red marker put in front of a flagged chat line. */
   private static MutableComponent marker() {
      return Component.literal("⚠ ").withStyle(ChatFormatting.RED);
   }

   /** Chat line mixin hook: prefixes the marker to lines whose message was flagged (signed chat). */
   public static FormattedText highlightChatLine(Component content, FormattedText text) {
      StaffHelperModule m = get();
      if (m == null || content == null || m.flagged.isEmpty() || !m.flagged.contains(content)) {
         return text;
      }

      return FormattedText.composite(marker(), text);
   }

   boolean hasHudWork() {
      return this.isEnabled() && this.hudCounter.get() && this.store.unhandled() > 0 && this.page.hudVisible();
   }

   String counterPosition() {
      return this.counterPosition.get();
   }

   // ---- commands ----

   String reason(Violation v) {
      String r = this.reasons.get(v.category).get();
      return r.isBlank() ? v.category.defaultReason : r;
   }

   /**
    * Placeholder values for a violation. {player.count} / {player.violations} / {count} count this game session;
    * {player.total} counts the whole saved history (both leave out false positives). {duration} is the category's
    * Durations step for the player's all-time offence number, so repeats escalate.
    */
   Map<String, String> values(Violation v) {
      int total = Math.max(1, this.store.count(v.player));
      String session = Integer.toString(Math.max(1, this.store.sessionCount(v.player)));
      Map<String, String> values = new HashMap<>();
      values.put("player.name", v.player);
      values.put("player.uuid", v.uuid == null ? "" : v.uuid);
      values.put("player.violation", this.reason(v));
      values.put("player.count", session);
      values.put("player.violations", session);
      values.put("player.total", Integer.toString(total));
      values.put("violation.word", v.word);
      values.put("violation.word.masked", StaffMatcher.mask(v.word));
      values.put("violation.message", v.message);
      values.put("violation.category", v.category.label);
      values.put("violation.time", v.clock());
      values.put("violation.date", v.date());
      values.put("server.ip", v.server);
      values.put("duration", ChatRules.duration(this.durations.get(v.category).get(), total));
      return values;
   }

   /** The punishment command: the category's First Offence command for a first offence, else its Command, else the main template. */
   String command(Violation v) {
      int total = Math.max(1, this.store.count(v.player));
      String first = this.firstCommands.get(v.category).get();
      String own = this.commands.get(v.category).get();
      String template = total <= 1 && !first.isBlank() ? first : !own.isBlank() ? own : this.commandTemplate.get();
      return ChatRules.command(template, this.values(v));
   }

   String mute(Violation v) {
      String own = this.muteCommands.get(v.category).get();
      return ChatRules.command(own.isBlank() ? this.muteTemplate.get() : own, this.values(v));
   }

   /** Puts text on the clipboard, on the client thread. */
   static void copy(String text) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.isSameThread()) {
         mc.keyboardHandler.setClipboard(text);
      } else {
         mc.execute(() -> mc.keyboardHandler.setClipboard(text));
      }
   }

   /** Marks it a false positive and puts the word on Ignore Words so it isn't flagged again. */
   void ignoreWord(Violation v) {
      v.status = Violation.Status.FALSE_POSITIVE;
      this.store.changed();
      String norm = StaffMatcher.leet(v.word.replace(" ", ""));
      if (!norm.isEmpty() && !this.ignoreWords.get().contains(norm)) {
         this.ignoreWords.get().add(norm);
         this.ignoreWords.edited();
         this.settings().save();
      }
   }

   private void exportLog() {
      try {
         Path out = this.store.export();
         local(Component.literal("Exported " + this.store.all().size() + " entries to ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(out.getFileName().toString()).withStyle(ChatFormatting.WHITE))
            .append(Component.literal(" in config/venti.").withStyle(ChatFormatting.GRAY)));
      } catch (IOException e) {
         local(Component.literal("Could not export: " + e.getMessage()).withStyle(ChatFormatting.RED));
      }
   }

   private void clearHistory() {
      long now = System.currentTimeMillis();
      if (now - this.clearArmedAt > 5000L) {
         this.clearArmedAt = now;
         local(Component.literal("Press Clear History again within 5 seconds to delete all " + this.store.all().size() + " entries.").withStyle(ChatFormatting.GOLD));
         return;
      }

      this.clearArmedAt = 0L;
      this.store.clear();
      this.store.saveNow();
      local(Component.literal("History cleared.").withStyle(ChatFormatting.GRAY));
   }

   /** A line in your own chat only. */
   static void local(Component message) {
      if (Minecraft.getInstance().gui != null) {
         Mc.chatMessage(Component.literal("[Staff Helper] ").withStyle(ChatFormatting.RED).append(message));
      }
   }

   // ---- GUI page ----

   @Override
   public boolean pageFirst() {
      return true;
   }

   @Override
   public boolean showSettings() {
      return this.page.settingsTab();
   }

   @Override
   public void renderPage(float width, float scale, int accent) {
      this.page.render(width, scale, accent);
   }
}
