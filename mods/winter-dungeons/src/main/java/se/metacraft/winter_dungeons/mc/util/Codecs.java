package se.metacraft.winter_dungeons.mc.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.presents.PresentsResult;
import se.metacraft.winter_dungeons.core.presents.PresentsTally;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.VariantPicks;
import se.metacraft.winter_dungeons.core.run.EndCause;
import se.metacraft.winter_dungeons.core.run.ParticipantState;
import se.metacraft.winter_dungeons.core.run.PlayerMode;
import se.metacraft.winter_dungeons.core.run.VisitorState;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import net.minecraft.core.UUIDUtil;

import java.util.Locale;
import java.util.Optional;

/** Codecs for rules-core values saved in Minecraft data (player attachments, world SavedData). */
public final class Codecs {
	private Codecs() {
	}

	/** Always written, unlike with {@code optionalFieldOf}: a file mustn't change its meaning when a default does. */
	public static <T> MapCodec<T> withDefault(Codec<T> codec, String key, T fallback) {
		return codec.optionalFieldOf(key).xmap(value -> value.orElse(fallback), Optional::of);
	}

	static final Codec<PlayerMode> PLAYER_MODE = Codec.STRING.xmap(
			s -> PlayerMode.valueOf(s.toUpperCase(Locale.ROOT)), m -> m.name().toLowerCase(Locale.ROOT));

	public static final Codec<Difficulty> DIFFICULTY = Codec.STRING.xmap(
			Difficulty::fromSavedKey, Difficulty::configKey);

	/** Files written by hand may leave it out. */
	public static final MapCodec<String> DIMENSION = Codec.STRING.optionalFieldOf("dimension")
			.xmap(id -> id.orElse(DungeonInfo.DEFAULT_DIMENSION), Optional::of);

	public static final Codec<Point> POINT = RecordCodecBuilder.create(i -> i.group(
			DIMENSION.forGetter(Point::dimension),
			Codec.DOUBLE.fieldOf("x").forGetter(Point::x),
			Codec.DOUBLE.fieldOf("y").forGetter(Point::y),
			Codec.DOUBLE.fieldOf("z").forGetter(Point::z),
			Codec.FLOAT.optionalFieldOf("yaw", 0f).forGetter(Point::yaw),
			Codec.FLOAT.optionalFieldOf("pitch", 0f).forGetter(Point::pitch)
	).apply(i, Point::new));

	static final Codec<BlockBox> BOX = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("dimension").forGetter(BlockBox::dimension),
			Codec.INT.fieldOf("minX").forGetter(BlockBox::minX),
			Codec.INT.fieldOf("minY").forGetter(BlockBox::minY),
			Codec.INT.fieldOf("minZ").forGetter(BlockBox::minZ),
			Codec.INT.fieldOf("maxX").forGetter(BlockBox::maxX),
			Codec.INT.fieldOf("maxY").forGetter(BlockBox::maxY),
			Codec.INT.fieldOf("maxZ").forGetter(BlockBox::maxZ)
	).apply(i, BlockBox::new));

	public static final Codec<VariantPicks.Entry> VARIANT_PICK = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("dungeon").forGetter(VariantPicks.Entry::dungeon),
			Codec.STRING.fieldOf("room").xmap(key -> Room.fromKey(key).orElseThrow(), Room::key)
					.forGetter(VariantPicks.Entry::room),
			Codec.STRING.optionalFieldOf("pick").forGetter(e -> Optional.ofNullable(e.pick())),
			Codec.STRING.optionalFieldOf("previous").forGetter(e -> Optional.ofNullable(e.previous())),
			Codec.STRING.optionalFieldOf("pasted").forGetter(e -> Optional.ofNullable(e.pasted())),
			BOX.optionalFieldOf("pastedInto").forGetter(e -> Optional.ofNullable(e.pastedInto())),
			Codec.BOOL.optionalFieldOf("half", false).forGetter(VariantPicks.Entry::half)
	).apply(i, (dungeon, room, pick, previous, pasted, into, half) -> new VariantPicks.Entry(dungeon, room,
			pick.orElse(null), previous.orElse(null), pasted.orElse(null), into.orElse(null), half)));

	static final Codec<EndCause> END_CAUSE = Codec.STRING.xmap(
			s -> EndCause.valueOf(s.toUpperCase(Locale.ROOT)), c -> c.name().toLowerCase(Locale.ROOT));

	public static final Codec<PresentsTally> PRESENTS_TALLY = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("runId").forGetter(PresentsTally::runId),
			Codec.STRING.fieldOf("dungeon").forGetter(PresentsTally::dungeon),
			DIFFICULTY.fieldOf("difficulty").forGetter(PresentsTally::difficulty),
			UUIDUtil.CODEC.listOf().fieldOf("participants").forGetter(PresentsTally::participants),
			Codec.INT.fieldOf("offered").forGetter(PresentsTally::offered),
			Codec.INT.fieldOf("carried").forGetter(PresentsTally::carried),
			Codec.INT.fieldOf("turnedIn").forGetter(PresentsTally::turnedIn)
	).apply(i, PresentsTally::new));

	public static final Codec<PresentsResult> PRESENTS_RESULT = RecordCodecBuilder.create(i -> i.group(
			PRESENTS_TALLY.fieldOf("presents").forGetter(PresentsResult::tally),
			END_CAUSE.fieldOf("end").forGetter(PresentsResult::cause),
			Codec.LONG.fieldOf("endedAt").forGetter(PresentsResult::endedAtMillis)
	).apply(i, PresentsResult::new));

	public static final Codec<ParticipantState> PARTICIPANT = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("runId").forGetter(ParticipantState::runId),
			PLAYER_MODE.fieldOf("savedGameMode").forGetter(ParticipantState::savedMode),
			POINT.fieldOf("exit").forGetter(ParticipantState::exit),
			Codec.BOOL.optionalFieldOf("fallen", false).forGetter(ParticipantState::fallen)
	).apply(i, ParticipantState::new));

	public static final Codec<VisitorState> VISITOR = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("runId").forGetter(VisitorState::runId),
			PLAYER_MODE.fieldOf("savedGameMode").forGetter(VisitorState::savedMode),
			POINT.fieldOf("back").forGetter(VisitorState::back)
	).apply(i, VisitorState::new));
}
