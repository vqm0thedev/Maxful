package dev.maxful.client.gui;

import dev.maxful.client.mixin.gui.SliderValueAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.jspecify.annotations.Nullable;

/** Paints the editor's rows while the underlying widgets keep Minecraft's input and narration. */
public final class SettingsWidgets {
	static final int TEXT = 0xFFF2F2F2;
	static final int MUTED = 0xFFB7B7B7;
	static final int ACCENT = 0xFFF5F5F5;
	static final int PANEL = 0xCF101010;
	static final int LINE = 0x994B4B4B;
	private static final int HIGHLIGHT = 0xAA373737;

	// Accessed only from the render thread, around one widget.render call.
	private static @Nullable RowStyle drawing;

	private record RowStyle(AbstractWidget widget, String label, int left, int width, boolean hovered) {}

	private SettingsWidgets() {}

	static void renderRow(AbstractWidget widget, String label, int left, int width, boolean hovered,
			GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		RowStyle previous = drawing;
		drawing = new RowStyle(widget, label, left, width, hovered);
		try {
			widget.render(graphics, mouseX, mouseY, delta);
		} finally {
			drawing = previous;
		}
	}

	public static boolean drawControl(AbstractWidget widget, GuiGraphics graphics) {
		RowStyle style = drawing;
		if (style == null || style.widget != widget) return false;
		Font font = Minecraft.getInstance().font;
		int left = style.left;
		int right = left + style.width;
		int top = widget.getY();
		int bottom = widget.getBottom();
		int center = top + widget.getHeight() / 2;
		int textY = center - font.lineHeight / 2;
		int color = widget.active ? TEXT : MUTED;
		if (style.hovered || widget.isFocused()) graphics.fill(left, top, right, bottom, HIGHLIGHT);
		graphics.fill(left, bottom - 1, right, bottom, LINE);
		if (widget.isFocused()) graphics.fill(left, top, left + 2, bottom, ACCENT);

		int valueLeft;
		if (widget instanceof CycleButton<?> cycle && cycle.getValue() instanceof Boolean checked) {
			int edge = right - 10;
			graphics.fill(edge - 13, center - 6, edge, center + 6, checked && widget.active ? ACCENT : MUTED);
			graphics.fill(edge - 12, center - 5, edge - 1, center + 5, 0xFF191919);
			if (checked) graphics.fill(edge - 10, center - 3, edge - 3, center + 3, widget.active ? ACCENT : MUTED);
			valueLeft = edge - 13;
		} else {
			int valueRight = right - 12;
			if (widget instanceof AbstractSliderButton slider) {
				int trackStart = slider.getX() + 4;
				int trackEnd = slider.getRight() - 4;
				int handle = trackStart + (int) Math.round((trackEnd - trackStart)
						* ((SliderValueAccessor) slider).maxful$getValue());
				graphics.fill(trackStart, center - 1, trackEnd, center + 1, MUTED);
				graphics.fill(trackStart, center - 1, handle, center + 1, widget.active ? ACCENT : MUTED);
				graphics.fill(handle - 2, center - 5, handle + 2, center + 5, color);
				valueRight = trackStart - 9;
			}
			String value = optionValue(widget.getMessage(), style.label);
			int labelRoom = Math.min(115, style.width / 2);
			int valueWidth = Math.min(180, Math.max(0, valueRight - left - labelRoom));
			value = fit(font, value, valueWidth);
			valueLeft = valueRight - font.width(value);
			graphics.drawString(font, value, valueLeft, textY, color, false);
		}
		String name = fit(font, style.label, Math.max(0, valueLeft - left - 18));
		graphics.drawString(font, name, left + 9, textY, color, false);
		return true;
	}

	private static String optionValue(Component message, String label) {
		if (message.getContents() instanceof TranslatableContents contents) {
			Object[] args = contents.getArgs();
			if (args.length == 2 && args[0] instanceof Component name && label.equals(name.getString())) {
				return args[1] instanceof Component value ? value.getString() : String.valueOf(args[1]);
			}
		}
		String text = message.getString();
		return text.startsWith(label + ": ") ? text.substring(label.length() + 2) : text;
	}

	static String fit(Font font, String text, int width) {
		if (font.width(text) <= width) return text;
		if (width < font.width("…")) return "";
		return font.plainSubstrByWidth(text, width - font.width("…")) + "…";
	}
}
