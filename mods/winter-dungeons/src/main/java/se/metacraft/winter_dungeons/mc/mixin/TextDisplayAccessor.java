package se.metacraft.winter_dungeons.mc.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Text displays only have private setters (vanilla sets them from NBT); the board sign sets its text directly. */
@Mixin(Display.TextDisplay.class)
public interface TextDisplayAccessor {
	@Invoker("setText")
	void dungeons$setText(Component text);
}
