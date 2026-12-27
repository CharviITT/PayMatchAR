package com.paymatch.ar.repository;

import com.paymatch.ar.model.User;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link User} accounts.
 */
public interface UserRepository {

    User save(User user);

    Optional<User> findByEmail(String email);

    Optional<User> findById(Long userId);

    List<User> findAll();

    void updateActiveStatus(Long userId, boolean active);

    void updatePassword(Long userId, String passwordHash);

    long count();
}
