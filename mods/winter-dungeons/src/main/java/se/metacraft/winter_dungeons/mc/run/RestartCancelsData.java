package se.metacraft.winter_dungeons.mc.run;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import se.metacraft.winter_dungeons.core.run.RestartCancels;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * World {@code SavedData} ({@code data/dungeons/restart_cancels.dat}): Participants of Runs cancelled at
 * startup or stopped by an admin while they were offline, who haven't logged in since, so they still get the
 * notice after further restarts.
 */
public final class RestartCancelsData extends SavedData {
	/** {@code admin}: stopped by an admin rather than cancelled at startup (absent in older saves = false). */
	private record Pending(UUID runId, List<UUID> players, boolean admin) {
		static final Codec<Pending> CODEC = RecordCodecBuilder.create(i -> i.group(
				UUIDUtil.CODEC.fieldOf("runId").forGetter(Pending::runId),
				UUIDUtil.CODEC.listOf().fieldOf("players").forGetter(Pending::players),
				Codec.BOOL.optionalFieldOf("admin", false).forGetter(Pending::admin)
		).apply(i, Pending::new));
	}

	private static final Codec<RestartCancelsData> CODEC = Pending.CODEC.listOf()
			.xmap(RestartCancelsData::new, data -> data.pending);

	private static final SavedDataType<RestartCancelsData> TYPE = new SavedDataType<>(
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "restart_cancels"),
			RestartCancelsData::new, CODEC, null);

	private final List<Pending> pending;

	private RestartCancelsData() {
		this(List.of());
	}

	private RestartCancelsData(List<Pending> pending) {
		this.pending = new ArrayList<>(pending);
	}

	public static RestartCancelsData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	public RestartCancels load() {
		Map<UUID, Set<UUID>> restart = new HashMap<>();
		Map<UUID, Set<UUID>> admin = new HashMap<>();
		pending.forEach(p -> (p.admin() ? admin : restart).put(p.runId(), Set.copyOf(p.players())));
		return new RestartCancels(restart, admin);
	}

	public void set(RestartCancels cancels) {
		pending.clear();
		cancels.pending().forEach((run, players) -> pending.add(new Pending(run, List.copyOf(players), false)));
		cancels.adminPending().forEach((run, players) -> pending.add(new Pending(run, List.copyOf(players), true)));
		setDirty();
	}
}
