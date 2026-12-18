package dev.maxful.client.gui;

import dev.maxful.Maxful;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;

public final class MenuAppearance {
	private static final Identifier BUTTON = Identifier.fromNamespaceAndPath("maxful", "menu_button");
	private static final Identifier OUTLINE = Identifier.fromNamespaceAndPath("maxful", "menu_button_outline");
	private static final FontDescription MENU_FONT = new FontDescription.Resource(Identifier.fromNamespaceAndPath("maxful", "menu"));
	private static WeakReference<Screen> shown = new WeakReference<>(null);
	private static long shownAt;

	private MenuAppearance() {}

	public static void begin(Screen screen) {
		shown = new WeakReference<>(screen);
		shownAt = System.nanoTime();
	}

	public static boolean drawVanillaButton(AbstractWidget widget, GuiGraphics graphics) {
		if (!(widget instanceof Button.Plain button)) return false;
		Screen screen = Minecraft.getInstance().screen;
		if (!isBrowser(screen) && !(screen instanceof TitleScreen || screen instanceof DirectJoinServerScreen
				|| screen instanceof ManageServerScreen || screen instanceof DisconnectedScreen || screen instanceof SessionRecoveryScreen)) return false;
		if (!Maxful.config().styledMenus) return false;
		if (screen instanceof TitleScreen && (!Maxful.config().customTitleScreen || Maxful.isLoaded("fancymenu"))) return false;
		drawButton(button, graphics, false, false, false);
		return true;
	}

	public static boolean isBrowser(@Nullable Screen screen) {
		return screen instanceof JoinMultiplayerScreen || screen instanceof SelectWorldScreen;
	}

	static void drawButton(Button button, GuiGraphics graphics, boolean primary, boolean selected, boolean leftAligned) {
		Minecraft minecraft = Minecraft.getInstance();
		Font font = minecraft.font;
		float progress = 1.0f;
		if (Maxful.config().menuMotion && minecraft.screen == shown.get()) {
			float stagger = Math.min(button.getY() * 0.00035f, 0.11f);
			progress = ease(((System.nanoTime() - shownAt) / 1e9f - stagger) / 0.28f);
		}
		float opacity = button.getAlpha() * progress;
		if (opacity <= 0.0f) return;
		int x = button.getX();
		int y = button.getY();
		int width = button.getWidth();
		int height = button.getHeight();
		boolean focused = selected || button.isFocused();
		boolean raised = FloatingMenu.hasTitleControls(minecraft.screen);
		boolean highlighted = button.isHoveredOrFocused() || selected;
		if (raised) {
			drawTitleDepth(graphics, x, y, width, height, opacity);
		}
		int surface = highlighted ? 0xDF303030 : primary ? 0xE3212121 : 0xC70B0B0B;
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BUTTON, x, y, width, height, fade(surface, opacity));
		if (focused || primary || raised) {
			int outline = focused ? 0xDCDBDBDB : primary || highlighted ? 0x8ABDBDBD : 0x737F7F7F;
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, OUTLINE, x, y, width, height, fade(outline, opacity));
		}
		Component label = titleText(button.getMessage());
		if (font.width(label) > width - 14) {
			label = titleText(Component.literal(SettingsWidgets.fit(font, label.getString(), width - 14)));
		}
		int textX = leftAligned ? x + 12 : x + (width - font.width(label)) / 2;
		graphics.drawString(font, label, textX, y + (height - font.lineHeight) / 2,
				fade(button.active ? 0xFFF3F3F3 : 0xFF939393, opacity), false);
	}

	private static void drawTitleDepth(GuiGraphics graphics, int x, int y, int width, int height, float opacity) {
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BUTTON, x + FloatingMenu.titleDepthOffset(5), y + 6,
				width, height, fade(0x65000000, opacity));
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, OUTLINE, x + FloatingMenu.titleDepthOffset(4), y + 4,
				width, height, fade(0xC61B1B1B, opacity));
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, OUTLINE, x + FloatingMenu.titleDepthOffset(3), y + 3,
				width, height, fade(0xCE4C4C4C, opacity));
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, OUTLINE, x + FloatingMenu.titleDepthOffset(2), y + 2,
				width, height, fade(0xC9535353, opacity));
	}

	static Component titleText(Component text) {
		return text.copy().withStyle(style -> style.withFont(MENU_FONT));
	}

	static int fade(int color, float opacity) {
		return (color & 0xFFFFFF) | (Math.round((color >>> 24) * opacity) << 24);
	}

	static float ease(float fraction) {
		float t = Math.clamp(fraction, 0.0f, 1.0f);
		return t * t * (3.0f - 2.0f * t);
	}
}
