package in.fresherpilot.auth;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import in.fresherpilot.user.AppUser;
import in.fresherpilot.user.UserService;

/**
 * After Google sign-in: upsert the user, mint our JWT, drop the short-lived login session and send the browser
 * back to the PWA with the token in the URL fragment (fragments never reach server logs or Referer headers).
 */
@Component
class OAuth2LoginSuccessHandler implements AuthenticationSuccessHandler {

	private final UserService users;

	private final JwtService jwt;

	private final AuthProperties props;

	OAuth2LoginSuccessHandler(UserService users, JwtService jwt, AuthProperties props) {
		this.users = users;
		this.jwt = jwt;
		this.props = props;
	}

	@Override
	public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
			Authentication authentication) throws IOException {
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.invalidate();
		}
		if (!(authentication.getPrincipal() instanceof OidcUser oidc) || !Boolean.TRUE.equals(oidc.getEmailVerified())) {
			response.sendRedirect(props.frontendUrl() + "/signin?error=unverified_email");
			return;
		}
		AppUser user = users.upsertFromLogin("google:" + oidc.getSubject(), oidc.getEmail(), oidc.getFullName(),
				oidc.getPicture());
		response.sendRedirect(props.frontendUrl() + "/auth/callback#token=" + jwt.issue(user));
	}

}
