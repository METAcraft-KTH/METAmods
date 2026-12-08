package se.metacraft.portable_jukebox.gui;

import eu.pb4.sgui.api.ClickType;
import eu.pb4.sgui.api.gui.layered.Layer;
import eu.pb4.sgui.api.gui.layered.LayeredGui;
import it.unimi.dsi.fastutil.objects.ReferenceSortedSets;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import se.metacraft.core.util.helper.PlayerInventoryHelper;
import se.metacraft.lib.util.EntityRef;
import se.metacraft.portable_jukebox.Boombox;
import se.metacraft.portable_jukebox.entity.BoomboxEntity;
import se.metacraft.portable_jukebox.item.BoomboxItem;
import se.metacraft.portable_jukebox.item.components.Autoplay;
import se.metacraft.portable_jukebox.item.components.BoomboxComponents;
import se.metacraft.portable_jukebox.item.components.BoomboxConfiguration;
import se.metacraft.portable_jukebox.item.components.BoomboxEntityEntry;

import java.util.*;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

/**
 * The boombox menu: one row of controls above the disc storage.
 * Every control, and the now-playing disc, is a display item handled by click here; the storage slots are the real ones.
 */
public class BoomboxGui extends LayeredGui {
	private static final int WIDTH = 9;
	private static final int CONTROL_ROWS = 1;
	private static final int MAX_ROWS = 6;
	private static final int VOLUME_COLUMN = 0;
	private static final int SPEED_COLUMN = 1;
	private static final int PLAY_COLUMN = 3;
	private static final int SKIP_COLUMN = 5;
	private static final int SHUFFLE_COLUMN = 7;
	private static final int PLAYLIST_COLUMN = 8;
	private static final int DISC_COLUMN = 4;

	public static final int MAX_STORAGE_SIZE = 36;

	/** The song progress bar is 13 pixels wide; twice that many steps keeps it smooth without redrawing every tick. */
	private static final int PROGRESS_STEPS = 26;

	/** Ticks after the last speed or volume click before a playing song restarts with the new sound. */
	private static final int RESTART_DELAY = 15;

	/**
	 * Themes that have their own menu art: the font "boombox_gui_<theme>" and the icons "gui/<theme>/<icon>". A boombox's theme is its
	 * gui_theme component, or else its item model's name after "portable_jukebox_" (the tiers); every other theme falls back to the default.
	 */
	private static final Set<String> GUI_THEMES = Set.of("tier_2", "tier_3");

	private static final String MODEL_PREFIX = "portable_jukebox_";

	/** The background glyph for a menu of 2 to 6 rows, in each font. */
	private static final String BACKGROUND_GLYPHS = "bdefg";

	private final BoomboxInventory inventory;
	private final BoomboxStorageInventory storage;
	private final ItemStack boombox;
	private final EntityRef toPlayFrom;
	private final int unlockedSlots;
	private final Layer controls = new Layer(CONTROL_ROWS, WIDTH);
	/** Shows the menu background through: the gaps between the controls, and the empty disc display. */
	private final ItemStack blank;
	/** The art's theme folder with its trailing slash, or empty for the default. */
	private final String themeFolder;
	/** Ticks left until a playing song restarts with a changed speed or volume; -1 when none is due. */
	private int restartIn = -1;
	private Object drawnState;

	public static BoomboxGui create(ServerPlayer player, ItemStack boombox, EntityRef toPlayFrom) {
		return new BoomboxGui(player, boombox, toPlayFrom, toPlayFrom::onUpdate);
	}

