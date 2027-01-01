package se.metacraft.winter_dungeons.mc.jigsaw;

import com.mojang.math.Transformation;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import se.metacraft.winter_dungeons.core.bridge.BridgeSettings;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawBoard;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawDistances;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawPictures;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawPlace;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawRun;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawSolver;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.score.RunScore;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.core.util.Throttle;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.castle.CastleGuards;
import se.metacraft.winter_dungeons.mc.mixin.DisplayAccessor;
import se.metacraft.winter_dungeons.mc.mixin.InteractionAccessor;
import se.metacraft.winter_dungeons.mc.mixin.ItemDisplayAccessor;
import se.metacraft.winter_dungeons.mc.mixin.TextDisplayAccessor;
import se.metacraft.winter_dungeons.mc.room.RoomController;
import se.metacraft.winter_dungeons.mc.run.Participants;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.RunEntities;
import se.metacraft.winter_dungeons.mc.run.RunScores;
import se.metacraft.winter_dungeons.mc.run.StoryTeller;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import se.metacraft.winter_dungeons.mc.util.Look;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Brightness;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * Room 2's phase 2 in one Run (SPEC.md section 16; rules in {@link JigsawRun}), and the castle's puzzles in the Snowy
 * Valley (user, 2026-12-11; see {@link CastleGuards}). Each tile is an item display showing its model from the resource
 * pack. Invisible interaction entities let vanilla clients click the boards, also with empty hands and without a wall;
 * which tile is meant is decided by where the player looks. At most one set per Run.
 */
public final class Jigsaws {
	private static final String PICTURES = "/jigsaws.json";
	/** The user's jigsaw-shaped pieces, written by {@code tools/jigsaw/pieces.py}. */
	private static final String PIECES = "/jigsaw_pieces.json";
	private static final Map<UUID, Jigsaws> ACTIVE = new HashMap<>();
	/** Ticks between the sparkles that show where an unsolved castle puzzle is. */
	private static final int BEACON_TICKS = 30;
	/**
	 * From the eyes. Vanilla clients send right clicks with empty hands within 4.5 blocks, or 3 where there is no wall
	 * behind the tiles.
	 */
	private static final double REACH = 6;
	/** How far inside the wall the interaction entities begin: in front of it they would shorten the reach. */
	private static final double BEHIND_WALL = 0.05;
	private static final int KEEP_TICKS = 20;
	private static final int TOLD_TICKS = 20;
	private static final int SWAP_TICKS = 4;
	/** Leaves a seam between tiles. */
	private static final float TILE_SCALE = 0.97f;
	/** How much nearer each jigsaw-shaped piece is than the one before: a tab over another piece doesn't flicker. */
	private static final float STAGGER = 0.002f;
	private static final float VIEW_RANGE = 2f;
	/** How far the result floats in front of the tiles, clear of the staggered pieces. */
	private static final double RESULT_OUT = 0.15;
	/** The height of a text display's line, in blocks. */
	private static final float LINE_HEIGHT = 0.25f;
	private static final int NORMAL_TINT = 0xFFFFFF;
	private static final int LOCKED_TINT = 0x50505C;
	/** The outline of each Participant's selected tile. */
	private static final int[] OUTLINES = {0xFFD700, 0x55FFFF, 0xFF55FF, 0x55FF55, 0xFF5555, 0xFFFFFF};

	private static JigsawPictures pictures;
	/** The pictures with jigsaw-shaped pieces, by name. */
	private static List<String> pieces = List.of();

	/**
	 * How a set of boards looks and ends.
	 *
	 * @param models   the folder of the tiles' item models, e.g. {@code jigsaw}
	 * @param scale    of each tile: below 1 leaves a seam
	 * @param stagger  whether each tile sits a little in front of the one before, so overlapping tabs don't flicker
	 * @param beacons  whether sparkles rise from unsolved boards, so they are found from afar
	 * @param noun     in chat, e.g. {@code Jigsaw}
	 * @param finished once the Run's jigsaws are finished
	 */
	private record Style(String models, float scale, boolean stagger, boolean beacons, String noun,
			Consumer<MinecraftServer> finished) {
	}

	/** A board's entities; {@code null} where one couldn't be spawned yet. */
	private static final class View {
		/** By tile, not by cell. */
		private final Display.ItemDisplay[] tiles;
		/** By column. */
		private final Interaction[] columns;
		/** How well it was solved; {@code null} before. */
		private Display.TextDisplay result;

