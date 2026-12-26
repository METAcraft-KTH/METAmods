package se.metacraft.winter_dungeons.mc.loot;

import com.mojang.math.Transformation;
import se.metacraft.winter_dungeons.core.dungeon.ValleyLayout;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.loot.CopperChests;
import se.metacraft.winter_dungeons.core.loot.LootTurns;
import se.metacraft.winter_dungeons.core.loot.MythicLoot;
import se.metacraft.winter_dungeons.core.run.EndCause;
import se.metacraft.winter_dungeons.core.run.ParticipantState;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunEnd;
import se.metacraft.winter_dungeons.core.run.RunMobTag;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.core.score.RunScore;
import se.metacraft.winter_dungeons.core.sound.SoundCue;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.core.util.Clock;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.item.DungeonItems;
import se.metacraft.winter_dungeons.mc.mixin.DisplayAccessor;
import se.metacraft.winter_dungeons.mc.mixin.ItemDisplayAccessor;
import se.metacraft.winter_dungeons.mc.mixin.TextDisplayAccessor;
import se.metacraft.winter_dungeons.mc.run.Participants;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.RunEntities;
import se.metacraft.winter_dungeons.mc.run.RunJournalData;
import se.metacraft.winter_dungeons.mc.run.RunScores;
import se.metacraft.winter_dungeons.mc.run.Spectating;
import se.metacraft.winter_dungeons.mc.run.StoryTeller;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import se.metacraft.winter_dungeons.mc.util.Look;
import se.metacraft.winter_dungeons.mc.util.Messages;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The loot ceremony after Krampus' death in the Snowy Valley's arena (SPEC.md section 21; user, 2026-12-13; turns in
 * {@link LootTurns}): the party isn't sent out yet. One Participant at a time stands before five chests and opens two,
 * the others watch from above through one camera, as spectators. What is in each chest comes from the loot table
 * {@link #TABLE}. Afterwards the Run ends as a Victory.
 *
 * <p>The chests are real ones, so that their lids move, but empty: what comes out of them are displays, and the item
 * goes straight to whoever chose it. They go through the Run journal, so they are gone when the Run ends however it
 * ends.
 */
public final class LootCeremony {
	/** Rolled once for each chest without a custom item or skin; the chest holds the first item it gives. */
	static final ResourceKey<LootTable> TABLE = ResourceKey.create(Registries.LOOT_TABLE,
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "loot_ceremony"));

	private static final boolean SKINS = FabricLoader.getInstance().isModLoaded(SkinTokens.MOD);

	private static final Map<UUID, LootCeremony> ACTIVE = new HashMap<>();
	/** Ticks between somebody being put at the camera and looking through it, so their client knows it. */
	private static final int CAMERA_DELAY = 4;
	/** The camera sways a little, this far and this slowly. */
	private static final double SWAY = 0.35;
	private static final double SWAY_TICKS = 240;
	/** How far whoever chooses may go from their place. */
	private static final double LEASH = 5;
	/** How the item comes out: from inside the chest to above it, while it turns. */
	private static final double ITEM_FROM = 0.4;
	private static final double ITEM_TO = 1.35;
	private static final int RISE_TICKS = 15;
	private static final float TURN_DEGREES = 4;
	private static final float ITEM_SIZE = 0.6f;
	private static final double NAME_ABOVE = 0.42;
	private static final float NAME_SIZE = 0.5f;
	private static final int CHOSEN_GLOW = 0xFFD54A;
	/** A custom item someone got glows in this colour, rises higher and is bigger (user, 2026-12-16). */
	private static final int MYTHIC_GLOW = 0xD14BFF;
	private static final float MYTHIC_SIZE = 0.85f;
	private static final double MYTHIC_HIGHER = 0.45;
	/** How long the light column over a custom item stands. */
	private static final int MYTHIC_TICKS = Clock.ticks(4);
	/** The lid's block event, as vanilla's chests send it: how many look into it. */
	private static final int LID_EVENT = 1;

	/** What came out of a chest. */
	private record Shown(Display.ItemDisplay item, Display.TextDisplay name, Vec3 above, int since, double higher) {
	}

	private final Run run;
	private final LootTurns turns;
	private final Random random = new Random();
	private int age;
	private Display.BlockDisplay camera;
	/** Who looks through the camera, and since when. */
	private final Map<UUID, Integer> watching = new HashMap<>();
	/** What is in this turn's chests, from the left. */
	private final List<ItemStack> contents = new ArrayList<>();
	private final List<Shown> shown = new ArrayList<>();
	/** This turn's copper chests: better odds, earned with presents (user, 2026-12-16). */
	private Set<Integer> copper = Set.of();
	/** Chests a custom item came out of, and since when: a light column stands over them. */
	private final Map<Integer, Integer> mythic = new HashMap<>();
	private boolean chestsStand;
	/** When the jumping lids fall shut again; -1 if they are shut. */
	private int lidShutsAt = -1;
	/** What didn't fit into somebody's inventory: it waits for them at the Exit Point. */
	private final Map<UUID, List<ItemStack>> leftOver = new HashMap<>();

	/** The party's rank, shown before the first turn (user, 2026-12-13). */
	private final Optional<RunScore> score;

	private LootCeremony(Run run, Optional<RunScore> score) {
		this.run = run;
		this.score = score;
		List<UUID> order = new ArrayList<>(run.participants());
		Collections.shuffle(order, random);
		this.turns = new LootTurns(order, random);
	}

	/** Nobody opens, or looks into, the ceremony's chests; right-clicking one chooses it. Register early. */
	public static void init() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(player instanceof ServerPlayer clicker)) {
				return InteractionResult.PASS;
			}
			for (LootCeremony ceremony : ACTIVE.values()) {
				int chest = ceremony.chestAt(level, hit.getBlockPos());
				if (chest >= 0) {
					return hand == InteractionHand.MAIN_HAND && ceremony.choose(clicker, chest)
							? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
				}
			}
			return InteractionResult.PASS;
		});
	}

	/**
	 * The Run's Boss is dead. Returns whether the Run stays open for a ceremony: it was fought in the valley's arena and
	 * somebody is there.
	 */
	public static boolean start(MinecraftServer server, Run run) {
		if (ACTIVE.containsKey(run.id())) {
			return true;
		}
		RunRooms rooms = DungeonsServer.get().runRooms().get(run.id());
		Optional<BlockBox> arena = Optional.ofNullable(rooms).flatMap(RunRooms::maze)
				.map(maze -> maze.plan().settings().arenaBox())
				.filter(box -> ValleyLayout.LOOT_CHESTS.stream().allMatch(at -> box.contains(at.dimension(), at.x(),
						at.y(), at.z())));
		List<ServerPlayer> online = Participants.online(server, run);
		if (arena.isEmpty() || online.isEmpty()) {
			return false;
		}
		long took = DungeonsServer.get().runs().startLooting(run, server.getTickCount());
		Optional<RunScore> score = RunScores.finish(server, run, new RunEnd(run, EndCause.VICTORY, took));
		ACTIVE.put(run.id(), new LootCeremony(run, score));
		banishMobs(server, run, arena.get());
		Look look = Look.of(run.dungeonName());
		for (ServerPlayer player : online) {
			Messages.victoryTitle(player, look, run.difficulty(), took);
			Sounds.play(player, SoundMoment.VICTORY);
			score.ifPresent(s -> RunScores.announce(player, look, s));
		}
		StoryTeller.santa(server, run, "Krampus is beaten! He left five chests behind - each of you may open two, and keep what's inside.");
		if (CopperChests.chance(presents(score)) > 0) {
			StoryTeller.santa(server, run, "And thank you for the presents! Some of the chests may be made of copper - those hold better things.");
		}
		DungeonsMod.LOGGER.info("Run {} of {}: the Boss is dead - loot ceremony for {} Participant(s)", run.id(),
				run.dungeonName(), online.size());
		return true;
	}

	/** Whatever Krampus still had with him mustn't disturb the ceremony. */
	private static void banishMobs(MinecraftServer server, Run run, BlockBox arena) {
		ServerLevel level = RunController.level(server, arena.dimension());
		AABB box = new AABB(arena.minX(), arena.minY(), arena.minZ(), arena.maxX() + 1, arena.maxY() + 1, arena.maxZ() + 1);
		for (Mob mob : level.getEntitiesOfClass(Mob.class, box, mob -> !mob.isDeadOrDying()
				&& RunMobTag.runOf(mob.entityTags()).filter(run.id()::equals).isPresent())) {
			level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY() + 0.6, mob.getZ(), 15, 0.3, 0.5, 0.3, 0.05);
			mob.discard();
		}
	}

	/** Whether this Run's loot ceremony is going on. */
	public static boolean isOn(UUID run) {
		return ACTIVE.containsKey(run);
	}

	/** Whether the player's Run is having its loot ceremony. */
	public static boolean isIn(ServerPlayer player) {
		return ACTIVE.values().stream().anyMatch(ceremony -> ceremony.run.isParticipant(player.getUUID()));
	}

	/** Whether the player watches the ceremony through its camera, which they can't leave. */
	public static boolean isWatching(ServerPlayer player) {
		return ACTIVE.values().stream().anyMatch(ceremony -> ceremony.watching.containsKey(player.getUUID()));
	}

	/** After the Participants went out. The chests (Run journal) and displays (Run entities) go with the Run. */
	public static void runEnded(MinecraftServer server, Run run) {
		LootCeremony ceremony = ACTIVE.remove(run.id());
		if (ceremony != null) {
			ceremony.clearShown();
			ceremony.handOutLeftOver(server);
		}
	}

	/** Call once per server tick. */
	public static void tick(MinecraftServer server) {
		for (LootCeremony ceremony : List.copyOf(ACTIVE.values())) {
			ServerLevel level = RunController.level(server, ValleyLayout.DIMENSION);
			if (level != null) {
				ceremony.tick(server, level);
			}
		}
	}

	private void tick(MinecraftServer server, ServerLevel level) {
		age++;
		List<ServerPlayer> online = Participants.online(server, run);
		Set<UUID> ids = online.stream().map(ServerPlayer::getUUID).collect(Collectors.toCollection(HashSet::new));
		watching.keySet().retainAll(ids);
		Optional<LootTurns.Event> event = turns.tick(ids);
		if (event.filter(LootTurns.Event.FINISHED::equals).isPresent()) {
			DungeonsServer.get().runs().end(run.id(), EndCause.VICTORY, server.getTickCount())
					.ifPresent(end -> RunController.finish(server, end));
			return;
		}
		event.ifPresent(e -> happened(server, level, e));
		if (turns.chooser().isPresent()) {
			moveCamera(level);
			online.forEach(player -> seat(server, player));
		}
		if (turns.stage() == LootTurns.Stage.CHOOSING) {
			turns.chosen().forEach(chest -> mark(level, chest));
		}
		if (turns.stage() == LootTurns.Stage.BUILDING_UP) {
			buildUp(level);
		}
		shown.forEach(this::move);
		mythic.forEach((chest, since) -> {
			if (age - since < MYTHIC_TICKS) {
				mythicColumn(level, chest, age - since);
			}
		});
	}

	private void happened(MinecraftServer server, ServerLevel level, LootTurns.Event event) {
		switch (event) {
			case TURN_STARTED -> turnStarted(server, level);
			case TIMED_OUT -> chooser(server).ifPresent(player ->
					player.sendSystemMessage(Look.of(run.dungeonName()).message("You took too long - the rest is chosen for you")));
			case OPENED -> opened(server, level);
			case OTHERS_OPENED -> {
				for (int chest = 0; chest < LootTurns.CHESTS; chest++) {
					if (!turns.chosen().contains(chest)) {
						open(level, chest, false);
					}
				}
				Vec3 middle = middle(LootTurns.CHESTS / 2);
				Sounds.playAt(level, middle.x, middle.y, middle.z, run, SoundMoment.LOOT_OTHERS);
			}
			case TURN_OVER -> {
				clearShown();
				mythic.clear();
				lidShutsAt = -1;
				for (int chest = 0; chest < LootTurns.CHESTS; chest++) {
					lid(level, chest, false);
				}
				sound(level, middle(LootTurns.CHESTS / 2), SoundEvents.CHEST_CLOSE, 0.7f, 1f);
				if (!copper.isEmpty()) {
					sound(level, middle(LootTurns.CHESTS / 2), SoundEvents.COPPER_CHEST_CLOSE, 0.7f, 1f);
				}
			}
			case FINISHED -> {
			}
		}
	}

	// ---- one turn ----

	private void turnStarted(MinecraftServer server, ServerLevel level) {
		ServerPlayer player = chooser(server).orElseThrow();
		copper = CopperChests.choose(presents(score), LootTurns.CHESTS, random);
		placeChests(server, level);
		contents.clear();
		mythic.clear();
		for (int chest = 0; chest < LootTurns.CHESTS; chest++) {
			Vec3 at = middle(chest);
			boolean better = copper.contains(chest);
			contents.add(rollMythic(better).or(() -> rollSkin(better)).orElseGet(() -> roll(server, level, player, at)));
		}
		watching.remove(player.getUUID());
		putDown(server, player);
		Vec3 middle = middle(LootTurns.CHESTS / 2);
		Sounds.playAt(level, middle.x, middle.y, middle.z, run, SoundMoment.LOOT_TURN);
		DungeonsMod.LOGGER.info("Run {} of {}: {} chooses between {} (copper chests: {})", run.id(), run.dungeonName(),
				player.getName().getString(), contents, copper.stream().map(chest -> chest + 1).toList());
	}

	/** Presents the party turned in: they earn copper chests. 0 without a score. */
	private static int presents(Optional<RunScore> score) {
		return score.map(RunScore::presents).orElse(0);
	}

	/** Every turn the chests are put down anew: some may be copper ones now, or not any more. */
	private void placeChests(MinecraftServer server, ServerLevel level) {
		for (int i = 0; i < LootTurns.CHESTS; i++) {
			boolean isCopper = copper.contains(i);
			Block block = isCopper ? Blocks.COPPER_CHEST.weathering().unaffected() : Blocks.CHEST;
			BlockState chest = block.defaultBlockState()
					.setValue(ChestBlock.FACING, Direction.SOUTH);
			boolean changed = RunJournalData.get(server).set(level, pos(i), chest, run.id());
			Vec3 at = middle(i);
			if (!chestsStand) {
				particles(level, ParticleTypes.POOF, at, 20, 0.4, 0.03);
				particles(level, ParticleTypes.END_ROD, at, 12, 0.5, 0.05);
			}
			if (isCopper) {
				// A copper chest shows itself: sparks and a chime, also when it was copper already.
				particles(level, ParticleTypes.ELECTRIC_SPARK, at.add(0, 0.3, 0), 25, 0.45, 0.15);
				particles(level, ParticleTypes.WAX_ON, at.add(0, 0.3, 0), 10, 0.4, 0.05);
				sound(level, at, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, changed ? 1.2f : 1.5f);
			}
		}
		chestsStand = true;
	}

	/** The custom item one chest holds, only for the best ranks; empty if it holds something of a lower tier. */
	private Optional<ItemStack> rollMythic(boolean lucky) {
		return score.flatMap(s -> MythicLoot.roll(s.rank(), lucky, random)).map(DungeonItems::stack);
	}

	/** The Skin Token one chest holds by the party's rank; empty if it holds normal loot (always without METAcraft Skins). */
	private Optional<ItemStack> rollSkin(boolean lucky) {
		return SKINS ? score.flatMap(s -> SkinTokens.roll(s.rank(), lucky, random)) : Optional.empty();
	}

	/** What one chest without a skin holds: the first item the loot table gives; nothing if the table is missing or gives nothing. */
	private static ItemStack roll(MinecraftServer server, ServerLevel level, ServerPlayer player, Vec3 at) {
		LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, at)
				.withOptionalParameter(LootContextParams.THIS_ENTITY, player).withLuck(player.getLuck())
				.create(LootContextParamSets.CHEST);
		List<ItemStack> items = server.reloadableRegistries().getLootTable(TABLE).getRandomItems(params);
		return items.stream().filter(item -> !item.isEmpty()).findFirst().orElseGet(() -> {
			DungeonsMod.LOGGER.warn("The loot table {} is missing or gave nothing: a chest of the loot ceremony is empty",
					TABLE.identifier());
			return ItemStack.EMPTY;
		});
	}

	private boolean choose(ServerPlayer player, int chest) {
		if (!turns.choose(player.getUUID(), chest)) {
			return false;
		}
		Vec3 at = middle(chest);
		sound(player.level(), at, SoundEvents.CHEST_LOCKED, 0.8f, 1.4f);
		particles(player.level(), ParticleTypes.HAPPY_VILLAGER, at.add(0, 0.5, 0), 12, 0.4, 0);
		return true;
	}

	/** A chest that is already chosen, while its player chooses the next one: a spark circles it. */
	private void mark(ServerLevel level, int chest) {
		Vec3 at = middle(chest);
		double angle = age * 0.3;
		level.sendParticles(ParticleTypes.END_ROD, at.x + Math.cos(angle) * 0.8, at.y + 0.1, at.z + Math.sin(angle) * 0.8,
				1, 0, 0, 0, 0);
	}

	/** The chosen lids jump ever faster, each time with a higher note, and sparks gather round them. */
	private void buildUp(ServerLevel level) {
		int tick = turns.ticks();
		double progress = (double) tick / LootTurns.BUILD_UP;
		if (tick == lidShutsAt) {
			turns.chosen().forEach(chest -> lid(level, chest, false));
			lidShutsAt = -1;
		}
		if (LootTurns.rattles(tick)) {
			lidShutsAt = tick + LootTurns.rattleTicks(tick);
			for (int chest : turns.chosen()) {
				Vec3 at = middle(chest);
				lid(level, chest, true);
				sound(level, at, SoundEvents.CHEST_LOCKED, 0.6f, (float) (0.7 + 0.6 * progress));
				particles(level, ParticleTypes.CRIT, at.add(0, 0.45, 0), (int) (4 + 12 * progress), 0.3, 0.2);
			}
			Vec3 between = betweenChosen();
			Sounds.playAt(level, between.x, between.y, between.z, run,
					new SoundCue(SoundMoment.LOOT_BUILD_UP, Math.pow(2, 1.5 * progress)));
		}
		turns.chosen().forEach(chest -> sparks(level, middle(chest), tick, progress));
		for (int chest : turns.chosen()) {
			if (copper.contains(chest)) {
				// A copper chest charges up: ever more crackling sparks.
				particles(level, ParticleTypes.ELECTRIC_SPARK, middle(chest).add(0, 0.4, 0), (int) (1 + 6 * progress), 0.4, 0.1);
			}
		}
	}

	/** Two sparks circle a chest, closer and higher as it gets ready. */
	private static void sparks(ServerLevel level, Vec3 at, int tick, double progress) {
		double angle = tick * 0.45;
		double radius = 1.1 - 0.6 * progress;
		for (int i = 0; i < 2; i++) {
			double a = angle + i * Math.PI;
			level.sendParticles(ParticleTypes.END_ROD, at.x + Math.cos(a) * radius, at.y - 0.3 + 1.2 * progress,
					at.z + Math.sin(a) * radius, 1, 0, 0, 0, 0);
		}
	}

	private void opened(MinecraftServer server, ServerLevel level) {
		lidShutsAt = -1;
		for (int chest : turns.chosen()) {
			open(level, chest, true);
			Vec3 at = middle(chest);
			particles(level, ParticleTypes.FIREWORK, at.add(0, 0.5, 0), 40, 0.15, 0.12);
			particles(level, ParticleTypes.TOTEM_OF_UNDYING, at.add(0, 0.5, 0), 25, 0.2, 0.3);
		}
		Vec3 between = betweenChosen();
		Sounds.playAt(level, between.x, between.y, between.z, run, SoundMoment.LOOT_OPENED);
		sound(level, between, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1f, 1f);
		ServerPlayer player = chooser(server).orElseThrow(); // the turns don't open them for somebody offline
		Look look = Look.of(run.dungeonName());
		Component got = look.prefix().append(look.value(player.getName().getString())).append(look.label(" got "))
				.append(rewards(look));
		List<ServerPlayer> everybody = Participants.online(server, run);
		everybody.forEach(p -> p.sendSystemMessage(got));
		for (int chest : turns.chosen()) {
			if (copper.contains(chest)) {
				copperOpens(level, chest);
			}
			ItemStack item = contents.get(chest);
			if (DungeonItems.isOurs(item)) {
				mythicFound(level, chest, player, item, everybody);
			}
		}
		List<ItemStack> items = turns.chosen().stream().map(contents::get).toList();
		DungeonsMod.LOGGER.info("Run {} of {}: {} got {}", run.id(), run.dungeonName(), player.getName().getString(), items);
		items.forEach(item -> give(player, item.copy(), look));
	}

	/** A chosen copper chest opens with a (harmless) bolt of lightning and a shower of sparks (user, 2026-12-16). */
	private void copperOpens(ServerLevel level, int chest) {
		Vec3 at = middle(chest);
		LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
		if (bolt != null) {
			bolt.snapTo(at.x, at.y + 0.5, at.z);
			bolt.setVisualOnly(true); // no fire, no damage, the chest stays as it is
			level.addFreshEntity(bolt);
		}
		particles(level, ParticleTypes.ELECTRIC_SPARK, at.add(0, 0.6, 0), 80, 0.5, 0.6);
		particles(level, ParticleTypes.WAX_ON, at.add(0, 0.8, 0), 40, 0.6, 0.2);
		particles(level, ParticleTypes.SCRAPE, at.add(0, 0.8, 0), 30, 0.6, 0.2);
		sound(level, at, SoundEvents.COPPER_CHEST_OPEN, 1f, 0.8f);
	}

	/**
	 * Somebody got a custom item (user, 2026-12-16): everybody gets a title, the item glows purple and floats higher and
	 * bigger, and a column of light stands over its chest for a while ({@link #mythicColumn}).
	 */
	private void mythicFound(ServerLevel level, int chest, ServerPlayer finder, ItemStack item, List<ServerPlayer> everybody) {
		mythic.put(chest, age);
		Vec3 at = middle(chest);
		particles(level, ParticleTypes.TOTEM_OF_UNDYING, at.add(0, 1, 0), 80, 0.4, 0.6);
		particles(level, ParticleTypes.PORTAL, at.add(0, 0.6, 0), 60, 0.6, 0.4);
		particles(level, ParticleTypes.REVERSE_PORTAL, at.add(0, 0.5, 0), 80, 0.5, 0.1);
		sound(level, at, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1f, 1f);
		sound(level, at, SoundEvents.BEACON_ACTIVATE, 1f, 1.3f);
		sound(level, at, SoundEvents.TOTEM_USE, 0.6f, 1.2f);
		String name = finder.getName().getString();
		everybody.forEach(p -> Messages.mythicTitle(p, name, name(item)));
	}

	/** A rising column of light and a ring that slowly widens, over a chest a custom item came out of. */
	private void mythicColumn(ServerLevel level, int chest, int since) {
		Vec3 at = middle(chest);
		for (int i = 0; i < 3; i++) {
			double y = at.y + 0.5 + ((since * 0.25 + i * 1.3) % 4);
			level.sendParticles(ParticleTypes.END_ROD, at.x, y, at.z, 1, 0.05, 0.05, 0.05, 0);
		}
		double radius = 0.6 + 0.4 * Math.sin(since * 0.15);
		for (int i = 0; i < 3; i++) {
			double a = since * 0.35 + i * 2 * Math.PI / 3;
			level.sendParticles(ParticleTypes.WITCH, at.x + Math.cos(a) * radius, at.y + 0.2, at.z + Math.sin(a) * radius,
					1, 0, 0, 0, 0);
		}
		if (since % 10 == 0) {
			level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, at.x, at.y + 1.6, at.z, 6, 0.3, 0.3, 0.3, 0.15);
		}
	}

	/** The names of what is in the chosen chests: {@code Golden Apple ×3 and Diamond}. */
	private MutableComponent rewards(Look look) {
		MutableComponent names = Component.empty();
		for (int chest : turns.chosen()) {
			if (!names.getSiblings().isEmpty()) {
				names.append(look.label(" and "));
			}
			names.append(name(contents.get(chest)));
		}
		return names;
	}

	private Vec3 betweenChosen() {
		Vec3 sum = turns.chosen().stream().map(LootCeremony::middle).reduce(Vec3.ZERO, Vec3::add);
		return sum.scale(1.0 / turns.chosen().size());
	}

	private void give(ServerPlayer player, ItemStack item, Look look) {
		if (item.isEmpty()) {
			return;
		}
		player.getInventory().add(item); // takes off the stack what fits
		if (!item.isEmpty()) {
			leftOver.computeIfAbsent(player.getUUID(), id -> new ArrayList<>()).add(item);
			player.sendSystemMessage(look.message("Your inventory is full - it will lie at the exit for you"));
		}
	}

	private void handOutLeftOver(MinecraftServer server) {
		ServerLevel level = RunController.level(server, run.exit().dimension());
		leftOver.forEach((owner, items) -> items.forEach(stack -> {
			if (level == null) {
				DungeonsMod.LOGGER.error("Can't put down {} for {}: {} doesn't exist", stack, owner, run.exit().dimension());
				return;
			}
			ItemEntity item = new ItemEntity(level, run.exit().x(), run.exit().y() + 0.25, run.exit().z(), stack, 0, 0, 0);
			item.setTarget(owner); // nobody else can pick it up
			item.setUnlimitedLifetime();
			level.addFreshEntity(item);
		}));
	}

	// ---- the players ----

	private Optional<ServerPlayer> chooser(MinecraftServer server) {
		return turns.chooser().flatMap(id -> Participants.player(server, id));
	}

	/** Keeps everybody where they belong: whose turn it is before the chests, all others at the camera. */
	private void seat(MinecraftServer server, ServerPlayer player) {
		ParticipantState saved = player.getAttached(RunController.PARTICIPANT);
		if (saved != null && saved.fallen()) {
			Spectating.revive(player, saved); // everybody gets a turn
		}
		if (turns.chooser().filter(player.getUUID()::equals).isPresent()) {
			if (watching.remove(player.getUUID()) != null || player.isSpectator() || strayed(player)) {
				putDown(server, player);
			}
			return;
		}
		Integer since = watching.get(player.getUUID());
		if (since == null || player.level() != camera.level()) {
			watching.put(player.getUUID(), age);
			RunController.teleport(server, player, cameraAt());
			player.setGameMode(GameType.SPECTATOR);
			return;
		}
		if (!player.isSpectator()) {
			player.setGameMode(GameType.SPECTATOR);
		}
		if (age - since >= CAMERA_DELAY && player.connection.hasClientLoaded() && player.getCamera() != camera) {
			player.setCamera(camera);
		}
	}

	private static boolean strayed(ServerPlayer player) {
		Point place = ValleyLayout.LOOT_CHOOSER;
		return !RunController.dimensionOf(player).equals(place.dimension()) || player.getY() < place.y() - 0.9
				|| Math.hypot(player.getX() - place.x(), player.getZ() - place.z()) > LEASH;
	}

	private static void putDown(MinecraftServer server, ServerPlayer player) {
		if (player.getCamera() != player) {
			player.setCamera(player);
		}
		RunController.teleport(server, player, ValleyLayout.LOOT_CHOOSER);
		player.setGameMode(GameType.ADVENTURE);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
	}

	/** The action bar during the ceremony; empty if the Run has none. */
	public static Optional<Component> overlay(Run run, ServerPlayer player, Look look) {
		LootCeremony ceremony = ACTIVE.get(run.id());
		return ceremony == null ? Optional.empty() : Optional.of(ceremony.overlay(player, look));
	}

	private Component overlay(ServerPlayer player, Look look) {
		if (turns.chooser().isEmpty()) {
			return score.<Component>map(s -> RunScores.summary(look, s)).orElseGet(Component::empty);
		}
		boolean mine = turns.chooser().get().equals(player.getUUID());
		String who = chooser(player.level().getServer()).map(p -> p.getName().getString()).orElse("...");
		return switch (turns.stage()) {
			case CHOOSING -> (mine ? choosing(look) : look.value(who).append(look.label(" is choosing their rewards")))
					.append(look.label(" · ")).append(look.value(Clock.format(turns.choiceLeft())));
			case BUILDING_UP -> mine ? look.label("Opening your chests...") : look.value(who).append(look.label("'s chests are opening..."));
			case OPEN, ALL_OPEN -> (mine ? look.label("Your rewards: ") : look.value(who).append(look.label(" got ")))
					.append(rewards(look));
			default -> Component.empty();
		};
	}

	private MutableComponent choosing(Look look) {
		int left = LootTurns.CHOICES - turns.chosen().size();
		return left == LootTurns.CHOICES
				? look.value("Choose " + left + " chests: ").append(look.label("right-click the ones you want to keep"))
				: look.value("Choose " + left + " more: ").append(look.label("right-click another chest"));
	}

	// ---- the camera ----

	private Point cameraAt() {
		Point at = ValleyLayout.LOOT_CAMERA;
		double angle = 2 * Math.PI * age / SWAY_TICKS;
		double aside = Math.sin(angle) * SWAY;
		// It keeps looking at the middle chest, 5 blocks away.
		float yaw = at.yaw() - (float) Math.toDegrees(Math.atan2(aside, 5));
		return new Point(at.dimension(), at.x() + aside, at.y() + Math.sin(2 * angle) * SWAY / 4, at.z(), yaw, at.pitch());
	}

	private void moveCamera(ServerLevel level) {
		Point at = cameraAt();
		if (camera == null || camera.isRemoved()) {
			camera = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level);
			((DisplayAccessor) camera).dungeons$setPosRotInterpolationDuration(2);
			camera.snapTo(at.x(), at.y(), at.z(), at.yaw(), at.pitch());
			RunEntities.add(level, camera, run.id());
			return;
		}
		camera.setPos(at.x(), at.y(), at.z());
		camera.setYRot(at.yaw());
		camera.setXRot(at.pitch());
	}

	// ---- the chests ----

	private static BlockPos pos(int chest) {
		BlockLocation at = ValleyLayout.LOOT_CHESTS.get(chest);
		return new BlockPos(at.x(), at.y(), at.z());
	}

	private static Vec3 middle(int chest) {
		return Vec3.atCenterOf(pos(chest));
	}

	/** Which of the ceremony's chests this block is, or -1. */
	private int chestAt(Level level, BlockPos at) {
		if (!chestsStand || !RunController.dimensionOf(level).equals(ValleyLayout.DIMENSION)) {
			return -1;
		}
		for (int chest = 0; chest < LootTurns.CHESTS; chest++) {
			if (pos(chest).equals(at)) {
				return chest;
			}
		}
		return -1;
	}

	/** The block event only reaches the block it names: a chest or a copper chest. */
	private static void lid(ServerLevel level, int chest, boolean open) {
		BlockPos pos = pos(chest);
		level.blockEvent(pos, level.getBlockState(pos).getBlock(), LID_EVENT, open ? 1 : 0);
	}

	/** The lid opens and the item comes out with its name. */
	private void open(ServerLevel level, int chest, boolean chosen) {
		lid(level, chest, true);
		Vec3 at = middle(chest);
		boolean isCopper = copper.contains(chest);
		sound(level, at, isCopper ? SoundEvents.COPPER_CHEST_OPEN : SoundEvents.CHEST_OPEN, 0.8f, chosen ? 1f : 0.9f);
		if (!chosen) {
			particles(level, isCopper ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.CRIT, at.add(0, 0.5, 0), 10, 0.2, 0.1);
		}
		ItemStack stack = contents.get(chest);
		boolean isMythic = chosen && DungeonItems.isOurs(stack);
		Vec3 floor = at.add(0, -0.5, 0);

		Display.ItemDisplay item = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
		Optional<ItemStack> skin = SKINS ? SkinTokens.shown(stack) : Optional.empty();
		((ItemDisplayAccessor) item).dungeons$setItemStack(skin.orElseGet(stack::copy));
		if (skin.isPresent() || DungeonItems.isOurs(stack)) {
			// Where these models are centred and not larger than other items.
			((ItemDisplayAccessor) item).dungeons$setItemTransform(ItemDisplayContext.FIXED);
		}
		DisplayAccessor itemLook = (DisplayAccessor) item;
		itemLook.dungeons$setTransformation(scaled(isMythic ? MYTHIC_SIZE : ITEM_SIZE));
		itemLook.dungeons$setPosRotInterpolationDuration(2);
		itemLook.dungeons$setBrightnessOverride(Brightness.FULL_BRIGHT);
		if (chosen) {
			itemLook.dungeons$setGlowColorOverride(isMythic ? MYTHIC_GLOW : CHOSEN_GLOW);
			item.setGlowingTag(true);
		}
		item.snapTo(floor.x, floor.y + ITEM_FROM, floor.z, 0f, 0f);
		RunEntities.add(level, item, run.id());

		Display.TextDisplay name = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, level);
		((TextDisplayAccessor) name).dungeons$setText((SKINS ? SkinTokens.name(stack) : Optional.<Component>empty()).orElseGet(() -> name(stack)));
		DisplayAccessor nameLook = (DisplayAccessor) name;
		nameLook.dungeons$setTransformation(scaled(NAME_SIZE));
		nameLook.dungeons$setBillboardConstraints(Display.BillboardConstraints.CENTER);
		nameLook.dungeons$setPosRotInterpolationDuration(2);
		nameLook.dungeons$setBrightnessOverride(Brightness.FULL_BRIGHT);
		name.snapTo(floor.x, floor.y + ITEM_FROM + NAME_ABOVE, floor.z, 0f, 0f);
		RunEntities.add(level, name, run.id());

		shown.add(new Shown(item, name, floor, age, isMythic ? MYTHIC_HIGHER : 0));
	}

	private static Transformation scaled(float size) {
		return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size, size, size), new Quaternionf());
	}

	/** It rises out of the chest, turning, and then floats over it. */
	private void move(Shown what) {
		int since = age - what.since();
		double rise = Math.clamp((double) since / RISE_TICKS, 0, 1);
		double eased = 1 - (1 - rise) * (1 - rise);
		double y = what.above().y + ITEM_FROM + (ITEM_TO + what.higher() - ITEM_FROM) * eased;
		what.item().setPos(what.above().x, y, what.above().z);
		what.item().setYRot(since * TURN_DEGREES % 360);
		what.name().setPos(what.above().x, y + NAME_ABOVE, what.above().z);
	}

	private void clearShown() {
		shown.forEach(what -> {
			what.item().discard();
			what.name().discard();
		});
		shown.clear();
	}

	/** {@code Golden Apple ×3} in the item's own colour; {@code Nothing} for an empty chest. */
	private static MutableComponent name(ItemStack stack) {
		if (stack.isEmpty()) {
			return Component.literal("Nothing").withStyle(ChatFormatting.GRAY);
		}
		Optional<Component> skin = SKINS ? SkinTokens.name(stack) : Optional.empty();
		if (skin.isPresent()) {
			return Component.empty().append(skin.get()).append(Component.literal(" Skin Token").withStyle(ChatFormatting.WHITE));
		}
		MutableComponent name = Component.empty().append(stack.getStyledHoverName());
		return stack.getCount() == 1 ? name
				: name.append(Component.literal(" ×" + stack.getCount()).withStyle(ChatFormatting.WHITE));
	}

	private static void particles(ServerLevel level, ParticleOptions what, Vec3 at, int count, double spread, double speed) {
		level.sendParticles(what, at.x, at.y, at.z, count, spread, spread, spread, speed);
	}

	private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
		level.playSound((Player) null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, volume, pitch);
	}
}
