package dev.venti.modules.hud;

import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.StringListSetting;
import dev.venti.config.StringSetting;
import dev.venti.modules.combat.KillTracker;
import java.util.List;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

@Environment(EnvType.CLIENT)
public final class KillstreakModule extends PopupModule implements KillTracker.Listener {
   private final ModeSetting style = this.add("title-style", new ModeSetting("Title Style", "Count", "Count", "Names"));
   private final StringSetting titleText = this.add("popup-title", new StringSetting("Title Text", "{streak} kill streak"));
   private final StringListSetting names = this.add(
      "streak-titles", new StringListSetting("Streak Names", "First blood", "Double kill", "Triple kill", "Quad kill", "Rampage", "Unstoppable", "Dominating", "Godlike")
   );
   private final NumberSetting minimum = this.add("minimum", new NumberSetting("Minimum Streak", 1.0F, 1.0F, 10.0F).step(1.0F));
   private final BooleanSetting playersOnly = this.add("players-only", new BooleanSetting("Players Only", true));
   private final BooleanSetting resetOnDeath = this.add("reset-on-death", new BooleanSetting("Reset On Death", true));
   private final BooleanSetting showVictim = this.add("show-victim", new BooleanSetting("Show Subtitle", true));
   private final StringSetting subtitle = this.add("popup-subtitle", new StringSetting("Subtitle", "You took out {victim}"));
   private final BooleanSetting risingPitch = this.add("rising-pitch", new BooleanSetting("Higher Ding Each Kill", true));
   private final BooleanSetting chatLine = this.add("chat-line", new BooleanSetting("Chat Message", true));
   private final StringSetting copyText = this.add("copy-text", new StringSetting("Copy Text", "I'm on a {streak} kill streak! Just took out {victim}"));
   private final ModeSetting clickAction = this.add("click-action", new ModeSetting("Click Message To", "Copy", "Copy", "Put In Chat"));
   private int streak;

   public KillstreakModule() {
      super("killstreak", "Killstreak", "Shows a big popup with your kill streak every time you get a kill.", 0xFFFF4D6D, 0xFFFFB347, 0xFFFF8FA3, "Ding");
      this.subtitle.visibleWhen(this.showVictim::get);
      this.titleText.visibleWhen(() -> this.style.is("Count"));
      this.names.visibleWhen(() -> this.style.is("Names"));
      this.group("Streak/Streak", this.minimum, this.playersOnly, this.resetOnDeath, this.risingPitch);
      this.group("Words/Title", this.style, this.titleText, this.names);
      this.group("Words/Subtitle", this.showVictim, this.subtitle);
      this.copyText.visibleWhen(this.chatLine::get);
      this.clickAction.visibleWhen(this.chatLine::get);
      this.group("Chat/Chat Message", this.chatLine, this.copyText, this.clickAction);
      this.groupPopupSettings();
      KillTracker.register(this);
   }

   public int streak() {
      return this.streak;
   }

   @Override
   public boolean listening() {
      return this.isEnabled();
   }

   @Override
   public void onKill(LivingEntity victim) {
      if (this.playersOnly.get() && !(victim instanceof Player)) {
         return;
      }

      this.streak++;
      if (this.streak >= Math.round(this.minimum.get())) {
         this.show(this.streak, victim instanceof Player player ? player.getGameProfile().name() : victim.getName().getString());
      }
   }

   @Override
   public void onDeath(UUID killer, String killerName) {
      if (this.resetOnDeath.get()) {
         this.streak = 0;
      }
   }

   @Override
   protected void onTick() {
      if (Minecraft.getInstance().level == null) {
         this.streak = 0;
      }
   }

   @Override
   protected void onDisable() {
      this.streak = 0;
   }

   @Override
   protected void preview() {
      this.show(Math.max(1, this.streak + 1), "Steve");
   }

   private void show(int count, String victim) {
      String head = this.titleText.get();
      if (this.style.is("Names")) {
         List<String> list = this.names.get().stream().filter(name -> !name.isBlank()).toList();
         head = list.isEmpty() ? "{streak} kill streak" : list.get(Math.min(count, list.size()) - 1);
      }

      head = fill(head, count, victim);
      MutableComponent sub = null;
      if (this.showVictim.get() && !this.subtitle.get().isBlank()) {
         sub = this.template(this.subtitle.get().replace("{streak}", String.valueOf(count)), "{victim}", victim);
      }

      float pitch = this.risingPitch.get() ? Math.min(2.0F, 0.9F + 0.12F * (count - 1)) : 1.0F;
      this.popup(this.title(head), sub, pitch);
      if (this.chatLine.get()) {
         this.chatLine(head, count, victim);
      }
   }

   private void chatLine(String head, int count, String victim) {
      String share = fill(this.copyText.get().isBlank() ? "I'm on a {streak} kill streak!" : this.copyText.get(), count, victim);
      boolean put = this.clickAction.is("Put In Chat");
      ClickEvent click = put ? new ClickEvent.SuggestCommand(share) : new ClickEvent.CopyToClipboard(share);
      Component hoverText = Component.literal(put ? "Click to put in chat:\n" : "Click to copy:\n").withStyle(Style.EMPTY.withColor(TextColor.fromRgb(0xA8A3B8)))
         .append(Component.literal(share).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(0xFFFFFF))));
      Style link = Style.EMPTY.withClickEvent(click).withHoverEvent(new HoverEvent.ShowText(hoverText));
      MutableComponent line = Component.empty().withStyle(link)
         .append(this.title(head))
         .append(this.text(" · ").withStyle(link))
         .append(this.template("{victim}", "{victim}", victim).withStyle(link))
         .append(Component.literal(put ? "  [Put in chat]" : "  [Copy]").withStyle(link.withColor(TextColor.fromRgb(0x8FD0FF)).withUnderlined(true)));
      this.chat(line);
   }

   private static String fill(String text, int count, String victim) {
      return text.replace("{streak}", String.valueOf(count)).replace("{victim}", victim);
   }
}
