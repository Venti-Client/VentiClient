package dev.venti.modules.misc;

import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.hud.PopupOverlay;
import dev.venti.util.VentiChat;
import java.util.Locale;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class BullyingModule extends Module {
   private static final String[] LAUGHS = {"😂", "🤣", "💀", "😹", "😭"};
   private static final String[] UNBREAKABLE_TITLES = {
      "are you seriously trying to break {block}? \uD83D\uDE02",
      "bro. it's {block}. \uD83D\uDC80",
      "{block}?? really?? \uD83E\uDD23",
      "WHAT are you doing \uD83D\uDE2D",
      "not the {block} again \uD83D\uDE02",
      "sir this is {block} \uD83D\uDC80",
      "who's gonna tell him \uD83E\uDD23",
      "breaking news: local idiot vs {block} \uD83D\uDE02",
      "is this a cry for help \uD83D\uDE2D",
      "bro woke up and chose {block} \uD83D\uDC80"
   };
   private static final String[] UNBREAKABLE = {
      "{block} has been undefeated since 2009",
      "ur not getting through that one chief",
      "that block has more hp than you have braincells",
      "keep clicking, maybe it'll feel bad for you",
      "this is the saddest thing i've seen all day",
      "even herobrine is laughing rn",
      "imagine getting outplayed by a block",
      "u good bro?",
      "nah this is actually crazy",
      "someone take his mouse away",
      "it's not gonna break. ever. like ever ever",
      "you could've built a whole house by now",
      "mojang really said no and you said yes",
      "the block isn't even trying and it's winning",
      "clicking harder doesn't do anything btw",
      "certified {block} enjoyer",
      "the server is watching you do this",
      "your mouse is begging for mercy",
      "this is a block, not a challenge",
      "plot twist: it was never gonna break",
      "you and {block} have something in common: zero progress",
      "patience is a virtue but this isn't it",
      "the definition of insanity is right here",
      "{block} 1, you 0, and it's not close",
      "ok but what was the plan here",
      "speedrun to nowhere any%",
      "this would be a great clip for a fail compilation",
      "nobody tell him about creative mode",
      "the block just yawned",
      "admins are screenshotting this",
      "respectfully, what is wrong with you",
      "you're giving the block confidence",
      "maybe try asking it nicely",
      "this is why you don't get invited to smps",
      "that's a 0% chance and you're still trying"
   };
   private static final String[] HAND_TITLES = {
      "punching {block}?? in this economy?? \uD83D\uDE02",
      "bro is mining with his HANDS \uD83D\uDC80",
      "where is your pickaxe \uD83E\uDD23",
      "fists vs {block}, round 1 \uD83D\uDE2D",
      "bare hands on {block} is crazy work \uD83D\uDE02",
      "who taught you to mine \uD83D\uDC80",
      "your hands aren't a tool bro \uD83E\uDD23",
      "caveman mining in 2026 \uD83D\uDE39",
      "this is painful to watch \uD83D\uDE2D"
   };
   private static final String[] HAND = {
      "bro thinks his fists are a pickaxe",
      "ur knuckles are gonna fall off",
      "craft a pickaxe challenge (impossible)",
      "that's not how you get diamonds lil bro",
      "you're getting nothing from that btw",
      "steve would be ashamed",
      "speedrunning carpal tunnel",
      "a wooden pickaxe is 3 planks and 2 sticks. just saying",
      "the rock is winning",
      "one punch man ahh mining",
      "the tree you punched earlier is laughing at you",
      "this is gonna take a while huh",
      "even a villager knows to use a pickaxe",
      "your hand called. it wants a break",
      "it's not even gonna drop anything",
      "the crafting table is right there",
      "tools were invented for a reason",
      "ok rambo calm down",
      "you're gonna need a bandaid after this",
      "your fingers are filing for divorce",
      "hitting {block} like it owes you money",
      "this is how you lose a fight to a rock",
      "even zombies use better tools than this",
      "tutorial island called, they want you back",
      "the {block} isn't impressed",
      "mining with vibes only",
      "ancient caveman technique",
      "that's gonna leave a mark (on you, not the block)",
      "imagine having hands and choosing violence",
      "your pickaxe is crying in your inventory somewhere",
      "the grind is real but so is the stupidity",
      "go punch a tree like a normal person"
   };
   private final BooleanSetting unbreakable = this.add("unbreakable", new BooleanSetting("Unbreakable Blocks", true));
   private final BooleanSetting bareHands = this.add("bare-hands", new BooleanSetting("Bare Hands On Stone & Ores", true));
   private final BooleanSetting emojiRain = this.add("emoji-rain", new BooleanSetting("Laughing Emoji Rain", true));
   private final BooleanSetting sound = this.add("sound", new BooleanSetting("Laugh Sound", true));
   private final Random random = new Random();
   private BlockPos target;
   private int held;
   private long last;
   private final java.util.Map<String[], java.util.ArrayDeque<Integer>> bags = new java.util.IdentityHashMap<>();
   private Component shown;

   public BullyingModule() {
      super("bullying", "Bullying", "Roasts you when you try to break unbreakable blocks or punch stone and ores with your bare hands. Turn off with -bullying off.", ModuleCategory.MISC, true);
      this.group("Bullying/When", this.unbreakable, this.bareHands);
      this.group("Bullying/Effects", this.emojiRain, this.sound);
   }

   public static BullyingModule get() {
      return Modules.get(BullyingModule.class);
   }

   public static void command(String arg) {
      BullyingModule m = get();
      if (m == null) {
         return;
      }

      String a = arg == null ? "" : arg.toLowerCase(Locale.ROOT);
      boolean on = switch (a) {
         case "on" -> true;
         case "off" -> false;
         default -> !m.isEnabled();
      };
      m.setEnabled(on);
      VentiChat.info(on ? "Bullying is back on. Good luck." : "Bullying is off. You're safe... for now.");
   }

   @Override
   protected void onTick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null || Mc.screen() != null || mc.player.isCreative() || mc.player.isSpectator()
         || !mc.options.keyAttack.isDown() || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
         this.held = 0;
         return;
      }

      BlockPos pos = hit.getBlockPos();
      BlockState state = mc.level.getBlockState(pos);
      boolean solid = state.getDestroySpeed(mc.level, pos) < 0.0F;
      boolean punching = !solid && mc.player.getMainHandItem().isEmpty() && state.requiresCorrectToolForDrops();
      if (!(solid && this.unbreakable.get()) && !(punching && this.bareHands.get())) {
         this.held = 0;
         return;
      }

      if (!pos.equals(this.target)) {
         this.target = pos.immutable();
         this.held = 0;
      }

      if (this.shown != null) {
         PopupOverlay.hold(this.shown, 3.0F);
      }

      long now = System.currentTimeMillis();
      if (++this.held >= 10 && now - this.last >= 3000L) {
         this.last = now;
         this.roast(mc, state, solid);
      }
   }

   private void roast(Minecraft mc, BlockState state, boolean solid) {
      String block = state.getBlock().getName().getString().toLowerCase(Locale.ROOT);
      String[] titles = solid ? UNBREAKABLE_TITLES : HAND_TITLES;
      String[] lines = solid ? UNBREAKABLE : HAND;
      String title = titles[this.draw(titles)].replace("{block}", block);
      String line = lines[this.draw(lines)].replace("{block}", block);
      Style titleStyle = VentiChat.popupStyle(Style.EMPTY, "Manrope", true).withColor(TextColor.fromRgb(0xFFD84D));
      Style lineStyle = VentiChat.popupStyle(Style.EMPTY, "Manrope", false).withColor(TextColor.fromRgb(0xF2EEFF));
      this.shown = Component.literal(title).withStyle(titleStyle);
      PopupOverlay.show(this.shown, Component.literal(line).withStyle(lineStyle), 0.62F, 3.0F, true, "Bounce", true, 2.6F);
      if (this.emojiRain.get()) {
         PopupOverlay.rain(LAUGHS, 20, 2.8F);
      }

      if (this.sound.get()) {
         mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WITCH_CELEBRATE, 0.95F + this.random.nextFloat() * 0.25F, 0.9F));
      }
   }

   private int draw(String[] pool) {
      java.util.ArrayDeque<Integer> bag = this.bags.computeIfAbsent(pool, key -> new java.util.ArrayDeque<>());
      if (bag.isEmpty()) {
         java.util.List<Integer> order = new java.util.ArrayList<>();
         for (int i = 0; i < pool.length; i++) {
            order.add(i);
         }

         java.util.Collections.shuffle(order, this.random);
         bag.addAll(order);
      }

      return bag.poll();
   }
}
