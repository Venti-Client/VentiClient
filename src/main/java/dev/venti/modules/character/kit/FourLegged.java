package dev.venti.modules.character.kit;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * A design that also comes as a four-legged animal. The Avatar module's "Animal Pose" setting is shown for it and, set
 * to Four Legs, wears {@link #fourLegs()} instead (a separate design with its own id, so both poses cache separately).
 */
@Environment(EnvType.CLIENT)
public interface FourLegged {
   CharacterDesign fourLegs();
}
