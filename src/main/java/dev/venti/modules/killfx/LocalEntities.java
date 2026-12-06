package dev.venti.modules.killfx;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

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

   private static void bind(ClientLevel world) {
      if (world != level) {
         LIVE.clear();
         DEADLINES.clear();
         level = world;
      }
   }

   static void remove(Entity entity) {
      if (!entity.isRemoved() && entity.level() instanceof ClientLevel world) {
         world.removeEntity(entity.getId(), Entity.RemovalReason.DISCARDED);
      }
   }
}
