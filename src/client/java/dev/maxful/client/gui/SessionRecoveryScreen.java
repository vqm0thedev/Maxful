package dev.maxful.client.gui;

import dev.maxful.Maxful;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class SessionRecoveryScreen extends Screen {
	private static final String AUTH_ME_PAGE = "https://modrinth.com/mod/auth-me";
	private final Screen back;
	private boolean providerFailed;

	public SessionRecoveryScreen(Screen back) {
		super(Component.translatable("maxful.session.title"));
		this.back = back;
	}

	@Override
	protected void init() {
		boolean available = Maxful.isLoaded("authme") && !providerFailed;
		int buttonWidth = Math.min(224, width - 32);
		int buttonX = (width - buttonWidth) / 2;
		int buttonY = height / 2 + 23;
		String message = available ? "maxful.session.description" : "maxful.session.install_description";
		MultiLineTextWidget detail = new MultiLineTextWidget(Component.translatable(message), font)
				.setMaxWidth(Math.min(300, width - 32)).setCentered(true);
		detail.setPosition((width - detail.getWidth()) / 2, buttonY - detail.getHeight() - 13);
		addRenderableOnly(detail);
		if (available) {
			addRenderableWidget(Button.builder(Component.translatable("maxful.session.sign_in"), button -> openSignIn())
					.bounds(buttonX, buttonY, buttonWidth, 20).build());
		} else {
			addRenderableWidget(Button.builder(Component.translatable("maxful.session.get_provider"),
					ConfirmLinkScreen.confirmLink(this, AUTH_ME_PAGE)).bounds(buttonX, buttonY, buttonWidth, 20).build());
		}
		addRenderableWidget(Button.builder(Component.translatable("gui.back"), button -> onClose())
				.bounds(buttonX, buttonY + 25, buttonWidth, 20).build());
	}

	private void openSignIn() {
		// Auth Me owns the Microsoft sign-in flow and updates Minecraft's session after success.
		String api = "me.axieum.mcmod.authme.api.";
		try {
			Class<?> settings = Class.forName(api + "Config$LoginMethods$Microsoft");
			Screen signIn;
			if (Boolean.TRUE.equals(settings.getMethod("isDefaults").invoke(null))) {
				Class<?> microsoft = Class.forName(api + "gui.screen.MicrosoftAuthScreen");
				signIn = (Screen) microsoft.getConstructor(Screen.class, Screen.class, boolean.class)
						.newInstance(this, back, false);
			} else {
				Class<?> methods = Class.forName(api + "gui.screen.AuthMethodScreen");
				signIn = (Screen) methods.getConstructor(Screen.class).newInstance(back);
			}
			minecraft.setScreen(signIn);
		} catch (ReflectiveOperationException | LinkageError e) {
			Maxful.LOG.warn("Could not open Auth Me's Microsoft sign-in screen", e);
			providerFailed = true;
			rebuildWidgets();
		}
	}

	@Override
	public void render(GuiGraphics graphics, int x, int y, float delta) {
		super.render(graphics, x, y, delta);
		graphics.drawCenteredString(font, MenuAppearance.titleText(title), width / 2, height / 2 - 45, 0xFFF3F3F3);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(back);
	}
}
