package dev.maxful.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.ResettableOptionWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Scrollable option rows that retain Minecraft's option bindings and keyboard navigation. */
final class GraphicsOptionsList extends OptionsList {
	private static final int ROW_HEIGHT = 18;
	private final Map<OptionInstance<?>, AbstractWidget> controls = new LinkedHashMap<>();
	private String filter = "";

	GraphicsOptionsList(Minecraft minecraft, OptionsSubScreen screen, int x, int y, int width, int height) {
		super(minecraft, width, screen);
		updateSizeAndPosition(width, height, x, y);
	}

	void setFilter(String filter) {
		this.filter = filter;
	}

	void clearRows() {
		setFocused((GuiEventListener) null);
		clearEntries();
		controls.clear();
		setScrollAmount(0);
	}

	void addOption(OptionInstance<?> option) {
		String label = option.toString();
		if (!controls.containsKey(option) && matches(label)) {
			AbstractWidget control = option.createButton(minecraft.options, 0, 0, controlWidth());
			controls.put(option, control);
			addRow(control, label);
		}
	}

	void addRow(AbstractWidget control, String label) {
		if (!matches(label)) return;
		int width = controlWidth();
		control.setSize(control instanceof AbstractSliderButton ? Math.min(110, width / 3) : width, ROW_HEIGHT);
		addEntry(new Row(control, label, width), ROW_HEIGHT);
	}

	@Override
	public Optional<GuiEventListener> getChildAt(double mouseX, double mouseY) {
		return isMouseOver(mouseX, mouseY) ? super.getChildAt(mouseX, mouseY) : Optional.empty();
	}

	void addText(Component text) {
		MultiLineTextWidget widget = new MultiLineTextWidget(text, minecraft.font).setMaxWidth(controlWidth() - 8);
		addEntry(new Row(widget, null, controlWidth()), widget.getHeight() + 12);
	}

	private boolean matches(String label) {
		return label.toLowerCase(Locale.ROOT).contains(filter);
	}

	int controlWidth() {
		return getRowWidth() - 4;
	}

	@Override
	public int getRowLeft() {
		return getX() + 4;
	}

	@Override
	public int getRowWidth() {
		return getWidth() - 14;
	}

	@Override
	protected int scrollBarX() {
		return getRight() - SCROLLBAR_WIDTH;
	}

	@Override
	public @Nullable AbstractWidget findOption(OptionInstance<?> option) {
		return controls.get(option);
	}

	@Override
	public void resetOption(OptionInstance<?> option) {
		if (findOption(option) instanceof ResettableOptionWidget widget) widget.resetValue();
	}

	@Override
	public void applyUnsavedChanges() {
		for (AbstractWidget control : controls.values()) {
			if (control instanceof OptionInstance.OptionInstanceSliderButton<?> slider) slider.applyUnsavedValue();
		}
	}

	@Override
	protected void renderListBackground(GuiGraphics graphics) {
		graphics.fill(getX(), getY(), getRight(), getBottom(), SettingsWidgets.PANEL);
	}

	@Override
	protected void renderListSeparators(GuiGraphics graphics) {
		graphics.fill(getX(), getY(), getRight(), getY() + 1, SettingsWidgets.LINE);
		graphics.fill(getX(), getBottom() - 1, getRight(), getBottom(), SettingsWidgets.LINE);
	}

	private static final class Row extends AbstractEntry {
		private final AbstractWidget control;
		private final @Nullable String label;
		private final int width;

		Row(AbstractWidget control, @Nullable String label, int width) {
			this.control = control;
			this.label = label;
			this.width = width;
		}

		@Override
		public void setX(int x) {
			super.setX(x);
			control.setX(control instanceof AbstractSliderButton ? getContentX() + width - control.getWidth() - 8 : getContentX());
		}

		@Override
		public void setY(int y) {
			super.setY(y);
			control.setY(getContentY() + (label == null ? 4 : 0));
		}

		@Override
		public void renderContent(GuiGraphics graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
			if (label == null) control.render(graphics, mouseX, mouseY, partialTick);
			else SettingsWidgets.renderRow(control, label, getContentX(), width, hovered, graphics, mouseX, mouseY, partialTick);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return label != null ? List.of(control) : List.of();
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return List.of(control);
		}
	}
}
