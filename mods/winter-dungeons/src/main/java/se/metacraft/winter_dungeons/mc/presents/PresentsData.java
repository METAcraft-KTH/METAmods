package se.metacraft.winter_dungeons.mc.presents;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import se.metacraft.winter_dungeons.core.presents.PresentsLedger;
import se.metacraft.winter_dungeons.core.presents.PresentsResult;
import se.metacraft.winter_dungeons.core.presents.PresentsTally;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.util.Codecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;
import java.util.function.Consumer;

/**
 * Every Run's presents (rules in {@link PresentsLedger}) in world {@code SavedData} ({@code data/dungeons/presents.dat}),
 * written to disk in the tick of each change: what was collected and turned in survives a crash.
 */
public final class PresentsData extends SavedData {
	private static final Codec<PresentsData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codecs.PRESENTS_TALLY.listOf().fieldOf("active").forGetter(d -> d.ledger.active()),
			Codecs.PRESENTS_RESULT.listOf().fieldOf("results").forGetter(d -> d.ledger.results())
	).apply(i, PresentsData::new));

	private static final SavedDataType<PresentsData> TYPE = new SavedDataType<>(
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "presents"), PresentsData::new, CODEC, null);

	private final PresentsLedger ledger;

	private PresentsData() {
		this(List.of(), List.of());
	}

	private PresentsData(List<PresentsTally> active, List<PresentsResult> results) {
		this.ledger = new PresentsLedger(active, results);
	}

	/** Only to be read; change it with {@link #change}. */
	public static PresentsLedger ledger(MinecraftServer server) {
		return get(server).ledger;
	}

	static void change(MinecraftServer server, Consumer<PresentsLedger> change) {
		PresentsData data = get(server);
		change.accept(data.ledger);
		data.setDirty();
		server.getDataStorage().scheduleSave();
	}

	private static PresentsData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}
}
