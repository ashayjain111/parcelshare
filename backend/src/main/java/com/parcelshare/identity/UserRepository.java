package com.parcelshare.identity;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByEmailIgnoreCase(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where lower(u.email) = lower(:email)")
    Optional<AppUser> findForVerification(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AppUser> findByVerifyToken(String token);

    Optional<AppUser> findByResetTokenHash(String hash);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByIdentityRefAndIdNot(String identityRef, Long id);

    List<AppUser> findByTravellerVerification(AppUser.Verification v);
}
