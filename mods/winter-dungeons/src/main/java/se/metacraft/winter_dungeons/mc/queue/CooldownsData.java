package se.metacraft.winter_dungeons.mc.queue;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.queue.Cooldowns;
import se.metacraft.winter_dungeons.core.run.RunEnd;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;

import java.util.List;

/** World {@code SavedData} ({@code data/dungeons/cooldowns.dat}): who has just played which Dungeon ({@link Cooldowns}). */
public final class CooldownsData extends SavedData {
	private static final Codec<Cooldowns.Played> PLAYED = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("dungeon").forGetter(Cooldowns.Played::dungeon),
			UUIDUtil.CODEC.fieldOf("player").forGetter(Cooldowns.Played::player),
			Codec.LONG.fieldOf("endedAt").forGetter(Cooldowns.Played::endedAt)
	).apply(i, Cooldowns.Played::new));

	public static final Codec<CooldownsData> CODEC = PLAYED.listOf()
			.xmap(played -> new CooldownsData(new Cooldowns(played)), data -> data.cooldowns.all());

	private static final SavedDataType<CooldownsData> TYPE = new SavedDataType<>(
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "cooldowns"),
			() -> new CooldownsData(new Cooldowns(List.of())), CODEC, null);

	private final Cooldowns cooldowns;

	public CooldownsData(Cooldowns cooldowns) {
		this.cooldowns = cooldowns;
	}

	public Cooldowns cooldowns() {
		return cooldowns;
	}

	private static CooldownsData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	public static void runEnded(MinecraftServer server, RunEnd end) {
		CooldownsData data = get(server);
		if (data.cooldowns.runEnded(end.run().dungeonName(), end.run().participants(), end.cause(),
				System.currentTimeMillis(), minutes())) {
			data.setDirty();
		}
	}

	/** Ticks until the player may queue for the Dungeon again; 0 if they may. */
	public static long ticksLeft(MinecraftServer server, Dungeon dungeon, ServerPlayer player) {
		return get(server).cooldowns.ticksLeft(dungeon.name(), player.getUUID(), System.currentTimeMillis(), minutes());
	}

	private static int minutes() {
		return DungeonsServer.get().config().cooldownMinutes();
	}
}
