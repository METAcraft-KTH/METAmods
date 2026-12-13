package se.metacraft.winter_dungeons.mc.room;

import com.mojang.serialization.Codec;
import se.metacraft.winter_dungeons.core.room.VariantPicks;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.util.Codecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/** {@link VariantPicks} in world {@code SavedData} ({@code data/dungeons/variant_picks.dat}). */
public final class VariantPicksData extends SavedData {
	private static final Codec<VariantPicksData> CODEC = Codecs.VARIANT_PICK.listOf()
			.xmap(entries -> new VariantPicksData(new VariantPicks(entries)), data -> data.picks.entries());

	private static final SavedDataType<VariantPicksData> TYPE = new SavedDataType<>(
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "variant_picks"), VariantPicksData::new, CODEC, null);

	private final VariantPicks picks;

	private VariantPicksData() {
		this(new VariantPicks(List.of()));
	}

	private VariantPicksData(VariantPicks picks) {
		this.picks = picks;
	}

	public static VariantPicksData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	/** Call {@link #setDirty} after changing it. */
	public VariantPicks picks() {
		return picks;
	}

	/** Written to disk straight away: after a crash it has to be known. */
	void saveNow(MinecraftServer server) {
		setDirty();
		server.getDataStorage().scheduleSave();
	}
}
