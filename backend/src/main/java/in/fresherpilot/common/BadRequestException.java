package in.fresherpilot.common;

/** A user-facing 400 whose message is safe to show in the UI. */
public class BadRequestException extends RuntimeException {

	private final String code;

	public BadRequestException(String code, String message) {
		super(message);
		this.code = code;
	}

	public String getCode() {
		return code;
	}

}
