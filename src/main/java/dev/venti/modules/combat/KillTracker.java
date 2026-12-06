package dev.venti.modules.combat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Environment(EnvType.CLIENT)
public final class KillTracker {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   public static final long KILL_WINDOW_MS = 3000L;
   public static final long DEATH_WINDOW_MS = 10000L;
   private static final long COUNTED_MS = 60000L;
   private static final long DEATH_MESSAGE_WAIT_MS = 1500L;

   public interface Listener {
      boolean listening();

      default void onKill(LivingEntity victim) {
      }

      default void onDeath(UUID killer, String killerName) {
      }
   }

   public record Fighter(UUID uuid, String name, int entityId, long time) {
   }

   private static final List<Listener> LISTENERS = new ArrayList<>();
   private static final Map<Integer, Long> RECENT = new HashMap<>();
   private static final Map<Integer, Long> COUNTED = new HashMap<>();
   private static boolean hooked;
   private static ClientLevel boundLevel;
   private static boolean wasDead;
   private static long deathReportedAt;
   private static long deathPendingSince;
   private static Fighter lastHit;
   private static Fighter lastHitBy;

   private KillTracker() {
   }

   public static void register(Listener listener) {
      LISTENERS.add(listener);
      hook();
   }

   private static boolean active() {
      for (Listener listener : LISTENERS) {
         if (listener.listening()) {
            return true;
         }
      }

      return false;
   }

   public static Fighter lastHit() {
      return lastHit;
   }

   public static Fighter lastHitBy() {
      return lastHitBy;
   }