		private View(int size) {
			tiles = new Display.ItemDisplay[size * size];
			columns = new Interaction[size];
		}
	}

	private final Run run;
	private final JigsawRun rules;
	private final Style style;
	private final List<View> views = new ArrayList<>();
	private final Throttle<UUID> told = new Throttle<>(TOLD_TICKS);
	/** Who has just left-clicked: where they looked is known once their client's tick has arrived. */
	private final Set<UUID> punched = new HashSet<>();
	private boolean removed;
	/** The fewest swaps that solve each board from its start, for the Run's rank: worked out off the server thread. */
	private final List<CompletableFuture<Integer>> fewest = new ArrayList<>();

	/** One background thread for the solving; it never keeps the server from stopping. */
	private static final ExecutorService SOLVER = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "Dungeons jigsaw solver");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});

	private Jigsaws(Run run, JigsawRun rules, Style style) {
		this.run = run;
		this.rules = rules;
		this.style = style;
		rules.boards().forEach(board -> views.add(new View(board.size())));
		for (int board = 0; board < rules.boards().size(); board++) {
			JigsawBoard start = rules.start(board);
			fewest.add(CompletableFuture.supplyAsync(() -> JigsawSolver.fewestSwaps(start), SOLVER));
		}
	}

	/**
	 * The Run's jigsaws for its rank: how few swaps each needed, how many it took, and whether it is solved. Solving that
	 * isn't done yet isn't waited for, as that would stop the server: the lower bound counts instead.
	 */
	public static Optional<List<RunScore.Puzzle>> puzzles(UUID runId) {
		Jigsaws jigsaws = ACTIVE.get(runId);
		if (jigsaws == null) {
			return Optional.empty();
		}
		List<RunScore.Puzzle> puzzles = new ArrayList<>();
		List<JigsawRun.Board> boards = jigsaws.rules.boards();
		for (int board = 0; board < boards.size(); board++) {
			puzzles.add(jigsaws.puzzle(board));
		}
		return Optional.of(puzzles);
	}

	private RunScore.Puzzle puzzle(int board) {
		CompletableFuture<Integer> solving = fewest.get(board);
		boolean known = solving.isDone() && !solving.isCompletedExceptionally();
		int least = known ? solving.join() : rules.start(board).distance();
		if (!known) {
			DungeonsMod.LOGGER.warn("Run {}: the fewest swaps for jigsaw {} aren't known; taking its lower bound {}",
					run.id(), board, least);
		}
		return new RunScore.Puzzle(least, rules.swaps(board), rules.boards().get(board).isSolved());
	}

	/** Register after {@code Spectating.init()}. Reads the list of pictures. */
	public static void init() {
		pictures = loadPictures();
		pieces = loadPieces();
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (entity instanceof Interaction && hit != null) {
				click(player, hit.getLocation(), JigsawRun.Button.RIGHT);
			}
			return InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) ->
				click(player, hit.getLocation(), JigsawRun.Button.RIGHT) ? InteractionResult.FAIL : InteractionResult.PASS);
		UseItemCallback.EVENT.register((player, level, hand) -> {
			click(player, null, JigsawRun.Button.RIGHT);
			return InteractionResult.PASS;
		});
	}

	private static JigsawPictures loadPictures() {
		try (InputStream in = Jigsaws.class.getResourceAsStream(PICTURES)) {
			if (in == null) {
				throw new IllegalStateException(PICTURES + " is missing: run tools/jigsaw/Cut.java");
			}
			return JigsawPictures.fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new IllegalStateException("Can't read " + PICTURES, e);
		}
	}

	/** {@code ["christmas_tree", ...]}; none if the file is missing. */
	private static List<String> loadPieces() {
		try (InputStream in = Jigsaws.class.getResourceAsStream(PIECES)) {
			if (in == null) {
				DungeonsMod.LOGGER.warn("{} is missing (run tools/jigsaw/pieces.py): the castle has no puzzles", PIECES);
				return List.of();
			}
			return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonArray().asList()
					.stream().map(JsonElement::getAsString).toList();
		} catch (IOException e) {
			throw new IllegalStateException("Can't read " + PIECES, e);
		}
	}

	/** When the Bridge's phase 2 starts. */
	public static Jigsaws start(MinecraftServer server, Run run, BridgeSettings setup) {
		JigsawDistances distances = DungeonsServer.get().config().rooms().jigsaws(run.difficulty());
		Style style = new Style("jigsaw", TILE_SCALE, false, false, "Jigsaw", s -> {
			StoryTeller.santa(s, run, "The final jigsaw is solved - the castle gate is open!");
			RoomController.clear(s, run, Room.BRIDGE);
		});
		return start(server, run, new JigsawRun(setup, pictures, distances, ThreadLocalRandom.current()), style);
	}

	/**
	 * The castle's puzzles: {@code count} 4×4 boards with the user's jigsaw-shaped pieces at random ones of the places,
	 * shuffled as far as the Bridge's 4×4s on the Run's Difficulty. Empty if there aren't enough pictures or places.
	 */
	public static Optional<Jigsaws> startPuzzles(MinecraftServer server, Run run, List<JigsawPlace> places, int count,
			Consumer<MinecraftServer> finished) {
		if (pieces.size() < count || places.size() < count) {
			DungeonsMod.LOGGER.warn("Run {} of {}: {} puzzles need as many pictures and places; there are {} and {}",
					run.id(), run.dungeonName(), count, pieces.size(), places.size());
			return Optional.empty();
		}
		int distance = DungeonsServer.get().config().rooms().jigsaws(run.difficulty()).small();
		JigsawRun rules = JigsawRun.withoutFinal(places, pieces, count, distance, ThreadLocalRandom.current());
		return Optional.of(start(server, run, rules, new Style("jigsaw_pieces", 1f, true, true, "Puzzle", finished)));
	}

	private static Jigsaws start(MinecraftServer server, Run run, JigsawRun rules, Style style) {
		Jigsaws jigsaws = new Jigsaws(run, rules, style);
		ACTIVE.put(run.id(), jigsaws);
		jigsaws.rules.boards().forEach(board -> DungeonsMod.LOGGER.info("Run {} of {}: jigsaw {} at {} (distance {})", run.id(),
				run.dungeonName(), board.picture(), BridgeSettings.describe(board.place(), board.size()),
				board.tiles().distance()));
		jigsaws.keep(server);
		for (int board = 0; board < jigsaws.views.size(); board++) {
			jigsaws.particles(server, board, ParticleTypes.POOF);
		}
		return jigsaws;
	}

	public JigsawRun rules() {
		return rules;
	}

	/** At Run end: its entities go by themselves. */
	public static void runEnded(Run run) {
		ACTIVE.remove(run.id());
	}

	/**
	 * Call every tick.
	 *
	 * @param living  where the living Participants are
	 * @param cleared whether the Room is cleared
	 */
	public void tick(MinecraftServer server, Map<UUID, Point> living, boolean cleared) {
		if (removed) {
			return;
		}
		if (cleared && !rules.isFinished()) {
			removeAll(server);
			return;
		}
		rules.tick(living, server.getTickCount());
		if (server.getTickCount() % KEEP_TICKS == 0) {
			keep(server);
		}
		if (style.beacons() && server.getTickCount() % BEACON_TICKS == 0) {
			beacons(server);
		}
		showSelections();
	}

	// ---- entities ----

	/** They aren't saved, so their chunks stay loaded; any that is gone all the same comes back. */
	private void keep(MinecraftServer server) {
		for (int board = 0; board < views.size(); board++) {
			JigsawRun.Board setup = rules.boards().get(board);
			ServerLevel level = RunController.level(server, setup.place().dimension());
			if (level == null) {
				continue;
			}
			View view = views.get(board);
			for (int cell = 0; cell < setup.size() * setup.size(); cell++) {
				Point at = setup.place().centre(setup.size(), cell);
				int tile = setup.tiles().tile(cell);
				if (cell < setup.size()) {
					level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL,
							ChunkPos.containing(BlockPos.containing(at.x(), at.y(), at.z())), 2);
					// A lying board is clicked on the floor it lies on.
					if (!setup.place().lying() && isGone(view.columns[cell])) {
						view.columns[cell] = spawnColumn(level, setup, cell);
					}
				}
				if (isGone(view.tiles[tile])) {
					view.tiles[tile] = spawnTile(level, board, tile, at);
				}
			}
			// Not before the fewest swaps are known, so it says the same as the Run's rank.
			if (setup.isSolved() && isGone(view.result) && fewest.get(board).isDone()) {
				view.result = spawnResult(level, board);
			}
		}
	}

	private static boolean isGone(Entity entity) {
		return entity == null || entity.isRemoved();
	}

	private Display.ItemDisplay spawnTile(ServerLevel level, int board, int tile, Point at) {
		level.getChunk(BlockPos.containing(at.x(), at.y(), at.z()));
		Display.ItemDisplay display = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
		DisplayAccessor look = (DisplayAccessor) display;
		look.dungeons$setPosRotInterpolationDuration(SWAP_TICKS);
		look.dungeons$setViewRange(VIEW_RANGE);
		look.dungeons$setBrightnessOverride(Brightness.FULL_BRIGHT);
		// Towards the front, which a lying board's pitch turns upwards.
		float forward = style.stagger() ? STAGGER * tile : 0f;
		look.dungeons$setTransformation(new Transformation(new Vector3f(0, 0, forward), new Quaternionf(),
				new Vector3f(style.scale(), style.scale(), 1), new Quaternionf()));
		((ItemDisplayAccessor) display).dungeons$setItemStack(item(board, tile));
		display.snapTo(at.x(), at.y(), at.z(), at.yaw(), at.pitch());
		RunEntities.add(level, display, run.id());
		return display;
	}

	/** Over the middle of the solved board, turned like its tiles (user, 2026-12-28). */
	private Display.TextDisplay spawnResult(ServerLevel level, int board) {
		JigsawPlace place = rules.boards().get(board).place();
		Point at = middle(board);
		List<Component> lines = RunScores.puzzle(Look.of(run.dungeonName()), style.noun(), puzzle(board));
		Display.TextDisplay display = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, level);
		((TextDisplayAccessor) display).dungeons$setText(ComponentUtils.formatList(lines, Component.literal("\n")));
		DisplayAccessor look = (DisplayAccessor) display;
		look.dungeons$setViewRange(VIEW_RANGE);
		look.dungeons$setBrightnessOverride(Brightness.FULL_BRIGHT);
		// Text stands on its position: half its height down puts its middle there.
		look.dungeons$setTransformation(new Transformation(new Vector3f(0, -lines.size() * LINE_HEIGHT / 2, (float) RESULT_OUT),
				new Quaternionf(), new Vector3f(1, 1, 1), new Quaternionf()));
		display.snapTo(at.x(), at.y(), at.z(), place.facing().yaw(), place.pitch());
		RunEntities.add(level, display, run.id());
		return display;
	}

	private ItemStack item(int board, int tile) {
		ItemStack stack = new ItemStack(Items.PAPER);
		stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE,
				style.models() + "/" + rules.boards().get(board).picture() + "/" + tile));
		int tint = rules.isLocked(board) ? LOCKED_TINT : NORMAL_TINT;
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), List.of(tint)));
		return stack;
	}

	/** As tall as the board, behind its tiles; only clicked where there is no wall. */
	private Interaction spawnColumn(ServerLevel level, JigsawRun.Board board, int column) {
		Point bottom = board.place().centre(board.size(), (board.size() - 1) * board.size() + column);
		double behind = JigsawPlace.DEPTH + BEHIND_WALL + 0.5;
		Interaction interaction = new Interaction(EntityTypes.INTERACTION, level);
		((InteractionAccessor) interaction).dungeons$setWidth(1);
		((InteractionAccessor) interaction).dungeons$setHeight(board.size());
		interaction.snapTo(bottom.x() - behind * board.place().facing().dx(), bottom.y() - 0.5,
				bottom.z() - behind * board.place().facing().dz(), 0f, 0f);
		level.getChunk(interaction.blockPosition());
		RunEntities.add(level, interaction, run.id());
		return interaction;
	}

	/** Puts the tile lying on a cell where the cell is; clients glide it there. */
	private void move(int board, int cell) {
		JigsawRun.Board setup = rules.boards().get(board);
		Display.ItemDisplay display = views.get(board).tiles[setup.tiles().tile(cell)];
		if (!isGone(display)) {
			Point at = setup.place().centre(setup.size(), cell);
			display.snapTo(at.x(), at.y(), at.z(), at.yaw(), at.pitch());
		}
	}

	private void showSelections() {
		Map<Display.ItemDisplay, Integer> outlined = new HashMap<>();
		rules.selections().forEach((player, selection) -> {
			int tile = rules.boards().get(selection.board()).tiles().tile(selection.cell());
			Display.ItemDisplay display = views.get(selection.board()).tiles[tile];
			if (!isGone(display)) {
				outlined.put(display, OUTLINES[run.participants().indexOf(player) % OUTLINES.length]);
			}
		});
		for (View view : views) {
			for (Display.ItemDisplay display : view.tiles) {
				if (!isGone(display)) {
					Integer colour = outlined.get(display);
					if (colour != null) {
						((DisplayAccessor) display).dungeons$setGlowColorOverride(colour);
					}
					if (display.hasGlowingTag() != (colour != null)) {
						display.setGlowingTag(colour != null);
					}
				}
			}
		}
	}

	/** Rising sparkles over each unsolved board, seen from far away. */
	private void beacons(MinecraftServer server) {
		for (int board = 0; board < views.size(); board++) {
			if (rules.boards().get(board).isSolved()) {
				continue;
			}
			Point at = middle(board);
			ServerLevel level = RunController.level(server, at.dimension());
			if (level != null) {
				level.sendParticles(ParticleTypes.END_ROD, true, true, at.x(), at.y() + 3, at.z(), 12, 0.3, 2.5, 0.3, 0.01);
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, true, true, at.x(), at.y(), at.z(), 4, 1, 1, 1, 0);
			}
		}
	}

	/** An admin cleared the Room. */
	private void removeAll(MinecraftServer server) {
		removed = true;
		ACTIVE.remove(run.id(), this);
		for (int board = 0; board < views.size(); board++) {
			particles(server, board, ParticleTypes.POOF);
			for (Entity tile : views.get(board).tiles) {
				if (tile != null) {
					tile.discard();
				}
			}
			for (Entity column : views.get(board).columns) {
				if (column != null) {
					column.discard();
				}
			}
			if (views.get(board).result != null) {
				views.get(board).result.discard();
			}
		}
	}

	// ---- clicks ----

	/** A left click (from {@code ServerGamePacketListenerImplMixin}). */
	public static void onPunch(ServerPlayer player) {
		of(player).ifPresent(jigsaws -> jigsaws.punched.add(player.getUUID()));
	}

	/** The player's position and rotation of the tick in which they clicked have arrived. */
	public static void onClientTickEnd(ServerPlayer player) {
		of(player).filter(jigsaws -> jigsaws.punched.remove(player.getUUID()))
				.ifPresent(jigsaws -> click(player, null, JigsawRun.Button.LEFT));
	}

	/**
	 * Whether the player clicked a tile.
	 *
	 * @param at what their click hit, {@code null} for where they look
	 */
	private static boolean click(Player clicker, Vec3 at, JigsawRun.Button button) {
		if (!(clicker instanceof ServerPlayer player)) {
			return false;
		}
		Jigsaws jigsaws = of(player).orElse(null);
		if (jigsaws == null || jigsaws.removed
				|| !Participants.status(player.level().getServer(), jigsaws.run, player.getUUID()).living()) {
			return false;
		}
		Vec3 eyes = player.getEyePosition();
		Vec3 look = at == null ? player.getLookAngle() : at.subtract(eyes);
		Point eye = new Point(RunController.dimensionOf(player), eyes.x, eyes.y, eyes.z, 0f, 0f);
		Optional<JigsawRun.Target> target = jigsaws.rules.lookedAt(eye, look.x, look.y, look.z, REACH)
				.filter(t -> isFree(player, eyes, look.normalize().scale(t.distance())));
		target.ifPresent(t -> jigsaws.click(player, t.board(), t.cell(), button));
		return target.isPresent();
	}

	private static Optional<Jigsaws> of(ServerPlayer player) {
		DungeonsServer state = DungeonsServer.current();
		return state == null || ACTIVE.isEmpty() ? Optional.empty()
				: state.runs().runOf(player.getUUID()).map(run -> ACTIVE.get(run.id()));
	}

	/** Whether neither a block nor somebody is in between. */
	private static boolean isFree(ServerPlayer player, Vec3 eyes, Vec3 way) {
		Vec3 end = eyes.add(way);
		ServerLevel level = player.level();
		if (level.clip(new ClipContext(eyes, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player)).getType()
				!= HitResult.Type.MISS) {
			return false;
		}
		return level.getEntities(player, new AABB(eyes, end), entity -> entity.isPickable() && !(entity instanceof Interaction)
				&& !entity.isSpectator() && entity.getBoundingBox().clip(eyes, end).isPresent()).isEmpty();
	}

	private void click(ServerPlayer player, int board, int cell, JigsawRun.Button button) {
		MinecraftServer server = player.level().getServer();
		int before = rules.selections().get(player.getUUID()) instanceof JigsawRun.Selection s && s.board() == board
				? s.cell() : -1;
		switch (rules.click(player.getUUID(), board, cell, button, server.getTickCount())) {
			case SELECTED -> sound(server, board, SoundMoment.JIGSAW_SELECTED);
			case RELEASED -> sound(server, board, SoundMoment.JIGSAW_RELEASED);
			case TAKEN -> sound(server, board, SoundMoment.JIGSAW_TAKEN);
			case LOCKED -> {
				sound(server, board, SoundMoment.JIGSAW_LOCKED);
				tellLocked(server, player);
			}
			case SWAPPED -> {
				RunScores.swapped(run.id(), player.getUUID());
				move(board, before);
				move(board, cell);
				sound(server, board, SoundMoment.JIGSAW_SWAPPED);
				if (rules.boards().get(board).isSolved()) {
					solved(server, board);
				}
			}
			case NONE -> {
			}
		}
		showSelections();
	}

	private void solved(MinecraftServer server, int board) {
		particles(server, board, ParticleTypes.HAPPY_VILLAGER);
		sound(server, board, SoundMoment.JIGSAW_SOLVED);
		DungeonsMod.LOGGER.info("Run {} of {}: jigsaw {} solved", run.id(), run.dungeonName(),
				rules.boards().get(board).picture());
		keep(server); // shows how well it was solved
		if (rules.isFinished()) {
			style.finished().accept(server);
			return;
		}
		Participants.tell(server, run, style.noun() + " solved (" + rules.solvedSmall() + "/" + rules.smallCount() + ")");
		int last = views.size() - 1;
		if (rules.hasFinal() && !rules.isLocked(last)) {
			View view = views.get(last);
			for (int tile = 0; tile < view.tiles.length; tile++) {
				if (!isGone(view.tiles[tile])) {
					((ItemDisplayAccessor) view.tiles[tile]).dungeons$setItemStack(item(last, tile));
				}
			}
			particles(server, last, ParticleTypes.END_ROD);
			sound(server, last, SoundMoment.JIGSAW_UNLOCKED);
			Participants.tell(server, run, "The final jigsaw is unlocked");
		}
	}

	/** At most once a second. Chat, as the Run's timer overwrites action bar texts. */
	private void tellLocked(MinecraftServer server, ServerPlayer player) {
		if (told.allows(player.getUUID(), server.getTickCount())) {
			player.sendSystemMessage(Look.of(run.dungeonName()).message("Solve the other jigsaws first ("
					+ rules.solvedSmall() + "/" + rules.smallCount() + ")"));
		}
	}

	private Point middle(int board) {
		JigsawRun.Board setup = rules.boards().get(board);
		Point first = setup.place().centre(setup.size(), 0);
		Point last = setup.place().centre(setup.size(), setup.size() * setup.size() - 1);
		return new Point(first.dimension(), (first.x() + last.x()) / 2, (first.y() + last.y()) / 2,
				(first.z() + last.z()) / 2, 0f, 0f);
	}

	private void sound(MinecraftServer server, int board, SoundMoment moment) {
		Point at = middle(board);
		ServerLevel level = RunController.level(server, at.dimension());
		if (level != null) {
			Sounds.playAt(level, at.x(), at.y(), at.z(), run, moment);
		}
	}

	private void particles(MinecraftServer server, int board, ParticleOptions particle) {
		Point at = middle(board);
		ServerLevel level = RunController.level(server, at.dimension());
		if (level != null) {
			JigsawRun.Board setup = rules.boards().get(board);
			double spread = setup.size() / 4.0;
			double out = 0.3;
			level.sendParticles(particle, at.x() + out * setup.place().facing().dx(), at.y(),
					at.z() + out * setup.place().facing().dz(), 30, spread * Math.abs(setup.place().facing().dz()), spread,
					spread * Math.abs(setup.place().facing().dx()), 0.02);
		}
	}
}
