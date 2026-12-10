package com.stockflow.auth.repository;

import com.stockflow.auth.domain.RefreshToken;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Transactional
    @Modifying
    @Query("delete from RefreshToken t where t.tokenHash = :hash")
    int deleteByTokenHash(@Param("hash") String tokenHash);

    /** Thu hồi mọi phiên của một người (đổi/đặt lại mật khẩu, khóa, đăng xuất mọi thiết bị). */
    @Transactional
    @Modifying
    @Query("delete from RefreshToken t where t.userId = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