   private static void hook() {
      if (hooked) {
         return;
      }

      hooked = true;
      AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
         if (world.isClientSide() && player == Minecraft.getInstance().player && active()) {
            markDamaged(entity);
         }

         return InteractionResult.PASS;
      });
      ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
         if (!overlay && active()) {
            try {
               onGameMessage(message);
            } catch (RuntimeException e) {
               LOGGER.error("[Venti] Kill tracker failed to read a chat message", e);
            }
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         try {
            tick(client);
         } catch (RuntimeException e) {
            LOGGER.error("[Venti] Kill tracker tick failed", e);
         }
      });
   }

   public static void onEntityDamage(ClientboundDamageEventPacket packet) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null || !active()) {
         return;
      }

      int me = mc.player.getId();
      long now = System.currentTimeMillis();
      if (packet.entityId() == me) {
         if (mc.level.getEntity(packet.sourceCauseId()) instanceof Player attacker && attacker != mc.player) {
            lastHitBy = new Fighter(attacker.getUUID(), attacker.getGameProfile().name(), attacker.getId(), now);
         }
      } else if (packet.sourceCauseId() == me || packet.sourceDirectId() == me) {
         markDamaged(mc.level.getEntity(packet.entityId()));
      } else if (packet.sourceCauseId() >= 0) {
         RECENT.remove(packet.entityId());
      }
   }

   private static void markDamaged(Entity entity) {
      Minecraft mc = Minecraft.getInstance();
      if (!(entity instanceof LivingEntity) || entity == mc.player || entity instanceof ArmorStand || COUNTED.containsKey(entity.getId())) {
         return;
      }

      long now = System.currentTimeMillis();
      RECENT.put(entity.getId(), now);
      if (entity instanceof Player player) {
         lastHit = new Fighter(player.getUUID(), player.getGameProfile().name(), player.getId(), now);
      }
   }

   private static void onGameMessage(Component message) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null || !(message.getContents() instanceof TranslatableContents death)) {
         return;
      }

      Object[] args = death.getArgs();
      if (!death.getKey().startsWith("death.") || args.length < 1) {
         return;
      }

      String victim = plain(args[0]);
      String killer = args.length >= 2 ? plain(args[1]) : null;
      if (isMe(victim)) {
         if (killer != null && !isMe(killer)) {
            Player entity = playerNamed(killer);
            UUID uuid = entity != null ? entity.getUUID() : uuidFromTab(killer);
            String name = entity != null ? entity.getGameProfile().name() : killer;
            reportDeath(uuid, name);
         } else {
            reportDeath(null, null);
         }
      } else if (killer != null && isMe(killer)) {
         Player entity = playerNamed(victim);
         if (entity != null && entity != mc.player) {
            kill(entity);
         }
      }
   }

   private static String plain(Object arg) {
      return arg instanceof Component component ? component.getString() : String.valueOf(arg);
   }

   private static boolean isMe(String name) {
      Minecraft mc = Minecraft.getInstance();
      return mc.player != null && (name.equals(mc.player.getGameProfile().name()) || name.equals(mc.player.getDisplayName().getString()));
   }

   private static Player playerNamed(String name) {
      Minecraft mc = Minecraft.getInstance();
      for (Player player : mc.level.players()) {
         if (name.equals(player.getGameProfile().name()) || name.equals(player.getDisplayName().getString())) {
            return player;
         }
      }

      return null;
   }

   private static UUID uuidFromTab(String name) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.getConnection() != null) {
         PlayerInfo info = mc.getConnection().getPlayerInfo(name);
         if (info != null) {
            return info.getProfile().id();
         }
      }

      return null;
   }

   private static void tick(Minecraft mc) {
      ClientLevel level = mc.level;
      if (level != boundLevel) {
         RECENT.clear();
         COUNTED.clear();
         lastHit = null;
         lastHitBy = null;
         boundLevel = level;
      }

      if (level == null || mc.player == null || !active()) {
         return;
      }

      long now = System.currentTimeMillis();
      boolean dead = mc.player.isDeadOrDying();
      if (dead && !wasDead && now - deathReportedAt > 5000L) {
         deathPendingSince = now;
      } else if (!dead && wasDead) {
         deathReportedAt = 0L;
         deathPendingSince = 0L;
      }

      wasDead = dead;
      if (deathPendingSince != 0L && now - deathPendingSince > DEATH_MESSAGE_WAIT_MS) {
         Fighter by = lastHitBy;
         if (by != null && deathPendingSince - by.time() <= DEATH_WINDOW_MS) {
            reportDeath(by.uuid(), by.name());
         } else {
            reportDeath(null, null);
         }
      }

      Iterator<Map.Entry<Integer, Long>> it = RECENT.entrySet().iterator();
      while (it.hasNext()) {
         Map.Entry<Integer, Long> entry = it.next();
         Entity entity = level.getEntity(entry.getKey());
         if (entity instanceof LivingEntity living && living.isDeadOrDying()) {
            it.remove();
            kill(living);
         } else if (now - entry.getValue() > KILL_WINDOW_MS) {
            it.remove();
         }
      }

      COUNTED.values().removeIf(time -> now - time > COUNTED_MS);
   }

   private static void kill(LivingEntity victim) {
      Minecraft mc = Minecraft.getInstance();
      if (victim == mc.player || COUNTED.containsKey(victim.getId())) {
         return;
      }

      COUNTED.put(victim.getId(), System.currentTimeMillis());
      RECENT.remove(victim.getId());
      for (Listener listener : LISTENERS) {
         if (listener.listening()) {
            try {
               listener.onKill(victim);
            } catch (RuntimeException e) {
               LOGGER.error("[Venti] Kill listener failed", e);
            }
         }
      }
   }

   private static void reportDeath(UUID killer, String killerName) {
      long now = System.currentTimeMillis();
      if (deathReportedAt != 0L && now - deathReportedAt < 5000L) {
         return;
      }

      deathReportedAt = now;
      deathPendingSince = 0L;
      lastHitBy = null;
      for (Listener listener : LISTENERS) {
         if (listener.listening()) {
            try {
               listener.onDeath(killer, killerName);
            } catch (RuntimeException e) {
               LOGGER.error("[Venti] Death listener failed", e);
            }
         }
      }
   }

   public static void simulateKill(LivingEntity victim) {
      kill(victim);
   }

   public static void simulateDeath(UUID killer, String killerName) {
      reportDeath(killer, killerName);
   }
}
