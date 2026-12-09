package dev.venti.modules.combatfx;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

@Environment(EnvType.CLIENT)
public final class CombatHits {
   private static final long ATTACK_WINDOW_MS = 700L;
   private static final long OWN_WINDOW_MS = 6000L;
   private static final long CRIT_WINDOW_MS = 400L;
   private static final Map<Integer, Long> OWN = new HashMap<>();
   private static final Map<Integer, Long> CRITS = new HashMap<>();
   private static boolean hooked;
   private static int attackedId = -1;
   private static long attackedAt;

   private CombatHits() {
   }

   static void hook() {
      if (hooked) {
         return;
      }

      hooked = true;
      AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
         if (world.isClientSide() && player == Minecraft.getInstance().player && listening()) {
            attackedId = entity.getId();
            attackedAt = System.currentTimeMillis();
            OWN.put(entity.getId(), attackedAt);
         }

         return InteractionResult.PASS;
      });
   }

   private static boolean listening() {
      return DamageNumbersModule.active() || HitMarkersModule.active();
   }

   public static void onDamage(ClientboundDamageEventPacket packet) {
      if (!listening()) {
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player == null || mc.level == null || packet.entityId() == player.getId()) {
         return;
      }

      long now = System.currentTimeMillis();
      int id = packet.entityId();
      int cause = packet.sourceCauseId();
      boolean mine = cause == player.getId() || cause < 0 && id == attackedId && now - attackedAt < ATTACK_WINDOW_MS;
      if (!mine) {
         return;
      }

      if (id == attackedId) {
         attackedId = -1;
      }

      OWN.put(id, now);
      Entity entity = mc.level.getEntity(id);
      if (entity instanceof LivingEntity living) {
         HitMarkersModule.landed(living);
      }
   }

   public static void onAnimate(ClientboundAnimatePacket packet) {
      if (packet.getAction() != ClientboundAnimatePacket.CRITICAL_HIT || !listening()) {
         return;
      }

      CRITS.put(packet.getId(), System.currentTimeMillis());
      HitMarkersModule.critical(packet.getId());
   }

   static boolean ownTarget(int id) {
      Long at = OWN.get(id);
      return at != null && System.currentTimeMillis() - at < OWN_WINDOW_MS;
   }

   static boolean recentCrit(int id) {
      Long at = CRITS.get(id);
      return at != null && System.currentTimeMillis() - at < CRIT_WINDOW_MS;
   }

   static void prune() {
      long now = System.currentTimeMillis();
      OWN.values().removeIf(at -> now - at > OWN_WINDOW_MS);
      CRITS.values().removeIf(at -> now - at > CRIT_WINDOW_MS);
   }
}
