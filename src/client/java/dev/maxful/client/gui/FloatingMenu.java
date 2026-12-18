package dev.maxful.client.gui;

import dev.maxful.Maxful;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.joml.Vector2f;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;

public final class FloatingMenu {
	private static final Matrix3x2f PLANE = new Matrix3x2f();
	private static final Matrix3x2f INVERSE = new Matrix3x2f();
	private static WeakReference<Screen> projectedScreen = new WeakReference<>(null);
	private static long lastFrame;
	private static float x;
	private static float y;
	private static float titleTurn;

	private FloatingMenu() {}

	public static boolean enabled(@Nullable Screen screen) {
		return MenuAppearance.isBrowser(screen) && Maxful.config().floatingMenus;
	}

	public static boolean hasTitleControls(@Nullable Screen screen) {
		return screen instanceof TitleScreen && Maxful.config().customTitleScreen && Maxful.config().floatingMenus
				&& Maxful.config().styledMenus && !Maxful.isLoaded("fancymenu");
	}

	public static boolean isTitleControl(Object widget) {
		return widget instanceof Button.Plain || widget instanceof SpriteIconButton;
	}

	private static void updateMotion(Screen screen) {
		long now = System.nanoTime();
		if (projectedScreen.get() != screen) {
			projectedScreen = new WeakReference<>(screen);
			x = y = 0.0f;
			lastFrame = now;
		}
		if (Maxful.config().menuMotion) {
			Minecraft client = Minecraft.getInstance();
			float targetX = (float) (client.mouseHandler.getScaledXPos(client.getWindow()) / Math.max(1, screen.width)) - 0.5f;
			float targetY = (float) (client.mouseHandler.getScaledYPos(client.getWindow()) / Math.max(1, screen.height)) - 0.5f;
			float ease = 1.0f - (float) Math.exp(-Math.min((now - lastFrame) / 1e9, 0.12) * 11.0);
			x += ease * (Math.clamp(targetX, -0.5f, 0.5f) - x);
			y += ease * (Math.clamp(targetY, -0.5f, 0.5f) - y);
		} else {
			x = y = 0.0f;
		}
		lastFrame = now;
	}

	public static void prepareTitle(Screen screen) {
		updateMotion(screen);
		float centerX = screen.width * 0.5f;
		float centerY = screen.height * 0.5f;
		float turnAmount = MenuAppearance.ease((Math.abs(x) - 0.10f) / 0.40f);
		titleTurn = Math.copySign(turnAmount, x);
		float scaleX = 1.0f - 0.09f * turnAmount;
		float scaleY = 1.0f - 0.035f * turnAmount * Math.abs(y * 2.0f);
		float shearY = 0.15f * titleTurn;
		float shearX = 0.17f * y * turnAmount;
		setPlane(centerX, centerY, centerX, centerY, scaleX, scaleY, shearX, shearY);
	}

	static int titleDepthOffset(int depth) {
		return Math.round(-titleTurn * depth);
	}

	public static void render(Screen screen, GuiGraphics graphics) {
		updateMotion(screen);
		// Use one projected plane for the panel, every widget, and the inverse input mapping.
		float centerX = screen.width * 0.5f;
		float centerY = screen.height * 0.5f;
		float scaleX = 0.88f - 0.024f * x;
		float scaleY = 0.88f + 0.04f * y;
		float shearX = -0.15f + 0.12f * x;
		float shearY = (0.10f - 0.20f * x) * screen.height / Math.max(1, screen.width);
		setPlane(centerX, centerY, centerX + x * 11.0f, centerY + y * 8.0f, scaleX, scaleY, shearX, shearY);

		graphics.fill(0, 0, screen.width, screen.height, 0x7A090909);
		var pose = graphics.pose();
		pose.pushMatrix().mul(PLANE);
		try {
			int edge = 7;
			int right = screen.width - edge;
			int bottom = screen.height - edge;
			graphics.fill(edge + 4, bottom, right + 8, bottom + 12, 0x77000000);
			graphics.fill(right, edge + 9, right + 8, bottom, 0x77000000);
			graphics.fill(edge + 2, bottom, right + 5, bottom + 7, 0xE9090909);
			graphics.fill(right, edge + 4, right + 5, bottom, 0xE91A1A1A);
			graphics.fillGradient(edge, edge, right, bottom, 0xDC1A1A1A, 0xE1080808);
			graphics.fill(edge, edge, right, edge + 1, 0xA6ACACAC);
			graphics.fill(edge, edge, edge + 1, bottom, 0x776C6C6C);
			graphics.fill(right - 1, edge, right, bottom, 0x603E3E3E);
			graphics.fill(edge, bottom - 1, right, bottom, 0xA6303030);
		} finally {
			pose.popMatrix();
		}
	}

	private static void setPlane(float originX, float originY, float targetX, float targetY,
			float scaleX, float scaleY, float shearX, float shearY) {
		PLANE.set(scaleX, shearY, shearX, scaleY,
				targetX - scaleX * originX - shearX * originY, targetY - shearY * originX - scaleY * originY);
		PLANE.invert(INVERSE);
	}

	public static Matrix3x2fc projection() {
		return PLANE;
	}

	public static @Nullable Vector2f toLocal(Screen screen, double x, double y) {
		if (projectedScreen.get() != screen || !enabled(screen)) return null;
		return INVERSE.transformPosition((float) x, (float) y, new Vector2f());
	}

	public static @Nullable Vector2f titleControlToLocal(@Nullable Screen screen, Object widget, double x, double y) {
		if (!hasTitleControls(screen) || projectedScreen.get() != screen || !isTitleControl(widget)) return null;
		return INVERSE.transformPosition((float) x, (float) y, new Vector2f());
	}

	public static MouseButtonEvent toLocal(Screen screen, MouseButtonEvent event) {
		Vector2f point = toLocal(screen, event.x(), event.y());
		return point == null ? event : new MouseButtonEvent(point.x, point.y, event.buttonInfo());
	}
}
