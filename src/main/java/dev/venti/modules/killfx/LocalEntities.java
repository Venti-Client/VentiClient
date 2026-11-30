package dev.venti.modules.killfx;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

/**
 * Client-only entities for Kill Effects. They are added to the client world only, under negative ids the server
 * never uses, and are never mentioned in a packet. Each one removes itself when its animation ends; this list is
 * the safety net that removes stragglers (for example ones in a chunk that stopped ticking) and forgets them when
 * the world changes, so nothing leaks.
 */
@Environment(EnvType.CLIENT)
final class LocalEntities {
   private static final int FIRST_ID = -0x100000;
   private static final long GRACE_MS = 2000L;
   private static final List<Entity> LIVE = new ArrayList<>();
   private static final List<Long> DEADLINES = new ArrayList<>();
   private static int nextId = FIRST_ID;
   private static ClientLevel level;

   private LocalEntities() {
   }

   /** Adds a client-only entity at the given spot; it is removed after {@code lifeTicks} at the latest. */
   static <E extends Entity> E spawn(ClientLevel world, E entity, double x, double y, double z, int lifeTicks) {
      bind(world);
      int id;
      do {
         id = nextId--;
         if (nextId < -2_000_000_000) {
            nextId = FIRST_ID;
         }
      } while (world.getEntity(id) != null);

      entity.setId(id);
      entity.setPos(x, y, z);
      entity.setOldPosAndRot();
      world.addEntity(entity);
      LIVE.add(entity);
      DEADLINES.add(System.currentTimeMillis() + lifeTicks * 50L + GRACE_MS);
      return entity;
   }

   static void tick(ClientLevel world) {
      bind(world);
      long now = System.currentTimeMillis();
      for (int i = LIVE.size() - 1; i >= 0; i--) {
         Entity entity = LIVE.get(i);
         if (!entity.isRemoved() && now > DEADLINES.get(i) && world != null) {
            world.removeEntity(entity.getId(), Entity.RemovalReason.DISCARDED);
         }

         if (entity.isRemoved()) {
            LIVE.remove(i);
            DEADLINES.remove(i);
         }
      }
   }

   /** Removes every effect entity from the current world (module turned off). */
   static void clear() {
      if (level != null) {
         for (Entity entity : LIVE) {
            if (!entity.isRemoved()) {
               level.removeEntity(entity.getId(), Entity.RemovalReason.DISCARDED);
            }
         }
      }

      LIVE.clear();
      DEADLINES.clear();
   }

   static int count() {
      return LIVE.size();
   }

   /** A new or closed world took the old world's entities with it: just forget them. */
   private static void bind(ClientLevel world) {
      if (world != level) {
         LIVE.clear();
         DEADLINES.clear();
         level = world;
      }
   }

   /** Removes an effect entity from its own tick. */
   static void remove(Entity entity) {
      if (!entity.isRemoved() && entity.level() instanceof ClientLevel world) {
         world.removeEntity(entity.getId(), Entity.RemovalReason.DISCARDED);
      }
   }
}
