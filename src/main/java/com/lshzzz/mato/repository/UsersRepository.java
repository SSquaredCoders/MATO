package com.lshzzz.mato.repository;

import com.lshzzz.mato.model.users.Users;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface UsersRepository extends JpaRepository<Users, Long>, JpaSpecificationExecutor<Users> {

    Optional<Users> findByUserIdAndDeletedAtIsNull(String userId);

    boolean existsByUserId(String userId);
}
