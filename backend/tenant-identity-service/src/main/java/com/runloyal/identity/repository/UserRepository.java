package com.runloyal.identity.repository;

import com.runloyal.identity.domain.UserEntity;
import com.runloyal.identity.domain.UserStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {
    @EntityGraph(attributePaths = "tenant")
    Optional<UserEntity> findByOktaSubjectAndStatus(String oktaSubject, UserStatus status);
}
