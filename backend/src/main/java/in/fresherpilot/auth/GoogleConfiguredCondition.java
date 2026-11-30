package in.fresherpilot.auth;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

class GoogleConfiguredCondition implements Condition {

	@Override
	public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
		var env = context.getEnvironment();
		return StringUtils.hasText(env.getProperty("app.auth.google.client-id"))
				&& StringUtils.hasText(env.getProperty("app.auth.google.client-secret"));
	}

}
