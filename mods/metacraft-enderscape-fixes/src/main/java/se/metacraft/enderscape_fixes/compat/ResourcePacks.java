package se.metacraft.enderscape_fixes.compat;

import se.metacraft.enderscape_fixes.EnderscapeFixes;
import se.metacraft.resource_packs.MRPModAssets;

public class ResourcePacks {

	public static void addEnderscapeSource() {
		MRPModAssets.addModAssets("enderscape", "Enderscape Sounds", EnderscapeFixes::isSound);
	}

}
