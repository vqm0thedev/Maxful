package dev.maxful.client;

/** Tracks whether the outline buffer received a submission since the last world frame. */
public interface OutlineBufferActivity {
	void maxful$resetOutlineActivity();
	boolean maxful$hasOutlineActivity();
}
