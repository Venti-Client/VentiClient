package dev.venti.modules.killfx;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.animal.pig.Pig;

/** The entity types Kill Effects borrows (26.x moved the constants from {@code EntityType} to {@code EntityTypes}). */
@Environment(EnvType.CLIENT)
final class KillTypes {
   //? if >=26.2 {
   static final EntityType<Pig> PIG = net.minecraft.world.entity.EntityTypes.PIG;
   static final EntityType<LightningBolt> LIGHTNING_BOLT = net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT;
   static final EntityType<Display.TextDisplay> TEXT_DISPLAY = net.minecraft.world.entity.EntityTypes.TEXT_DISPLAY;
   static final EntityType<Display.BlockDisplay> BLOCK_DISPLAY = net.minecraft.world.entity.EntityTypes.BLOCK_DISPLAY;
   //?} else {
   /*static final EntityType<Pig> PIG = EntityType.PIG;
   static final EntityType<LightningBolt> LIGHTNING_BOLT = EntityType.LIGHTNING_BOLT;
   static final EntityType<Display.TextDisplay> TEXT_DISPLAY = EntityType.TEXT_DISPLAY;
   static final EntityType<Display.BlockDisplay> BLOCK_DISPLAY = EntityType.BLOCK_DISPLAY;
   *///?}

   private KillTypes() {
   }
}
