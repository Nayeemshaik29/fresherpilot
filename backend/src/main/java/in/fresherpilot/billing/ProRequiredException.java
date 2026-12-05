package in.fresherpilot.billing;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** 402: the app shows the Pro offer. */
public class ProRequiredException extends ErrorResponseException {

	public ProRequiredException(String detail) {
		super(HttpStatus.PAYMENT_REQUIRED);
		setDetail(detail);
		getBody().setProperty("code", "pro_required");
	}

}
