package se.metacraft.winter_dungeons.mc.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import eu.pb4.polymer.core.api.item.PolymerItem;
import eu.pb4.polymer.core.api.other.PolymerComponent;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import se.metacraft.winter_dungeons.core.item.SnowballLauncher;

import java.util.List;
import java.util.Optional;

/**
 * The snowball launcher (SPEC.md section 23); its rules are {@link SnowballLauncher}. Right-click fires, sneak +
 * right-click switches between single shots and bursts. The item's cooldown plays the model's shoot animation, so every
 * shot starts one exactly as long as its own, and a reload, whose cooldown is long, uses a model without it. Clients
 * draw that animation at 20 frames per second, so the frames move the gun as a whole only a little. Clients see the ammo as a durability bar.
 */
final class SnowballLauncherItem extends Item implements PolymerItem {
	static final String ID = "snowball_launcher";

	private static final Codec<SnowballLauncher> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, SnowballLauncher.MAX_AMMO).fieldOf("ammo").forGetter(SnowballLauncher::ammo),
			Codec.BOOL.fieldOf("rapid").forGetter(SnowballLauncher::rapid),
			Codec.INT.fieldOf("burst").forGetter(SnowballLauncher::burst),
			Codec.BOOL.fieldOf("reloading").forGetter(SnowballLauncher::reloading),
			Codec.LONG.fieldOf("next_at").forGetter(SnowballLauncher::nextAt),
			Codec.LONG.fieldOf("refill_at").forGetter(SnowballLauncher::refillAt)
	).apply(instance, SnowballLauncher::new));
	/** Polymer keeps it off the stacks clients get; a component still needs a stream codec. */
	private static final DataComponentType<SnowballLauncher> STATE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			DungeonItems.id(ID), DataComponentType.<SnowballLauncher>builder().persistent(CODEC)
					.networkSynchronized(ByteBufCodecs.fromCodec(CODEC)).build());

	static {
		PolymerComponent.registerDataComponent(STATE);
	}

	SnowballLauncherItem(Properties properties) {
		super(properties.component(STATE, SnowballLauncher.FULL));
	}

	/** Vanilla drops clicks during a cooldown before they reach the item; the last ones are queued. */
	static void init() {
		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (player instanceof ServerPlayer && stack.getItem() instanceof SnowballLauncherItem
					&& !player.isShiftKeyDown() && player.getCooldowns().isOnCooldown(stack)) {
				state(stack).queue(level.getGameTime()).ifPresent(queued -> stack.set(STATE, queued));
			}
			return InteractionResult.PASS;
		});
	}

	static SnowballLauncher state(ItemStack stack) {
		return stack.getOrDefault(STATE, SnowballLauncher.FULL);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer shooter)) {
			return InteractionResult.PASS;
		}
		ItemStack stack = player.getItemInHand(hand);
		long now = level.getGameTime();
		if (player.isShiftKeyDown()) {
			state(stack).switchMode(now).ifPresent(switched -> {
				stack.set(STATE, switched);
				play(shooter, SoundEvents.LEVER_CLICK, switched.rapid() ? 1.6f : 1.2f);
				shooter.sendOverlayMessage(Component.empty().append(stack.getItemName()).append(Component.literal(" · ")
						.withStyle(ChatFormatting.DARK_GRAY)).append(Component.literal(mode(switched)).withStyle(ChatFormatting.WHITE)));
			});
			return InteractionResult.FAIL;
		}
		Optional<SnowballLauncher> fired = state(stack).pull(now);
		if (fired.isEmpty()) {
			return InteractionResult.FAIL;
		}
		stack.set(STATE, fired.get());
		fire(shooter, stack, fired.get().rapid());
		cooldown(shooter, fired.get().nextAt() - now);
		return InteractionResult.FAIL; // a success would start use_cooldown's cooldown instead, and swing the arm
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
		if (!(owner instanceof ServerPlayer player)) {
			return;
		}
		SnowballLauncher before = state(stack);
		boolean held = (slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND) && player.isAlive()
				&& !player.isSpectator();
		long now = level.getGameTime();
		SnowballLauncher.Step step = before.tick(now, held);
		SnowballLauncher after = step.launcher();
		if (after != before) {
			stack.set(STATE, after);
		}
		switch (step.event()) {
			case SHOT -> {
				fire(player, stack, after.rapid());
				cooldown(player, after.nextAt() - now);
			}
			case RELOAD_STARTED -> {
				play(player, SoundEvents.POWDER_SNOW_STEP, 0.7f);
				cooldown(player, after.refillAt() - now);
			}
			case RELOADED -> play(player, SoundEvents.SNOW_PLACE, 1.4f);
			case NONE -> {
			}
		}
	}

	private static void cooldown(ServerPlayer player, long ticks) {
		player.getCooldowns().addCooldown(DungeonItems.id(ID), (int) ticks);
	}

	private static void fire(ServerPlayer player, ItemStack launcher, boolean rapid) {
		Projectile.spawnProjectileFromRotation((level, shooter, stack) -> new FrostSnowball(level, shooter), player.level(),
				launcher, player, 0, rapid ? 1.8f : 2.5f, rapid ? 3 : 0.5f);
		play(player, SoundEvents.SNOWBALL_THROW, rapid ? 0.9f : 0.6f);
	}

	private static void play(ServerPlayer player, SoundEvent sound, float pitch) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 0.8f, pitch);
	}

	private static String mode(SnowballLauncher launcher) {
		return launcher.rapid() ? "Rapid fire" : "Single shot";
	}

	@Override
	public Item getPolymerItem(ItemStack stack, PacketContext context) {
		return Items.PAPER;
	}

	@Override
	public Identifier getPolymerItemModel(ItemStack stack, PacketContext context, HolderLookup.Provider lookup) {
		return DungeonItems.id(state(stack).reloading() ? "snowball_launcher_reloading" : ID);
	}

	@Override
	public void modifyBasePolymerItemStack(ItemStack out, ItemStack stack, PacketContext context, HolderLookup.Provider lookup) {
		out.set(DataComponents.MAX_STACK_SIZE, 1);
		out.set(DataComponents.MAX_DAMAGE, SnowballLauncher.MAX_AMMO);
		out.set(DataComponents.DAMAGE, SnowballLauncher.MAX_AMMO - state(stack).ammo());
	}

	@Override
	public void modifyClientTooltip(List<Component> tooltip, ItemStack stack, PacketContext context) {
		SnowballLauncher launcher = state(stack);
		tooltip.addFirst(Component.empty()
				.append(Component.literal(mode(launcher)).withStyle(style -> style.withItalic(false)
						.withColor(ChatFormatting.WHITE).withBold(true)))
				.append(DungeonItems.line(launcher.reloading() ? " (reloading)"
						: " (" + launcher.ammo() + "/" + SnowballLauncher.MAX_AMMO + " snowballs)", ChatFormatting.GRAY)));
	}
}
