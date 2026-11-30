package com.example.bank.account;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface AccountRepository extends JpaRepository<Account, Long> {

    /**
     * Derived query: same as findById, but with a row lock (SELECT ... FOR UPDATE) held until the
     * transaction ends. Spring Data ignores the words between "find" and "By", so "WithLock" is only
     * there to make the name readable; the @Lock annotation is what adds the lock.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Account> findWithLockById(Long id);
}
