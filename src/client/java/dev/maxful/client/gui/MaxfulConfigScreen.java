package dev.maxful.client.gui;

import com.mojang.blaze3d.platform.Monitor;
import com.mojang.blaze3d.platform.VideoMode;
import com.mojang.blaze3d.platform.Window;
import dev.maxful.Maxful;
import dev.maxful.client.RecordingPreset;
import dev.maxful.config.MaxfulConfig;
import dev.maxful.jvm.JvmAdvisor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class MaxfulConfigScreen extends VideoSettingsScreen {
	private enum Page {
		GENERAL("General"), QUALITY("Quality"), CHUNKS("Chunks"), PERFORMANCE("Performance"), ADVANCED("Advanced");

		final Component label;

		Page(String label) {
			this.label = Component.literal(label);
		}
	}

	private static final List<String> BACKENDS = List.of("auto", "cpu", "secondary", "primary");
	private static final Identifier BRAND = Identifier.fromNamespaceAndPath("maxful", "textures/gui/brand.png");
	private static final int BUTTON_HEIGHT = 22;
	private static final int GAP = 6;

	private final MaxfulConfig config = Maxful.config();
	private final boolean sodium = Maxful.isLoaded("sodium");
	private final EnumMap<Page, MenuButton> tabs = new EnumMap<>(Page.class);
	private Page page = Page.GENERAL;
	private String query = "";
	private EditBox search;
	private GraphicsOptionsList settings;
	private int panelLeft;
	private int panelRight;
	private int navigationWidth;
	private boolean sidebar;
	private boolean configChanged;
	private boolean rebuildChunks;

	public MaxfulConfigScreen(@Nullable Screen parent) {
		super(parent, Minecraft.getInstance(), Minecraft.getInstance().options);
	}

	@Override
	public Component getTitle() {
		return Component.literal("Maxful Video Settings");
	}

	@Override
	protected void init() {
		tabs.clear();
		int panelWidth = Math.min(width - 24, 900);
		panelLeft = (width - panelWidth) / 2;
		panelRight = panelLeft + panelWidth;
		sidebar = panelWidth >= 396 && height >= 190;
		navigationWidth = sidebar ? 120 : panelWidth;
		int listX = sidebar ? panelLeft + navigationWidth + 8 : panelLeft;
		int listWidth = panelRight - listX;
		int tabsY = sidebar ? 78 : 61;
		int tabWidth = sidebar ? navigationWidth : (navigationWidth - 2 * (Page.values().length - 1)) / Page.values().length;

		search = addRenderableWidget(new EditBox(font, listX + 8, 21, listWidth - 16, 16, Component.literal("Search options")));
		search.setBordered(false);
		search.setTextShadow(false);
		search.setHint(Component.literal("Search options…").withStyle(style -> style.withColor(0xB7B7B7).withItalic(false)));
		search.setMaxLength(80);
		search.setValue(query);
		search.setResponder(value -> {
			query = value;
			refreshOptions();
		});

		int i = 0;
		for (Page target : Page.values()) {
			int x = sidebar ? panelLeft : panelLeft + i * (tabWidth + 2);
			int y = sidebar ? tabsY + i * (BUTTON_HEIGHT + 2) : tabsY;
			tabs.put(target, addRenderableWidget(new MenuButton(x, y, tabWidth, target.label, false, () -> selectPage(target))));
			i++;
		}

		int listY = sidebar ? 55 : tabsY + BUTTON_HEIGHT + GAP;
		settings = addRenderableWidget(new GraphicsOptionsList(minecraft, this, listX, listY, listWidth, Math.max(1, height - listY - 40)));
		list = settings;
		addOptions();
		refreshTabs();

		addRenderableWidget(new MenuButton(panelRight - 94, height - 34, 94, CommonComponents.GUI_DONE, true, this::onClose));
	}

	@Override
	protected void repositionElements() {
		double scroll = settings.scrollAmount();
		settings.applyUnsavedChanges();
		rebuildWidgets();
		settings.setScrollAmount(scroll);
	}

	private void selectPage(Page target) {
		page = target;
		if (query.isEmpty()) {
			refreshOptions();
		} else {
			search.setValue("");
		}
	}

	private void refreshOptions() {
		settings.applyUnsavedChanges();
		settings.clearRows();
		addOptions();
		refreshTabs();
	}

	private void refreshTabs() {
		tabs.forEach((target, button) -> button.selected = target == page && query.isBlank());
	}

	@Override
	protected void addOptions() {
		String filter = query.strip().toLowerCase(Locale.ROOT);
		settings.setFilter(filter);
		for (Page target : Page.values()) {
			if (filter.isEmpty() && target != page) continue;
			switch (target) {
				case GENERAL -> {
					addVanilla(options.renderDistance(), options.simulationDistance(), options.guiScale(),
							options.fullscreen(), fullscreenResolution(), options.enableVsync(),
							options.framerateLimit(), options.inactivityFpsLimit(), options.gamma(), options.bobView());
				}
				case QUALITY -> {
					addMotionBlur();
					addVanilla(options.graphicsPreset(), options.ambientOcclusion(), options.cloudStatus(),
							options.cloudRange(), options.cutoutLeaves(), options.improvedTransparency(),
							options.particles(), options.weatherRadius(), options.biomeBlendRadius(),
							options.entityShadows(), options.entityDistanceScaling(), options.mipmapLevels(),
							options.textureFiltering(), options.maxAnisotropyBit(), options.menuBackgroundBlurriness(),
							options.vignette(), options.attackIndicator(), options.showAutosaveIndicator());
				}
				case CHUNKS -> addChunkOptions();
				case PERFORMANCE -> addPerformanceOptions();
				case ADVANCED -> {
					toggle("customTitleScreen", "Custom title screen", "Turn off to restore vanilla main menu buttons, background and mouse controls. Other menus keep their styling.", true, false);
					toggle("styledMenus", "Rounded menu buttons", "Uses translucent Maxful buttons on the title, multiplayer, and world selection screens.", true, false);
					toggle("menuMotion", "Menu animations", "Animates menu buttons and lets floating menus tilt with the pointer.", true, false);
					toggle("floatingMenus", "Floating menus", "Tilts the title buttons and the multiplayer and world selection panels.", true, false);
					toggle("memoryDedup", "Model memory deduplication", "Shares identical model data when resources load.", true, false);
					toggle("directAtlasUpload", "Batched texture atlas uploads", "Uploads static atlas textures together when resource packs load.", true, false);
					toggle("refuseServerCustomPackets", "Refuse server custom packets", "Blocks multiplayer mod payloads, including voice chat. Disable and reconnect for servers requiring mod channels.", true, false);
					toggle("debloat", "Debloat", "Skips telemetry and background Realms notifications. Restart to apply startup changes.", true, false);
					if (filter.isEmpty()) {
						settings.addText(Component.literal(String.join("\n", JvmAdvisor.current())));
					}
				}
			}
		}
		if (settings.children().isEmpty()) {
			settings.addText(Component.literal("No matching options"));
		}
	}

	private void addMotionBlur() {
		String label = "Motion blur";
		AbstractSliderButton slider = new AbstractSliderButton(0, 0, settings.controlWidth(), BUTTON_HEIGHT,
				Component.empty(), config.motionBlurStrength) {
			{ updateMessage(); }

			private float strength() {
				return Math.round(value * 100) / 100f;
			}

			@Override protected void updateMessage() {
				setMessage(Options.genericValueLabel(Component.literal(label),
						Component.literal(strength() == 0 ? "Off" : Float.toString(strength()))));
			}

			@Override protected void applyValue() {
				setConfig("motionBlurStrength", Float.toString(strength()), false);
			}
		};
		slider.setTooltip(Tooltip.create(Component.literal(
				"Blur follows camera movement and turning speed. Set to 0 to disable. Default 0.3. Requires compute shader support without Iris or Canvas.")));
		settings.addRow(slider, label);
	}

	private void addChunkOptions() {
		addVanilla(options.renderDistance(), options.simulationDistance(),
				options.prioritizeChunkUpdates(), options.chunkSectionFadeInTime());
		toggle("batchLightInvalidations", "Batch light update redraws", "Coalesces repeated redraw requests for the same chunk section during light updates.", true, false);
		toggle("fastChunkDrawSetup", "Fast chunk draw setup", "Reuses data when building the terrain draw list.", !sodium, false);
		toggle("skipGlErrorChecks", "Fast chunk uploads", "Skips OpenGL error checks around chunk mesh uploads.", true, false);
		slider("uploadBudgetMicros", "Chunk upload time budget", 0, 5000, 50, " µs", "Vanilla",
				"Limits time spent uploading finished chunk meshes each frame. Vanilla uploads every ready mesh immediately.", !sodium);
		slider("uploadBudgetKB", "Chunk upload byte budget", 0, 8192, 128, " KiB", "Unlimited",
				"Limits arena vertex uploads per frame while the chunk arena and time budget are enabled.", !sodium);
		toggle("chunkArena", "Chunk memory arena", "Experimental. Stores chunk meshes in shared GPU buffers.", !sodium, true);
		slider("chunkArenaMaxPages", "Chunk arena page limit", 1, 32, 1, "", "",
				"Each page can use 64 MiB of VRAM. Restart to apply changes to an active arena.", !sodium);
		toggle("gpuOcclusionCulling", "GPU chunk culling", "Experimental. Uses terrain depth to hide occluded sections when the camera is still. Requires OpenGL 4.5.", !sodium, false);
		toggle("blockEntityBaking", "Bake closed chests", "Draws closed chests as part of the chunk mesh.", !sodium, true);
	}

	private void addPerformanceOptions() {
		Button recording = Button.builder(Component.literal("Apply"), button -> {
			settings.applyUnsavedChanges();
			RecordingPreset.apply(options);
			refreshOptions();
		}).build();
		recording.setTooltip(Tooltip.create(Component.literal(
				"Sets render distance to 8 and simulation to 5. Reduces particles, disables clouds, entity shadows, texture filtering and VSync, and uncaps FPS. Keeps your resolution.")));
		settings.addRow(recording, "Recording preset");
		toggle("bulkModelVertices", "Fast entity model writes", "Batches model vertex writes while retaining full model detail. Inactive with custom model renderers.",
				!sodium && !Maxful.isLoaded("iris") && !Maxful.isLoaded("canvas") && !Maxful.isLoaded("entity_model_features"), false);
		toggle("entityCulling", "Entity culling", "Skips entities that are too far away or hidden behind blocks.", true, false);
		slider("entityCullDistance", "Entity cull distance", 16, 256, 1, " blocks", "",
				"Sets Maxful’s distance limit for rendering entities.", true);
		toggle("blockEntityCulling", "Block entity culling", "Skips block entities that are too far away or hidden behind blocks.", true, false);
		slider("blockEntityCullDistance", "Block entity cull distance", 16, 256, 1, " blocks", "",
				"Sets Maxful’s distance limit for rendering block entities.", true);
		toggle("chestFrustumCulling", "Chest frustum culling", "Skips chests outside the camera view.", !Maxful.isLoaded("entity_model_features"), false);
		toggle("particleBatchCulling", "Particle batch culling", "Checks visibility for large particle groups on a worker thread.", true, false);
		slider("particleRenderDistance", "Particle render distance", 0, 128, 8, " blocks", "Unlimited",
				"Limits how far away quad particles are drawn. Useful in scenes with dense effects.", true);
		slider("playerRenderDistance", "Player render distance", 0, 128, 8, " blocks", "Unlimited",
				"Limits how far away remote players are drawn. Local, glowing, and camera entities keep their usual behavior.", true);
		toggle("skipEmptyOutlineComposite", "Skip empty outline pass", "Skips blending the outline texture when no outlines were drawn. Disable if a mod draws directly to the outline texture.", true, false);
		toggle("skipRedundantFrameClears", "Skip redundant frame clears", "Skips duplicate world and empty outline texture clears. Disable if a renderer mod requires the original clears.", true, false);
		toggle("occlusionCulling", "Entity occlusion culling", "Checks whether blocks hide entities and block entities. Requires the corresponding culling option.", true, false);
		String backend = config.computeBackend != null && BACKENDS.contains(config.computeBackend) ? config.computeBackend : "auto";
		CycleButton<String> compute = CycleButton.<String>builder(value -> Component.literal(switch (value) {
			case "auto" -> "Auto";
			case "cpu" -> "CPU";
			case "secondary" -> "Second GPU";
			default -> "Game GPU";
		}), backend).withValues(BACKENDS)
				.withTooltip(value -> Tooltip.create(Component.literal("Auto uses a second Vulkan-capable GPU when available and falls back to the CPU.")))
				.create(0, 0, settings.controlWidth(), BUTTON_HEIGHT,
						Component.literal("Occlusion compute device"), (button, value) -> setConfig("computeBackend", value, false));
		settings.addRow(compute, "Occlusion compute device");
	}

	private void addVanilla(OptionInstance<?>... instances) {
		for (OptionInstance<?> instance : instances) settings.addOption(instance);
	}

	private OptionInstance<Integer> fullscreenResolution() {
		Window window = minecraft.getWindow();
		Monitor monitor = window.findBestMonitor();
		int count = monitor == null ? 0 : monitor.getModeCount();
		int current = count == 0 ? -1 : window.getPreferredFullscreenVideoMode().map(monitor::getVideoModeIndex).orElse(-1);
		current = Math.max(-1, Math.min(current, count - 1));
		return new OptionInstance<>("options.fullscreen.resolution", OptionInstance.noTooltip(), (caption, index) -> {
			if (count == 0) return Component.translatable("options.fullscreen.unavailable");
			if (index == -1) return Options.genericValueLabel(caption, Component.translatable("options.fullscreen.current"));
			VideoMode mode = monitor.getMode(index);
			int bits = mode.getRedBits() + mode.getGreenBits() + mode.getBlueBits();
			return Options.genericValueLabel(caption, Component.translatable("options.fullscreen.entry",
					mode.getWidth(), mode.getHeight(), mode.getRefreshRate(), bits));
		}, new OptionInstance.IntRange(-1, count - 1), current,
				index -> window.setPreferredFullscreenVideoMode(index == -1 ? Optional.empty() : Optional.of(monitor.getMode(index))));
	}

	private void toggle(String key, String label, String description, boolean available, boolean rebuild) {
		String reason = key.equals("chestFrustumCulling") ? "Entity Model Features is active." : "Sodium manages chunk rendering.";
		Tooltip tooltip = optionTooltip(description, available, reason);
		CycleButton<Boolean> control = CycleButton.onOffBuilder(Boolean.parseBoolean(config.get(key)))
				.withTooltip(value -> tooltip)
				.create(0, 0, settings.controlWidth(), BUTTON_HEIGHT, Component.literal(label),
						(button, value) -> setConfig(key, value.toString(), rebuild));
		control.active = available;
		settings.addRow(control, label);
	}

	private void slider(String key, String label, int min, int max, int step, String unit, String zero,
						String description, boolean available) {
		int current = Integer.parseInt(config.get(key));
		int lower = Math.min(min, current);
		int upper = Math.max(max, current);
		AbstractSliderButton control = new AbstractSliderButton(0, 0, settings.controlWidth(), BUTTON_HEIGHT,
				sliderLabel(label, current, unit, zero), (current - (double) lower) / (upper - (double) lower)) {
			private int currentValue() {
				double raw = lower + value * (upper - (double) lower);
				long stepped = min + step * Math.round((raw - min) / step);
				return Math.clamp(stepped, lower, upper);
			}

			@Override
			protected void updateMessage() {
				setMessage(sliderLabel(label, currentValue(), unit, zero));
			}

			@Override
			protected void applyValue() {
				setConfig(key, Integer.toString(currentValue()), false);
			}
		};
		control.active = available;
		control.setTooltip(optionTooltip(description, available, "Sodium manages chunk rendering."));
		settings.addRow(control, label);
	}

	private static Component sliderLabel(String label, int value, String unit, String zero) {
		return Options.genericValueLabel(Component.literal(label),
				Component.literal(value == 0 && !zero.isEmpty() ? zero : value + unit));
	}

	private static Tooltip optionTooltip(String description, boolean available, String reason) {
		return Tooltip.create(Component.literal(available ? description : reason + "\n" + description));
	}

	private void setConfig(String key, String value, boolean rebuild) {
		if (value.equals(config.get(key))) return;
		config.set(key, value);
		configChanged = true;
		rebuildChunks |= rebuild;
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (minecraft.level == null) super.renderBackground(graphics, mouseX, mouseY, partialTick);
		else graphics.fill(0, 0, width, height, 0x47000000);
		if (sidebar) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, BRAND, panelLeft, 12, 0, 0, navigationWidth, 60,
					420, 215, 420, 215);
		} else {
			graphics.blit(RenderPipelines.GUI_TEXTURED, BRAND, panelLeft, 40, 0, 58, 68, 16, 420, 99, 420, 215);
		}
		int searchLeft = search.getX() - 8;
		graphics.fill(searchLeft, 12, panelRight, 40, SettingsWidgets.PANEL);
		graphics.fill(searchLeft, 39, panelRight, 40, search.isFocused() ? SettingsWidgets.ACCENT : SettingsWidgets.LINE);
		if (!query.isBlank()) {
			graphics.drawString(font, Component.literal("Search results"),
				sidebar ? searchLeft + 1 : panelLeft + 76, sidebar ? 43 : 48, SettingsWidgets.MUTED, false);
		}
	}

	@Override
	public void removed() {
		super.removed();
		if (configChanged) {
			Maxful.saveConfig();
			if (rebuildChunks && minecraft.level != null) minecraft.levelRenderer.allChanged();
			configChanged = false;
			rebuildChunks = false;
		}
	}

	private final class MenuButton extends Button {
		private boolean selected;
		private final boolean primary;

		MenuButton(int x, int y, int width, Component label, boolean primary, Runnable action) {
			super(x, y, width, BUTTON_HEIGHT, label, button -> action.run(), DEFAULT_NARRATION);
			this.primary = primary;
			if (font.width(label) > width - 8) setTooltip(Tooltip.create(label));
		}

		@Override
		protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			MenuAppearance.drawButton(this, graphics, primary, selected, sidebar && !primary);
		}
	}
}
