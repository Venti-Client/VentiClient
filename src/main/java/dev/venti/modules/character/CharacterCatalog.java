package dev.venti.modules.character;

import dev.venti.modules.character.designs.Aoi;
import dev.venti.modules.character.designs.Bruno;
import dev.venti.modules.character.designs.Kiko;
import dev.venti.modules.character.designs.Luna;
import dev.venti.modules.character.designs.Mika;
import dev.venti.modules.character.designs.Nova;
import dev.venti.modules.character.designs.Puffpaw;
import dev.venti.modules.character.designs.Sakura;
import dev.venti.modules.character.designs.Tango;
import dev.venti.modules.character.designs.Thump;
import dev.venti.modules.character.kit.BakedDesign;
import dev.venti.modules.character.kit.CharacterDesign;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class CharacterCatalog {
   private static final List<CharacterDesign> BUILT_IN = List.of(
      new Sakura(),
      new Luna(),
      new Mika(),
      new Aoi(),
      new Tango(),
      new Bruno(),
      new Nova(),
      new Kiko(),
      new Thump(),
      new Puffpaw()
   );
   private static volatile List<CharacterDesign> designs = BUILT_IN;

   private CharacterCatalog() {
   }

   public static List<CharacterDesign> all() {
      return designs;
   }

   static boolean refresh() {
      List<CharacterDesign> next = new ArrayList<>(BUILT_IN);
      List<String> taken = new ArrayList<>(names(BUILT_IN));

      for (BakedDesign custom : CustomCharacters.scan()) {
         if (!taken.contains(custom.name())) {
            taken.add(custom.name());
            next.add(custom);
         }
      }

      List<CharacterDesign> old = designs;
      designs = List.copyOf(next);
      if (old.size() != next.size()) {
         return true;
      } else {
         for (int i = 0; i < next.size(); i++) {
            if (!old.get(i).id().equals(next.get(i).id())) {
               return true;
            }
         }

         return false;
      }
   }

   static List<String> names() {
      return names(designs);
   }

   private static List<String> names(List<CharacterDesign> list) {
      List<String> out = new ArrayList<>(list.size());

      for (CharacterDesign design : list) {
         out.add(design.name());
      }

      return out;
   }

   static CharacterDesign byName(String name) {
      List<CharacterDesign> list = designs;

      for (CharacterDesign design : list) {
         if (design.name().equals(name)) {
            return design;
         }
      }

      return list.get(0);
   }
}
