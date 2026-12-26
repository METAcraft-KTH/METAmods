package se.metacraft.winter_dungeons.mc.maze;

import com.mojang.datafixers.DataFixer;
import se.metacraft.winter_dungeons.core.geometry.Turn;
import se.metacraft.winter_dungeons.core.maze.MazeDesign;
import se.metacraft.winter_dungeons.core.maze.MazeLayout;
import se.metacraft.winter_dungeons.mc.room.VariantTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The templates of the maze's pieces that come with the mod ({@link MazeDesign}), and what the maze and the globe are
 * built from (SPEC.md section 16, Room 4).
 */
public final class MazePieces {
	private static final Map<String, VariantTemplate> TEMPLATES = new HashMap<>();

	private MazePieces() {
	}

	/** Reads it once; may be called off the server thread. */
	public static VariantTemplate template(String name, DataFixer fixer) {
		return template(MazeDesign.FOLDER, name, fixer);
	}

	/** A template that comes with the mod, e.g. {@code /dungeons/village/} {@code well}; read once. */
	public static VariantTemplate template(String folder, String name, DataFixer fixer) {
		synchronized (TEMPLATES) {
			VariantTemplate template = TEMPLATES.get(folder + name);
			if (template == null) {
				try (InputStream in = Objects.requireNonNull(MazePieces.class.getResourceAsStream(
						folder + name + ".nbt"), "the template " + folder + name + " is missing")) {
					template = VariantTemplate.load(in.readAllBytes(), fixer);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				TEMPLATES.put(folder + name, template);
			}
			return template;
		}
	}

	static Rotation rotation(Turn turn) {
		return switch (turn.quarters()) {
			case 1 -> Rotation.CLOCKWISE_90;
			case 2 -> Rotation.CLOCKWISE_180;
			case 3 -> Rotation.COUNTERCLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	/** A template turned, with its lowest corner where it was. */
	public record Turned(VariantTemplate template, Turn turn) implements se.metacraft.winter_dungeons.mc.room.AreaBuild.Content {
		@Override
		public BlockState state(int x, int y, int z) {
			int sx = template.size().x();
			int sz = template.size().z();
			return template.state(turn.backX(x, z, sx, sz), y, turn.backZ(x, z, sx, sz)).rotate(rotation(turn));
		}

		@Override
		public Optional<CompoundTag> blockEntity(int x, int y, int z) {
			int sx = template.size().x();
			int sz = template.size().z();
			return template.blockEntity(turn.backX(x, z, sx, sz), y, turn.backZ(x, z, sx, sz));
		}

		@Override
		public void placeEntities(ServerLevel level, BlockPos origin) {
			template.placeEntities(level, origin, rotation(turn));
		}
	}

	/**
	 * The globe as it is built (SPEC.md section 18): what is round its sphere in the world stays (the mountain it stands
	 * in, the hall it is joined to), and its far door is an open doorway.
	 */
	static final class Globe implements se.metacraft.winter_dungeons.mc.room.AreaBuild.Content {
		/** How far round the far door's block its door blocks may be. */
		private static final int DOOR_REACH = 2;
		private final Turned turned;
		private final VariantTemplate template;
		private final MazeDesign.GlobeDoor far;
		private final boolean[] outside;

		Globe(VariantTemplate template, Turn turn, MazeDesign.GlobeDoor far) {
			this.turned = new Turned(template, turn);
			this.template = template;
			this.far = far;
			this.outside = outside(template);
		}

		/** The air that can be reached from the template's sides without going through a block or a door. */
		private static boolean[] outside(VariantTemplate template) {
			int sx = template.size().x();
			int sy = template.size().y();
			int sz = template.size().z();
			boolean[] seen = new boolean[sx * sy * sz];
			java.util.ArrayDeque<int[]> open = new java.util.ArrayDeque<>();
			for (int x = 0; x < sx; x++) {
				for (int y = 0; y < sy; y++) {
					for (int z = 0; z < sz; z++) {
						boolean side = x == 0 || y == 0 || z == 0 || x == sx - 1 || y == sy - 1 || z == sz - 1;
						if (side && template.state(x, y, z).isAir()) {
							seen[(y * sz + z) * sx + x] = true;
							open.add(new int[] {x, y, z});
						}
					}
				}
			}
			int[][] steps = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
			while (!open.isEmpty()) {
				int[] at = open.remove();
				for (int[] step : steps) {
					int x = at[0] + step[0];
					int y = at[1] + step[1];
					int z = at[2] + step[2];
					if (x < 0 || y < 0 || z < 0 || x >= sx || y >= sy || z >= sz) {
						continue;
					}
					int i = (y * sz + z) * sx + x;
					if (!seen[i] && template.state(x, y, z).isAir()) {
						seen[i] = true;
						open.add(new int[] {x, y, z});
					}
				}
			}
			return seen;
		}

		private int[] back(int x, int z) {
			int sx = template.size().x();
			int sz = template.size().z();
			return new int[] {turned.turn().backX(x, z, sx, sz), turned.turn().backZ(x, z, sx, sz)};
		}

		/**
		 * What is round the sphere stays, and so does the whole side of the far door (user, 2026-12-11: their doorway at
		 * the end of the castle's hall), but for the doorway itself.
		 */
		@Override
		public boolean keeps(int x, int y, int z) {
			int[] at = back(x, z);
			if (isFarSide(at[0], at[1])) {
				boolean doorway = at[0] == far.x() && at[1] == far.z() && y >= far.y() && y <= far.y() + 1;
				return !doorway;
			}
			return outside[(y * template.size().z() + at[1]) * template.size().x() + at[0]];
		}

		private boolean isFarSide(int x, int z) {
			return switch (far.side()) {
				case WEST -> x == 0;
				case EAST -> x == template.size().x() - 1;
				case NORTH -> z == 0;
				case SOUTH -> z == template.size().z() - 1;
			};
		}

		@Override
		public BlockState state(int x, int y, int z) {
			BlockState state = turned.state(x, y, z);
			int[] at = back(x, z);
			if (state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock
					&& Math.abs(at[0] - far.x()) <= DOOR_REACH && Math.abs(at[1] - far.z()) <= DOOR_REACH
					&& y >= far.y() && y <= far.y() + DOOR_REACH) {
				return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
			}
			return state;
		}

		@Override
		public Optional<CompoundTag> blockEntity(int x, int y, int z) {
			return turned.blockEntity(x, y, z);
		}

		@Override
		public void placeEntities(ServerLevel level, BlockPos origin) {
			turned.placeEntities(level, origin);
		}
	}

	/** The whole grid: each piece turned in its cells, the seams' frame round and between them. */
	static final class Grid implements se.metacraft.winter_dungeons.mc.room.AreaBuild.Content {
		private final MazeLayout layout;
		private final VariantTemplate frame;
		private final int size;
		private final int pitch;
		/** Which piece is in each column of the grid, or null for the frame. */
		private final MazeLayout.Placed[] pieces;
		private final Map<MazeLayout.Placed, Turned> turned = new HashMap<>();

		Grid(MazeLayout layout, DataFixer fixer) {
			MazeDesign design = layout.geometry().design();
			this.layout = layout;
			this.frame = template(design.gridTemplate(), fixer);
			this.size = design.gridSize();
			this.pitch = design.pitch();
			this.pieces = new MazeLayout.Placed[size * size];
			for (MazeLayout.Placed placed : layout.pieces()) {
				turned.put(placed, new Turned(template(placed.piece().id(), fixer), placed.turn()));
				int x0 = 1 + pitch * placed.cell().x();
				int z0 = 1 + pitch * placed.cell().z();
				for (int x = 0; x < placed.cellsX() * pitch - 1; x++) {
					for (int z = 0; z < placed.cellsZ() * pitch - 1; z++) {
						pieces[(x0 + x) * size + z0 + z] = placed;
					}
				}
			}
		}

		MazeLayout layout() {
			return layout;
		}

		@Override
		public BlockState state(int x, int y, int z) {
			MazeLayout.Placed placed = pieces[x * size + z];
			if (placed == null) {
				return frame.state(x, y, z);
			}
			return turned.get(placed).state(x - 1 - pitch * placed.cell().x(), y, z - 1 - pitch * placed.cell().z());
		}

		@Override
		public Optional<CompoundTag> blockEntity(int x, int y, int z) {
			MazeLayout.Placed placed = pieces[x * size + z];
			if (placed == null) {
				return frame.blockEntity(x, y, z);
			}
			return turned.get(placed).blockEntity(x - 1 - pitch * placed.cell().x(), y, z - 1 - pitch * placed.cell().z());
		}

		@Override
		public void placeEntities(ServerLevel level, BlockPos origin) {
			for (MazeLayout.Placed placed : layout.pieces()) {
				turned.get(placed).placeEntities(level, origin.offset(1 + pitch * placed.cell().x(), 0,
						1 + pitch * placed.cell().z()));
			}
		}
	}
}
