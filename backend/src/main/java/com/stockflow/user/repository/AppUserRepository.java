package com.stockflow.user.repository;

import com.stockflow.user.domain.AppUser;
import com.stockflow.user.domain.Role;
import jakarta.persistence.LockModeType;
import com.stockflow.common.persistence.UserRef;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppUserRepository extends JpaRepository<AppUser, Long>, JpaSpecificationExecutor<AppUser> {

    boolean existsByEmail(String normalizedEmail);

    /** @param normalizedEmail email đã qua EmailNormalizer */
    Optional<AppUser> findByEmail(String normalizedEmail);

    /** Khóa dòng (SELECT ... FOR UPDATE) để hai lần đăng nhập song song không đếm sai (research R6). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.email = :email")
    Optional<AppUser> findForUpdateByEmail(@Param("email") String normalizedEmail);

    Optional<AppUser> findFirstByRole(Role role);

    long countByRole(Role role);

    boolean existsByRole(Role role);

    /** Họ tên của nhiều người trong một truy vấn, cho createdBy/updatedBy (tránh N+1). */
    @Query("select new com.stockflow.common.persistence.UserRef(u.id, u.fullName) from AppUser u where u.id in :ids")
    List<UserRef> findRefsByIdIn(@Param("ids") Collection<Long> ids);
}
