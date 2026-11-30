package in.fresherpilot.tracker;

/** Kanban columns, in pipeline order. REJECTED is terminal and can follow any stage except OFFER. */
public enum Stage {

	SAVED, APPLIED, ASSESSMENT, INTERVIEW, OFFER, REJECTED;

	/** May an automatic (email-driven) update move a card from {@code this} to {@code next}? Forward only. */
	boolean autoMoveAllowed(Stage next) {
		if (this == next || this == OFFER || this == REJECTED) {
			return false;
		}
		if (next == REJECTED) {
			return true;
		}
		return next.ordinal() > ordinal();
	}

}
