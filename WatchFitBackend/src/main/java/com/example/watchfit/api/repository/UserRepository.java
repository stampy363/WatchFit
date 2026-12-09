package com.example.watchfit.api.repository;

import com.example.watchfit.api.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, Long> {
    Optional<UserEntity> findByEmail(String email);
    Optional<UserEntity> findByProfileId(String profileId);
    boolean existsByEmail(String email);
}
