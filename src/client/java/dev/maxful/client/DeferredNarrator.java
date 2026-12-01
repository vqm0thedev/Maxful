package dev.maxful.client;

import com.mojang.text2speech.Narrator;

/** The native narrator starts on first use or when the player checks its availability. */
public final class DeferredNarrator implements Narrator {
	private Narrator delegate;

	private Narrator get() {
		if (delegate == null) delegate = Narrator.getNarrator();
		return delegate;
	}

	@Override
	public void say(String message, boolean interrupt, float volume) {
		get().say(message, interrupt, volume);
	}

	@Override
	public boolean active() {
		return get().active();
	}

	@Override
	public void clear() {
		if (delegate != null) delegate.clear();
	}

	@Override
	public void destroy() {
		if (delegate != null) delegate.destroy();
	}
}
