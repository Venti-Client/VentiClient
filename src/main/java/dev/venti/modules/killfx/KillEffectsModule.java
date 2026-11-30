package dev.venti.modules.killfx;

import dev.venti.config.ActionSetting;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.StringSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.hitfx.HitFxSound;
import dev.venti.modules.hitfx.LoudSoundInstance;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Kill Effects: when you kill a player (or, optionally, any mob) a cosmetic effect plays where it died.
 * Purely client-side: the effects are local particles, local sounds and fake entities added only to your own
 * client world under negative ids, so only you see them and nothing is ever sent to the server.
 *
 * <p>Kill detection is best effort. An entity counts as your kill when it starts dying (health 0, which starts
 * the death animation) within {@link #WINDOW_MS} of you damaging it. "Damaging" means the server's damage
 * event named you as the cause (this also covers your arrows and tridents), or, as a fallback for servers that
 * leave the cause out, that you attacked it. If someone else damages it after you, your claim is dropped.
 * For players, a vanilla death message naming you as the killer also counts.
 */
@Environment(EnvType.CLIENT)
public final class KillEffectsModule extends Module {
   static final String LIGHTNING = "Lightning";
   static final String PIG = "Saddled Pig";
   static final String TEXT = "Kill Text";
   static final String SOUL = "Soul Burst";
   static final String FIREWORK = "Firework";
   static final String CRIMSON = "Crimson";
   static final String TOMBSTONE = "Tombstone";
   static final String CONFETTI = "Confetti";
   static final String RANDOM = "Random";
   private static final String[] EFFECTS = {LIGHTNING, PIG, TEXT, SOUL, FIREWORK, CRIMSON, TOMBSTONE, CONFETTI};
   private static final String NO_SOUND = "None";
   /** How long after your last hit a death still counts as yours. */
   private static final long WINDOW_MS = 3000L;
   /** How long a counted entity id stays blocked from counting again. */
   private static final long COUNTED_MS = 60000L;
   private static final int MAX_BURSTS = 32;
   private static boolean hooked;

   private final ModeSetting effect = this.add("effect", new ModeSetting("Effect", LIGHTNING, LIGHTNING, PIG, TEXT, SOUL, FIREWORK, CRIMSON, TOMBSTONE, CONFETTI, RANDOM));
   private final BooleanSetting playersOnly = this.add("players-only", new BooleanSetting("Players Only", true));
   private final NumberSetting scale = this.add("scale", new NumberSetting("Effect Scale", 1.0F, 0.5F, 2.5F).step(0.1F));
   private final NumberSetting duration = this.add("duration", new NumberSetting("Effect Duration", 3.0F, 1.0F, 8.0F).step(0.5F));
   private final BooleanSetting alwaysText = this.add("always-text", new BooleanSetting("Kill Text With Every Effect", false));
   private final StringSetting textTemplate = this.add("text-template", new StringSetting("Kill Text Template", "&c&l☠ &f{victim}"));
   private final NumberSetting lightningVolume = this.add("lightning-volume", new NumberSetting("Lightning Volume %", 60.0F, 0.0F, 300.0F).step(5.0F));
   private final BooleanSetting hideFlash = this.add("hide-lightning-flash", new BooleanSetting("Hide Lightning Flash", true));
   private final ModeSetting killSound = this.add("kill-sound", new ModeSetting("Kill Sound", NO_SOUND, soundModes()));
   private final NumberSetting killSoundVolume = this.add("kill-sound-volume", new NumberSetting("Kill Sound Volume %", 100.0F, 0.0F, 300.0F).step(5.0F));
   private final BooleanSetting chatMessage = this.add("chat-message", new BooleanSetting("Chat Message", false));
   /** Entity id -> when you last damaged it. */
   private final Map<Integer, Long> recent = new HashMap<>();
   /** Entity id -> when it was counted as your kill. */
   private final Map<Integer, Long> counted = new HashMap<>();
   private final List<ParticleBursts.Burst> bursts = new ArrayList<>();
   private ClientLevel boundLevel;
   private boolean wasDead;
   private int streak;

   public KillEffectsModule() {
      super(
         "kill-effects",
         "Kill Effects",
         "A cosmetic effect where a player you kill dies: lightning, a flying pig, kill text and more. Client-side only: only you see it.",
         ModuleCategory.RENDER
      );
      this.scale.visibleWhen(() -> !this.effect.is(LIGHTNING) || this.alwaysText.get());
      this.duration.visibleWhen(() -> this.effect.is(PIG) || this.effect.is(TEXT) || this.effect.is(TOMBSTONE) || this.effect.is(RANDOM) || this.alwaysText.get());
      this.alwaysText.visibleWhen(() -> !this.effect.is(TEXT));
      this.textTemplate.visibleWhen(() -> this.effect.is(TEXT) || this.effect.is(RANDOM) || this.alwaysText.get());
      this.lightningVolume.visibleWhen(() -> this.effect.is(LIGHTNING) || this.effect.is(RANDOM));
      this.hideFlash.visibleWhen(() -> this.effect.is(LIGHTNING) || this.effect.is(RANDOM));
      this.killSoundVolume.visibleWhen(() -> !this.killSound.is(NO_SOUND));
      this.add("preview", new ActionSetting("Preview Effect", this::preview));
      init();
   }

   private static String[] soundModes() {
      HitFxSound[] sounds = HitFxSound.values();
      String[] modes = new String[sounds.length + 1];
      modes[0] = NO_SOUND;
      for (int i = 0; i < sounds.length; i++) {
         modes[i + 1] = sounds[i].tag;
      }

      return modes;
   }

   private static KillEffectsModule active() {
      KillEffectsModule module = Modules.get(KillEffectsModule.class);
      return module != null && module.isEnabled() ? module : null;
   }

   private static void init() {
      if (hooked) {
         return;
      }

      hooked = true;
      AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
         if (world.isClientSide() && player == Minecraft.getInstance().player) {
            KillEffectsModule module = active();
            if (module != null) {
               module.markDamaged(entity);
            }
         }

         return InteractionResult.PASS;
      });
      ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
         KillEffectsModule module = active();
         if (module != null && !overlay) {
            module.onGameMessage(message);
         }
      });
   }

   @Override
   protected void onEnable() {
      this.resetTracking();
   }

   @Override
   protected void onDisable() {
      this.resetTracking();
      this.bursts.clear();
      LocalEntities.clear();
   }

   private void resetTracking() {
      this.recent.clear();
      this.counted.clear();
      this.boundLevel = Minecraft.getInstance().level;
      this.wasDead = false;
   }

   // ---- detection ----

   /** Called on the client thread for every damage packet (EntityDamageMixin). */
   public static void onEntityDamage(ClientboundDamageEventPacket packet) {
      KillEffectsModule module = active();
      if (module != null) {
         module.handleDamage(packet);
      }
   }

   private void handleDamage(ClientboundDamageEventPacket packet) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null) {
         return;
      }

      int me = mc.player.getId();
      if (packet.sourceCauseId() == me || packet.sourceDirectId() == me) {
         this.markDamaged(mc.level.getEntity(packet.entityId()));
      } else if (packet.sourceCauseId() >= 0) {
         // Someone (or something) else hit it after you: the kill is theirs.
         this.recent.remove(packet.entityId());
      }
   }

   private boolean eligible(Entity entity) {
      Minecraft mc = Minecraft.getInstance();
      if (!(entity instanceof LivingEntity) || entity == mc.player || entity instanceof ArmorStand) {
         return false;
      }

      return entity instanceof Player || !this.playersOnly.get();
   }

   private void markDamaged(Entity entity) {
      if (this.eligible(entity) && !this.counted.containsKey(entity.getId())) {
         this.recent.put(entity.getId(), System.currentTimeMillis());
      }
   }

   private void onGameMessage(Component message) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null || !(message.getContents() instanceof TranslatableContents death)) {
         return;
      }

      Object[] args = death.getArgs();
      if (!death.getKey().startsWith("death.") || args.length < 2) {
         return;
      }

      String killer = plain(args[1]);
      if (!killer.equals(mc.player.getName().getString()) && !killer.equals(mc.player.getDisplayName().getString())) {
         return;
      }

      String victim = plain(args[0]);
      for (Player player : mc.level.players()) {
         if (player != mc.player && (victim.equals(player.getName().getString()) || victim.equals(player.getDisplayName().getString()))) {
            this.onKill(player);
            return;
         }
      }
   }

   private static String plain(Object arg) {
      return arg instanceof Component component ? component.getString() : String.valueOf(arg);
   }

   @Override
   protected void onTick() {
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (level != this.boundLevel) {
         this.recent.clear();
         this.counted.clear();
         this.bursts.clear();
         if (level == null) {
            this.streak = 0;
         }

         this.boundLevel = level;
      }

      LocalEntities.tick(level);
      if (level == null || mc.player == null) {
         return;
      }

      boolean dead = mc.player.isDeadOrDying();
      if (dead && !this.wasDead) {
         this.streak = 0;
      }

      this.wasDead = dead;
      long now = System.currentTimeMillis();
      Iterator<Map.Entry<Integer, Long>> it = this.recent.entrySet().iterator();
      while (it.hasNext()) {
         Map.Entry<Integer, Long> entry = it.next();
         Entity entity = level.getEntity(entry.getKey());
         if (entity instanceof LivingEntity living && living.isDeadOrDying()) {
            it.remove();
            this.onKill(living);
         } else if (now - entry.getValue() > WINDOW_MS) {
            it.remove();
         }
      }

      this.counted.values().removeIf(time -> now - time > COUNTED_MS);
      if (!mc.isPaused()) {
         this.bursts.removeIf(burst -> !burst.tick(level));
      }
   }

   private void onKill(LivingEntity victim) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null || victim == mc.player || this.counted.containsKey(victim.getId())) {
         return;
      }

      this.counted.put(victim.getId(), System.currentTimeMillis());
      this.recent.remove(victim.getId());
      this.streak++;
      String name = victim.getName().getString();
      this.play(mc.level, victim.position(), victim.getBbHeight(), name, this.streak);
      this.playKillSound(mc);
      if (this.chatMessage.get()) {
         MutableComponent line = Component.literal("☠ You killed ").withStyle(ChatFormatting.WHITE)
            .append(Component.literal(name).withStyle(ChatFormatting.RED))
            .append(Component.literal(" (streak " + this.streak + ")").withStyle(ChatFormatting.GRAY));
         // Local only: Module.chat adds it to your own chat window (with the shared Venti prefix), never sent.
         this.chat(line);
      }
   }

   /** Plays the chosen effect a few blocks in front of you, as if you had just killed someone there. */
   private void preview() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null) {
         return;
      }

      Vec3 look = mc.player.getLookAngle();
      Vec3 flat = new Vec3(look.x, 0.0, look.z);
      flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : flat.normalize();
      Vec3 spot = mc.player.position().add(flat.scale(4.0));
      this.play(mc.level, spot, 1.8F, "Steve", Math.max(1, this.streak));
      this.playKillSound(mc);
   }

   // ---- effects ----

   private void play(ClientLevel level, Vec3 pos, float height, String victim, int streak) {
      String chosen = this.effect.get();
      if (RANDOM.equals(chosen)) {
         chosen = EFFECTS[ThreadLocalRandom.current().nextInt(EFFECTS.length)];
      }

      float size = this.scale.get();
      int life = Math.round(this.duration.get() * 20.0F);
      switch (chosen) {
         case LIGHTNING -> this.lightning(level, pos);
         case PIG -> {
            KillPig pig = LocalEntities.spawn(level, new KillPig(level, life, size), pos.x, pos.y, pos.z, life);
            pig.start();
            level.playLocalSound(pos.x, pos.y, pos.z, SoundEvents.PIG_SADDLE.value(), SoundSource.NEUTRAL, 1.0F, 1.0F, false);
         }
         case TEXT -> this.killText(level, pos, height, victim, streak, size, life);
         case SOUL -> this.addBurst(new ParticleBursts.SoulBurst(pos.x, pos.y, pos.z, size, height));
         case FIREWORK -> this.addBurst(new ParticleBursts.Firework(pos.x, pos.y, pos.z, size, height));
         case CRIMSON -> this.addBurst(new ParticleBursts.Crimson(pos.x, pos.y, pos.z, size, height));
         case TOMBSTONE -> this.tombstone(level, pos, victim, size, life);
         case CONFETTI -> this.addBurst(new ParticleBursts.Confetti(pos.x, pos.y, pos.z, size, height));
         default -> {
         }
      }

      if (this.alwaysText.get() && !TEXT.equals(chosen)) {
         this.killText(level, pos, height, victim, streak, size, life);
      }
   }

   private void addBurst(ParticleBursts.Burst burst) {
      if (this.bursts.size() < MAX_BURSTS) {
         this.bursts.add(burst);
      }
   }

   private void lightning(ClientLevel level, Vec3 pos) {
      LocalEntities.spawn(level, new KillBolt(level, !this.hideFlash.get()), pos.x, pos.y, pos.z, KillBolt.LIFE);
      float volume = this.lightningVolume.get() / 100.0F;
      RandomSource random = RandomSource.create();
      this.playLoud(SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, volume, 0.8F + random.nextFloat() * 0.2F, pos);
      this.playLoud(SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.WEATHER, volume, 0.5F + random.nextFloat() * 0.2F, pos);
   }

   private void killText(ClientLevel level, Vec3 pos, float height, String victim, int streak, float size, int life) {
      Minecraft mc = Minecraft.getInstance();
      String you = mc.player != null ? mc.player.getName().getString() : "";
      String template = this.textTemplate.get().replace("{victim}", victim).replace("{you}", you).replace("{streak}", Integer.toString(streak));
      Component text = KillTextFormat.parse(template);
      float rise = 1.1F * size;
      FloatingDisplays.Text display = new FloatingDisplays.Text(
         level,
         text,
         1.4F * size,
         true,
         true,
         life,
         t -> rise * (1.0 - Math.pow(1.0 - t, 3.0)),
         t -> Math.min(1.0, t * 8.0) * (t < 0.6 ? 1.0 : 1.0 - (t - 0.6) / 0.4)
      );
      LocalEntities.spawn(level, display, pos.x, pos.y + height + 0.35, pos.z, life).start();
   }

   private void tombstone(ClientLevel level, Vec3 pos, String victim, float size, int life) {
      Minecraft mc = Minecraft.getInstance();
      int total = life + 40;
      float w = 0.62F * size;
      float h = 0.9F * size;
      float d = 0.18F * size;
      // Face whoever is looking: you.
      double dx = mc.player != null ? mc.player.getX() - pos.x : 0.0;
      double dz = mc.player != null ? mc.player.getZ() - pos.z : 1.0;
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      double fx = -Math.sin(Math.toRadians(yaw));
      double fz = Math.cos(Math.toRadians(yaw));
      // Rises out of the ground, stands, then sinks back in.
      java.util.function.DoubleUnaryOperator lift = t -> {
         if (t < 0.1) {
            double k = 1.0 - t / 0.1;
            return -(h + 0.05) * k * k;
         } else if (t > 0.78) {
            double k = (t - 0.78) / 0.22;
            return -(h + 0.1) * k * k;
         }

         return 0.0;
      };
      FloatingDisplays.Block stone = new FloatingDisplays.Block(
         level, Blocks.STONE_BRICKS.defaultBlockState(), FloatingDisplays.scaled(w, h, d, -w / 2.0F, 0.0F, -d / 2.0F), total, lift
      );
      stone.setYRot(yaw);
      LocalEntities.spawn(level, stone, pos.x, pos.y, pos.z, total).start();

      Component epitaph = Component.literal("R.I.P").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.BOLD)
         .append(Component.literal("\n" + victim).withStyle(style -> style.withBold(false).withColor(ChatFormatting.BLACK)));
      int widest = Math.max(mc.font.width("R.I.P"), mc.font.width(victim));
      float textScale = Math.min(0.55F * size, w * 0.85F / Math.max(1, widest * 0.025F));
      double offset = d / 2.0 + 0.012;
      FloatingDisplays.Text text = new FloatingDisplays.Text(level, epitaph, textScale, false, false, total, lift, t -> 1.0);
      text.setYRot(yaw);
      LocalEntities.spawn(level, text, pos.x + fx * offset, pos.y + h * 0.3, pos.z + fz * offset, total).start();
      level.playLocalSound(pos.x, pos.y, pos.z, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1.0F, 0.7F, false);
      level.addDestroyBlockEffect(net.minecraft.core.BlockPos.containing(pos.x, pos.y - 0.5, pos.z), Blocks.STONE_BRICKS.defaultBlockState());
   }

   // ---- sounds ----

   private void playKillSound(Minecraft mc) {
      if (this.killSound.is(NO_SOUND) || mc.player == null) {
         return;
      }

      for (HitFxSound sound : HitFxSound.values()) {
         if (this.killSound.is(sound.tag)) {
            this.playLoud(sound.next(), SoundSource.PLAYERS, this.killSoundVolume.get() / 100.0F, 1.0F, mc.player.position());
            return;
         }
      }
   }

   /** Plays a local sound; above 100% the same sound is started several times at once, like Hit FX does. */
   private void playLoud(SoundEvent sound, SoundSource source, float volume, float pitch, Vec3 pos) {
      if (volume <= 0.0F) {
         return;
      }

      long seed = RandomSource.create().nextLong();
      int copies = Math.max(1, (int)Math.ceil(volume));
      for (int i = 0; i < copies; i++) {
         Minecraft.getInstance()
            .getSoundManager()
            .play(new LoudSoundInstance(sound, source, volume / copies, pitch, RandomSource.create(seed), pos.x, pos.y, pos.z, false));
      }
   }
}