	public BoomboxGui(
			ServerPlayer player, ItemStack boombox, EntityRef toPlayFrom, Runnable onUpdate
	) {
		super(menuType(boombox), player, false);

		this.boombox = boombox;
		this.toPlayFrom = toPlayFrom;
		this.unlockedSlots = Math.min(BoomboxItem.storageSize(boombox), (MAX_ROWS - CONTROL_ROWS) * WIDTH);
		this.inventory = new BoomboxInventory(boombox, onUpdate);
		this.storage = new BoomboxStorageInventory(boombox, onUpdate);

		// Font magic: a = back 8, then the background glyph for this height, c = back to the title start (see better-pets' TrustPlayerSelector).
		int rows = Math.min(CONTROL_ROWS + storageRows(boombox), MAX_ROWS);
		var fontMagic = Component.literal("a" + BACKGROUND_GLYPHS.charAt(rows - 2) + "c")
				.withStyle(style -> style.withFont(menuFont(boombox)).withColor(ChatFormatting.WHITE));
		this.setTitle(Component.empty().append(fontMagic).append(Component.translatable("portable_jukebox.gui").withStyle(ChatFormatting.WHITE)));

		this.themeFolder = theme(boombox).map(theme -> theme + "/").orElse("");
		var hidden = new TooltipDisplay(true, ReferenceSortedSets.emptySet());
		var filler = icon(Items.STAINED_GLASS_PANE.gray(), Component.literal(""))
				.set(DataComponents.TOOLTIP_DISPLAY, hidden)
				.build();
		this.blank = icon(Items.PAPER, Component.literal(""))
				.set(DataComponents.ITEM_MODEL, Boombox.getID("gui/blank"))
				.set(DataComponents.TOOLTIP_DISPLAY, hidden)
				.build();
		for (int i = 0; i < getSize(); i++) {
			this.setSlot(i, i < CONTROL_ROWS * WIDTH ? blank : filler);
		}

		BoomboxItem.clearStale(boombox, player.level().getServer());
		Autoplay.home(boombox);
		this.addLayer(controls, 0, 0);
		redraw();

		Layer storageLayer = new Layer((unlockedSlots + WIDTH - 1) / WIDTH, WIDTH);
		for (int i = 0; i < unlockedSlots; i++) {
			storageLayer.setSlot(i, new Slot(storage, i, 0, 0) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return stack.has(DataComponents.JUKEBOX_PLAYABLE);
				}
			});
		}
		this.addLayer(storageLayer, 0, CONTROL_ROWS);
	}

	private static int storageRows(ItemStack boombox) {
		return (BoomboxItem.storageSize(boombox) + WIDTH - 1) / WIDTH;
	}

	private static boolean hasConfiguration(ItemStack boombox) {
		return boombox.has(BoomboxComponents.VOLUME_BUTTONS) || boombox.has(BoomboxComponents.SPEED_BUTTONS);
	}

	private static Optional<String> theme(ItemStack boombox) {
		String theme = boombox.get(BoomboxComponents.GUI_THEME);
		if (theme == null) {
			var model = boombox.get(DataComponents.ITEM_MODEL);
			if (model != null && model.getNamespace().equals(Boombox.NAMESPACE) && model.getPath().startsWith(MODEL_PREFIX)) {
				theme = model.getPath().substring(MODEL_PREFIX.length());
			}
		}
		return Optional.ofNullable(theme).filter(GUI_THEMES::contains);
	}

	private static FontDescription menuFont(ItemStack boombox) {
		String font = theme(boombox).map(theme -> "boombox_gui_" + theme).orElse("boombox_gui");
		return new FontDescription.Resource(Boombox.getID(font));
	}

	private static MenuType<?> menuType(ItemStack boombox) {
		return switch (Math.min(CONTROL_ROWS + storageRows(boombox), MAX_ROWS)) {
			case 2 -> MenuType.GENERIC_9x2;
			case 3 -> MenuType.GENERIC_9x3;
			case 4 -> MenuType.GENERIC_9x4;
			case 5 -> MenuType.GENERIC_9x5;
			default -> MenuType.GENERIC_9x6;
		};
	}

	@Override
	public boolean onAnyClick(int index, ClickType type, ContainerInput action) {
		if (index == DISC_COLUMN) {
			storeAndPlay(getPlayer().containerMenu.getCarried());
			return false;
		}
		int storageSlot = index - CONTROL_ROWS * WIDTH;
		if (
			storageSlot >= 0 && storageSlot < unlockedSlots &&
			action == ContainerInput.PICKUP && type == ClickType.MOUSE_RIGHT &&
			getPlayer().containerMenu.getCarried().isEmpty()
		) {
			PlayerInventoryHelper.syncHandStack(getPlayer(), InteractionHand.OFF_HAND);
			if (
				storageSlot != Autoplay.homeSlot(boombox).orElse(-1) &&
				!BoomboxItem.getStorageList(boombox).get(storageSlot).isEmpty()
			) {
				Autoplay.load(boombox, storageSlot);
				inventory.setChanged();
				restartIn = -1;
				BoomboxItem.play(boombox, toPlayFrom);
				return false;
			}
		}
		return super.onAnyClick(index, type, action);
	}

	private void storeAndPlay(ItemStack carried) {
		var menu = getPlayer().containerMenu;
		if (carried.isEmpty() && Autoplay.homeSlot(boombox).isEmpty() && !inventory.getItem(0).isEmpty()) {
			// A loaded disc with no storage slot to show in (storage is full) can only be taken from here.
			menu.setCarried(inventory.removeItemNoUpdate(0));
			inventory.setChanged();
		} else if (carried.has(DataComponents.JUKEBOX_PLAYABLE)) {
			var stored = BoomboxItem.getStorageList(boombox);
			int free = IntStream.range(0, Math.min(unlockedSlots, stored.size())).filter(i -> stored.get(i).isEmpty()).findFirst().orElse(-1);
			if (free >= 0) {
				stored.set(free, BoomboxStorageInventory.clean(carried.split(1)));
				BoomboxItem.setStorage(boombox, ItemContainerContents.fromItems(stored));
				Autoplay.load(boombox, free);
				inventory.setChanged();
				restartIn = -1;
				BoomboxItem.play(boombox, toPlayFrom);
			}
		}
		menu.sendAllDataToRemote();
		redraw();
	}

	// A throwing callback would leave the client out of sync, so log it and redraw.
	private void act(Runnable action) {
		try {
			var player = getPlayer();
			player.connection.send(new ClientboundSoundPacket(
					SoundEvents.UI_BUTTON_CLICK, SoundSource.UI, player.getX(), player.getY(), player.getZ(),
					0.6f, 1.0f, player.getRandom().nextLong()));
			action.run();
		} catch (RuntimeException e) {
			Boombox.LOGGER.error("Boombox menu action failed", e);
		} finally {
			redraw();
		}
	}

	/** The playing song's progress in 1..PROGRESS_STEPS-1, so the bar never hides; -1 when nothing is playing. */
	private int progressStep() {
		var id = BoomboxEntityEntry.getWithoutInventories(boombox);
		if (id.isEmpty() || !(getPlayer().level().getEntity(id.get()) instanceof BoomboxEntity entity)) return -1;
		return Math.clamp(Math.round(entity.progress() * PROGRESS_STEPS), 1, PROGRESS_STEPS - 1);
	}

	private Object stateKey() {
		return List.of(
				isPlaying(),
				progressStep(),
				Objects.toString(boombox.get(BoomboxComponents.AUTOPLAY)),
				boombox.has(BoomboxComponents.SHUFFLE),
				Objects.toString(boombox.get(BoomboxComponents.CURRENT_SLOT)),
				BoomboxConfiguration.of(boombox),
				inventory.getItem(0).getItem(),
				hasStoredDiscs()
		);
	}

	private boolean hasStoredDiscs() {
		return BoomboxItem.hasDiscsInStorage(boombox);
	}

	private void redraw() {
		if (Autoplay.home(boombox)) {
			inventory.setChanged();
		}
		drawnState = stateKey();
		var config = BoomboxConfiguration.of(boombox);
		var disc = inventory.getItem(0);
		boolean hasDisc = !disc.isEmpty();
		boolean hasStored = hasStoredDiscs();
		int step = progressStep();

		if (isPlaying()) {
			controls.setSlot(
				PLAY_COLUMN,
				control("stop", Component.translatable("portable_jukebox.gui.stop")).set(
					DataComponents.LORE, lore(Component.translatable("portable_jukebox.gui.reset_playlist"))
				).build(),
				click -> act(() -> {
					restartIn = -1;
					if (click.isRight) {
						boombox.remove(BoomboxComponents.CURRENT_SLOT);
					}
					BoomboxItem.stop(boombox, getPlayer().level());
				}
			));
		} else if (hasDisc || hasStored) {
			controls.setSlot(
				PLAY_COLUMN,
				control("play", Component.translatable("portable_jukebox.gui.play")).set(
					DataComponents.LORE, lore(Component.translatable("portable_jukebox.gui.reset_playlist"))
				).build(),
				click -> act(() -> {
					restartIn = -1;
					if (click.isRight) {
						boombox.remove(BoomboxComponents.CURRENT_SLOT);
						return;
					}
					if (inventory.getItem(0).isEmpty()) {
						Autoplay.playFromStorage(boombox, toPlayFrom, getPlayer().getRandom());
					} else {
						BoomboxItem.play(boombox, toPlayFrom);
					}
				}
			));
		} else {
			controls.setSlot(PLAY_COLUMN, control("play_disabled", Component.translatable("portable_jukebox.gui.play"))
					.set(DataComponents.LORE, lore(Component.translatable("portable_jukebox.gui.play.empty").withStyle(ChatFormatting.DARK_GRAY)))
					.build(), () -> act(() -> { }));
		}

		if (hasDisc) {
			var shown = new Icon(disc.getItem(), DataComponentPatch.builder());
			BoomboxItem.getSongFromBoombox(boombox).ifPresent(song -> shown
				.set(DataComponents.ITEM_NAME, song.value().description())
				.set(DataComponents.LORE, lore(Component.translatable("portable_jukebox.gui.now_playing.slot").withStyle(ChatFormatting.AQUA))));
			shown.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, isPlaying());
			controls.setSlot(DISC_COLUMN, withProgress(shown, step).build(), () -> { });
		} else {
			controls.setSlot(DISC_COLUMN, blank, () -> { });
		}

		var skip = control(hasStored ? "skip" : "skip_disabled", Component.translatable("portable_jukebox.gui.skip"));
		skip.set(DataComponents.LORE, lore(hasStored
				? Component.translatable("portable_jukebox.gui.skip.description").withStyle(ChatFormatting.GRAY)
				: Component.translatable("portable_jukebox.gui.skip.empty").withStyle(ChatFormatting.DARK_GRAY)));
		controls.setSlot(SKIP_COLUMN, skip.build(), () -> act(() -> {
			restartIn = -1;
			if (hasStored) Autoplay.playFromStorage(boombox, toPlayFrom, getPlayer().getRandom());
		}));

		if (boombox.has(BoomboxComponents.SHUFFLE_TOGGLE)) {
			boolean on = boombox.has(BoomboxComponents.SHUFFLE);
			controls.setSlot(SHUFFLE_COLUMN, control(!hasStored && !on ? "shuffle_disabled" : "shuffle",
							Component.translatable("portable_jukebox.gui.shuffle"))
							.set(DataComponents.LORE, lore(
									Component.translatable("portable_jukebox.gui.shuffle.description").withStyle(ChatFormatting.GRAY),
									Component.translatable(on ? "portable_jukebox.gui.shuffle.on" : "portable_jukebox.gui.shuffle.off")
											.withStyle(on ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY)))
							.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, on)
							.build(),
					() -> act(() -> {
						if (hasStored || on) Autoplay.toggleShuffle(boombox);
					}));
		}

		if (boombox.has(BoomboxComponents.PLAYLIST_TOGGLE)) {
			boolean on = boombox.has(BoomboxComponents.AUTOPLAY);
			List<Component> list = new ArrayList<>();
			list.add(Component.translatable("portable_jukebox.gui.playlist.description").withStyle(ChatFormatting.GRAY));
			if (on && !boombox.has(BoomboxComponents.SHUFFLE)) {
				Autoplay.FORWARDS.nextUp(boombox, getPlayer().getRandom()).ifPresent(
					list::add
				);
			}
			list.add(Component.translatable(on ? "portable_jukebox.gui.playlist.on" : "portable_jukebox.gui.playlist.off")
					.withStyle(on ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
			controls.setSlot(PLAYLIST_COLUMN, control(!hasStored && !hasDisc && !on ? "playlist_disabled" : "playlist",
							Component.translatable("portable_jukebox.gui.playlist"))
							.set(DataComponents.LORE, lore(list))
							.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, on)
							.build(),
					() -> act(() -> {
						if (hasStored || hasDisc || on) Autoplay.togglePlaylist(boombox);
					}));
		}

		if (boombox.has(BoomboxComponents.VOLUME_BUTTONS)) {
			var name = volumeName(config.volume());
			controls.setSlot(VOLUME_COLUMN, control("volume", name)
							.set(DataComponents.LORE, lore(
									Component.translatable("portable_jukebox.gui.volume.range", BoomboxConfiguration.hearingRange(config.volume())),
									Component.translatable("portable_jukebox.gui.restarts_song"),
									Component.translatable("portable_jukebox.gui.adjust").withStyle(ChatFormatting.DARK_GRAY),
									Component.translatable("portable_jukebox.gui.reset").withStyle(ChatFormatting.DARK_GRAY)))
							.build(),
					click -> act(() -> configure(adjust(
							click, BoomboxConfiguration::volumeUp, BoomboxConfiguration::volumeDown,
							c -> c.withVolume(BoomboxConfiguration.defaultFor(boombox).volume())))));
		}

		if (boombox.has(BoomboxComponents.SPEED_BUTTONS)) {
			var name = Component.translatable("portable_jukebox.gui.speed", BoomboxConfiguration.formatSpeed(config.speed()));
			controls.setSlot(SPEED_COLUMN, control("speed", name)
							.set(DataComponents.LORE, lore(
									Component.translatable("portable_jukebox.gui.speed.description"),
									Component.translatable("portable_jukebox.gui.restarts_song"),
									Component.translatable("portable_jukebox.gui.adjust").withStyle(ChatFormatting.DARK_GRAY),
									Component.translatable("portable_jukebox.gui.reset").withStyle(ChatFormatting.DARK_GRAY)))
							.build(),
					click -> act(() -> configure(adjust(
							click, BoomboxConfiguration::speedUp, BoomboxConfiguration::speedDown,
							c -> c.withSpeed(BoomboxConfiguration.DEFAULT.speed())))));
		}
	}

	/** The bar shows what is left of the "durability", so a song that has just started is mostly empty. */
	private static Icon withProgress(Icon icon, int step) {
		if (step < 0) return icon;
		return icon.set(DataComponents.MAX_DAMAGE, PROGRESS_STEPS).set(DataComponents.DAMAGE, PROGRESS_STEPS - step);
	}

	/**
	 * "Volume: 70%", or above full loudness, where turning it up only adds range, "Volume: 100% + 3x range".
	 * The name, not just the lore, so the change shows when the button is clicked.
	 */
	private static Component volumeName(float volume) {
		var loudness = BoomboxConfiguration.formatVolume(volume);
		if (!BoomboxConfiguration.isRangeBoosted(volume)) {
			return Component.translatable("portable_jukebox.gui.volume", loudness);
		}
		return Component.translatable("portable_jukebox.gui.volume.boosted", loudness, BoomboxConfiguration.formatRangeBoost(volume))
				.withStyle(ChatFormatting.GOLD);
	}

	private static UnaryOperator<BoomboxConfiguration> adjust(
			ClickType click, UnaryOperator<BoomboxConfiguration> up, UnaryOperator<BoomboxConfiguration> down,
			UnaryOperator<BoomboxConfiguration> reset
	) {
		if (click.shift) return reset;
		return click.isRight ? down : up;
	}

	/**
	 * Changes the speed or volume. A song already playing can't change its sound mid-way (Minecraft
	 * has no way to), so it restarts with the new one, {@link #RESTART_DELAY} ticks after the last click.
	 */
	private void configure(UnaryOperator<BoomboxConfiguration> change) {
		if (!hasConfiguration(boombox)) return;
		var config = BoomboxConfiguration.of(boombox);
		var changed = change.apply(config);
		if (changed.equals(config)) return;
		boombox.set(BoomboxComponents.BOOMBOX_CONFIGURATION, changed);
		inventory.setChanged();
		if (isPlaying()) {
			restartIn = RESTART_DELAY;
		}
	}

	private boolean isPlaying() {
		return boombox.has(BoomboxComponents.BOOMBOX_ENTITY);
	}

	/** Restarts the playing song with the new speed and volume, if it's still playing. */
	private void applyRestart() {
		restartIn = -1;
		if (isPlaying()) {
			BoomboxItem.play(boombox, toPlayFrom);
		}
	}

	private static ItemLore lore(Component... lines) {
		return lore(Arrays.asList(lines));
	}

	private static ItemLore lore(Collection<Component> lines) {
		var all = new ArrayList<Component>();
		for (var line : lines) {
			all.add(
				Component.literal("").withStyle(ChatFormatting.GRAY).withStyle(
					style -> style.withItalic(false)
				).append(line)
			);
		}
		return new ItemLore(all);
	}

	private Icon control(String icon, Component name) {
		return icon(Items.PAPER, name)
				.set(DataComponents.ITEM_MODEL, Boombox.getID("gui/" + themeFolder + icon));
	}

	private static Icon icon(Item item, Component name) {
		return new Icon(item, DataComponentPatch.builder().set(DataComponents.ITEM_NAME, name));
	}

	/** A display item for the menu: an item and the components it shows with. */
	private record Icon(Item item, DataComponentPatch.Builder components) {
		<T> Icon set(DataComponentType<T> type, T value) {
			components.set(type, value);
			return this;
		}

		ItemStack build() {
			return new ItemStack(item.builtInRegistryHolder(), 1, components.build());
		}
	}

	@Override
	public void onTick() {
		if (inventory.getBoombox().isEmpty()) {
			close();
			return;
		}
		if (restartIn > 0 && --restartIn == 0) {
			applyRestart();
		}
		stripGlow();
		if (BoomboxItem.clearStale(boombox, getPlayer().level().getServer())) {
			inventory.setChanged();
		}
		if (!stateKey().equals(drawnState)) {
			redraw();
		}
		super.onTick();
	}

	private static boolean isGlowing(ItemStack stack) {
		return stack.has(DataComponents.JUKEBOX_PLAYABLE) && Boolean.TRUE.equals(stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE));
	}

	/**
	 * The loaded disc is shown glowing. A copy that leaves the menu (picked up, shift-clicked out, or still held when it closes)
	 * must not keep that, so the cursor and the inventory are cleaned.
	 */
	private void stripGlow() {
		var player = getPlayer();
		var menu = player.containerMenu;
		if (isGlowing(menu.getCarried())) {
			menu.setCarried(BoomboxStorageInventory.clean(menu.getCarried()));
			menu.sendAllDataToRemote();
		}
		var items = player.getInventory();
		for (int i = 0; i < items.getContainerSize(); i++) {
			if (isGlowing(items.getItem(i))) {
				items.setItem(i, BoomboxStorageInventory.clean(items.getItem(i)));
			}
		}
	}

	/** Closing the menu right after a change still restarts the song with it. */
	@Override
	public void onRemoved() {
		if (restartIn > 0) {
			applyRestart();
		}
		stripGlow();
		super.onRemoved();
	}
}
