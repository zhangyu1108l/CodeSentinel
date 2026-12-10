package cn.codesentinel.prcontext;

import cn.codesentinel.config.ReviewContextProperties;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;

/**
 * Startup guard of the PrContext credential (REV 3 §11.4).
 *
 * <p>The endpoint has no meaningful unauthenticated mode, so a blank
 * configured token is a hard startup failure, not a warning. The error
 * message never includes the token value.
 */
@Component
public class PrContextTokenConfigurationValidator
        implements InitializingBean {

    private final ReviewContextProperties properties;

    public PrContextTokenConfigurationValidator(
            ReviewContextProperties properties) {
        this.properties = properties;
    }

    @Override
    public void afterPropertiesSet() {
        String token = properties.internalToken();
        if (token == null || token.isBlank()) {
            throw new IllegalStateException(
                    "review.context.internal-token is not configured; "
                            + "PrContext cannot start with an open endpoint");
        }
    }
}
