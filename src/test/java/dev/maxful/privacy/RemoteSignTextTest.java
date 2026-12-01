package dev.maxful.privacy;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.SignText;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RemoteSignTextTest {
	@Test
	void keepsLiteralTextAndServerFallbacksWithoutResolvingComponents() {
		var line = Component.literal("Welcome ")
				.append(Component.translatableWithFallback("maxful.test.label", "traveler"))
				.append(Component.translatable("maxful.test.no_fallback"))
				.append(Component.literal("!"));

		assertEquals("Welcome traveler!", RemoteSignText.plainText(line));
	}

	@Test
	void preservesFilteredTextAndSignAppearance() {
		var text = new SignText()
				.setMessage(0, Component.literal("Original"), Component.literal("Filtered"))
				.setColor(DyeColor.BLUE)
				.setHasGlowingText(true);
		SignText safe = RemoteSignText.forEditing(text);

		assertEquals("Original", safe.getMessage(0, false).getString());
		assertEquals("Filtered", safe.getMessage(0, true).getString());
		assertEquals(DyeColor.BLUE, safe.getColor());
		assertTrue(safe.hasGlowingText());
	}

	@Test
	void limitsPrefillWithoutSplittingSurrogatePairs() {
		String prefix = "x".repeat(383);
		assertEquals(prefix, RemoteSignText.plainText(Component.literal(prefix + "🌲")));
	}
}
