package se.metacraft.qol.dispenser_horn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import eu.pb4.polymer.core.api.other.PolymerMapCodec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricDynamicRegistryProvider;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.core.dispenser.DropItemDispenseBehavior;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NonNull;
import se.metacraft.qol.Qol;

import java.util.List;

/** Allow playing a goat horn by dispensing it with a dispenser. Still respect the cooldown. */
public final class DispenserHorn implements DispenseBehavior {

	/** Store on the block entity when it is ready to play another horn */
	private static final AttachmentType<Long> READY_AT = AttachmentRegistry.createPersistent(Qol.getID("horn_ready_at"), Codec.LONG);

	private static final DispenserHorn INSTANCE = new DispenserHorn();

	public static final MapCodec<DispenserHorn> CODEC = MapCodec.unit(INSTANCE);

	private static final Identifier GOAT_HORN = Qol.getID("goat_horn");
	public static final ResourceKey<List<DispenseBehavior>> GOAT_HORN_KEY = ResourceKey.create(Registries.DISPENSE_BEHAVIOR, GOAT_HORN);

	public static DispenserHorn getInstance() {
		return INSTANCE;
	}

	private DispenserHorn() {
	}

	public static void init() {
		dispenseHack(Registry.register(BuiltInRegistries.DISPENSE_BEHAVIOR_TYPE, GOAT_HORN, CODEC));
	}

	private static <T extends DispenseBehavior> void dispenseHack(MapCodec<T> dispenseBehavior) {
		//noinspection unchecked
		PolymerMapCodec.setOverlay(
			(Registry<MapCodec<DispenseBehavior>>) (Object) BuiltInRegistries.DISPENSE_BEHAVIOR_TYPE,
			dispenseBehavior,
			(PolymerMapCodec<T>)  PolymerMapCodec.ofStatic(dispenseBehavior, DropItemDispenseBehavior.INSTANCE)
		);
	}

	public static void datagen(FabricDynamicRegistryProvider.Entries entries) {
		entries.add(
			GOAT_HORN_KEY,
			List.of(DispenserHorn.getInstance())
		);
	}

	@Override
	public @NonNull DispenseResult execute(@NonNull BlockSource source, @NonNull ItemStack stack) {
		var component = stack.get(DataComponents.INSTRUMENT);
		if (component == null) {
			return DispenseBehavior.DispenseResult.failure();
		}
		var level = source.level();
		var pos = source.pos();
		var now = level.getGameTime();
		var dispenser = source.blockEntity();
		if (dispenser.getAttachedOrElse(READY_AT, 0L) > now) {
			// dud use when on cooldown
			return DispenseBehavior.DispenseResult.success(stack);
		}
		var instrument = component.instrument().value();
		level.playSound(null, pos, instrument.soundEvent().value(), SoundSource.RECORDS, instrument.range() / 16.0F, 1.0F);
		level.gameEvent(GameEvent.INSTRUMENT_PLAY, Vec3.atCenterOf(pos), GameEvent.Context.of(source.state()));
		dispenser.setAttached(READY_AT, now + Mth.floor(instrument.useDuration() * 20.0F));
		return DispenseBehavior.DispenseResult.success(stack);
	}

	@Override
	public void playSuccessSound(final @NonNull BlockSource source) {

	}

	@Override
	public @NonNull MapCodec<? extends DispenseBehavior> codec() {
		return CODEC;
	}
}
