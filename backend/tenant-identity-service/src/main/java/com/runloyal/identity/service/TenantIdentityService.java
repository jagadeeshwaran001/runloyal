package com.runloyal.identity.service;

import com.runloyal.common.security.TenantIdentityPort;
import com.runloyal.common.security.TenantPrincipal;
import com.runloyal.identity.domain.UserEntity;
import com.runloyal.identity.domain.UserStatus;
import com.runloyal.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class TenantIdentityService implements TenantIdentityPort {

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<TenantPrincipal> resolveByOktaSubject(String oktaSubject) {
        return userRepository.findByOktaSubjectAndStatus(oktaSubject, UserStatus.ACTIVE)
                .map(this::toPrincipal);
    }

    private TenantPrincipal toPrincipal(UserEntity user) {
        return new TenantPrincipal(
                user.getId(),
                user.getTenant().getId(),
                user.getTenant().getName(),
                user.getOktaSubject(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                ZoneId.of(user.getTenant().getTimezone())
        );
    }
}
