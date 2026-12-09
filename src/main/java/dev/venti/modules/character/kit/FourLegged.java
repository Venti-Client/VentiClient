package dev.venti.modules.character.kit;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public interface FourLegged {
   CharacterDesign fourLegs();
}
