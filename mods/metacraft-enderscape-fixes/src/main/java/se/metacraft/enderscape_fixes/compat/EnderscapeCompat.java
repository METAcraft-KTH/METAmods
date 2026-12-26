package se.metacraft.enderscape_fixes.compat;

import net.minecraft.resources.Identifier;
import net.penumbra.enderscape.registry.structure.EnderscapeStructures;

public class EnderscapeCompat {

	public static Identifier getStrongholdID() {
		return EnderscapeStructures.STRONGHOLD.identifier();
	}

}
