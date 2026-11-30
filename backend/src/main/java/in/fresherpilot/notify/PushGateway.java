package in.fresherpilot.notify;

/** Web Push delivery. Disabled when VAPID keys aren't configured (then only email digests work). */
public interface PushGateway {

	enum Result {

		SENT, GONE, FAILED

	}

	record Subscription(String endpoint, String p256dh, String auth) {
	}

	boolean available();

	/** VAPID public key (base64url) the browser needs as applicationServerKey; null when disabled. */
	String publicKey();

	Result send(Subscription sub, String jsonPayload);

	class Disabled implements PushGateway {

		@Override
		public boolean available() {
			return false;
		}

		@Override
		public String publicKey() {
			return null;
		}

		@Override
		public Result send(Subscription sub, String jsonPayload) {
			return Result.FAILED;
		}

	}

}
