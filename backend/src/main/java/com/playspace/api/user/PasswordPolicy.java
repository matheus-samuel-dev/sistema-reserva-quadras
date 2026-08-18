package com.playspace.api.user;

import com.playspace.api.common.BusinessException;
import com.playspace.api.settings.PlatformSettingsRepository;
import org.springframework.stereotype.Component;

@Component
public class PasswordPolicy {
    private final PlatformSettingsRepository settings;

    public PasswordPolicy(PlatformSettingsRepository settings) {
        this.settings = settings;
    }

    public void validate(String password) {
        var policy = settings.findFirstByOrderByIdAsc().orElse(null);
        var minimumLength = policy == null ? 8 : policy.getMinimumPasswordLength();
        var requireStrongPassword = policy == null || policy.isRequireStrongPassword();
        if (password == null || password.length() < minimumLength) {
            throw new BusinessException("A senha deve ter ao menos " + minimumLength + " caracteres.");
        }
        if (requireStrongPassword && (!password.matches(".*[A-Z].*")
                || !password.matches(".*[a-z].*")
                || !password.matches(".*\\d.*")
                || !password.matches(".*[^A-Za-z0-9].*"))) {
            throw new BusinessException("A senha deve conter letra maiúscula, letra minúscula, número e símbolo.");
        }
    }

    public void validateConfirmation(String password, String confirmation) {
        validate(password);
        if (!password.equals(confirmation)) {
            throw new BusinessException("A confirmação da senha não confere.");
        }
    }
}
