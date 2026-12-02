package com.kdmm.secretsanta.config;

import jakarta.validation.MessageInterpolator;
import org.hibernate.validator.messageinterpolation.ResourceBundleMessageInterpolator;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.validation.beanvalidation.MessageSourceResourceBundleLocator;

/**
 * Bean Validation resolves annotation messages such as
 * {@code {validation.game.password.size}} through the application messages.
 *
 * Hibernate Validator defaults to Locale.getDefault(). That would ignore the
 * Accept-Language header, so the interpolator always uses the request locale.
 */
@Configuration
public class ValidationConfig {

    @Bean
    public LocalValidatorFactoryBean defaultValidator(MessageSource messageSource) {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.setValidationMessageSource(messageSource);
        validator.setMessageInterpolator(new RequestLocaleMessageInterpolator(
                new ResourceBundleMessageInterpolator(
                        new MessageSourceResourceBundleLocator(messageSource))));
        return validator;
    }

    private static final class RequestLocaleMessageInterpolator implements MessageInterpolator {

        private final MessageInterpolator delegate;

        private RequestLocaleMessageInterpolator(MessageInterpolator delegate) {
            this.delegate = delegate;
        }

        @Override
        public String interpolate(String messageTemplate, Context context) {
            return delegate.interpolate(
                    messageTemplate, context, LocaleContextHolder.getLocale());
        }

        @Override
        public String interpolate(String messageTemplate, Context context, java.util.Locale locale) {
            // Ignore the caller's locale: the request locale is authoritative.
            return delegate.interpolate(
                    messageTemplate, context, LocaleContextHolder.getLocale());
        }
    }
}
