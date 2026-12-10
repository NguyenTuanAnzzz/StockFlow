package com.stockflow.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

/** T007: ràng buộc ở tầng database (data-model.md). */
class SchemaConstraintsTest extends IntegrationTestBase {

    private long insertUser(String email, String role) {
        return jdbc.queryForObject("""
                insert into app_user (email, password_hash, full_name, role)
                values (?, 'x', 'Test', ?) returning id
                """, Long.class, email, role);
    }

    @Test
    void databaseRejectsSecondAdmin() {
        assertThat(jdbc.queryForObject("select count(*) from app_user where role = 'ADMIN'", Integer.class))
                .isEqualTo(1);

        assertThatThrownBy(() -> insertUser(uniqueEmail("second-admin"), "ADMIN"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void databaseRejectsDuplicateEmail() {
        String email = uniqueEmail("dup");
        insertUser(email, "STAFF");

        assertThatThrownBy(() -> insertUser(email, "MANAGER"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void databaseRejectsEmailThatIsNotNormalized() {
        assertThatThrownBy(() -> insertUser(uniqueEmail("Upper").toUpperCase(), "STAFF"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertUser(" " + uniqueEmail("space"), "STAFF"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void databaseRejectsUnknownRoleAndStatus() {
        assertThatThrownBy(() -> insertUser(uniqueEmail("role"), "OWNER"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("""
                insert into app_user (email, password_hash, full_name, role, status)
                values (?, 'x', 'Test', 'STAFF', 'DELETED')
                """, uniqueEmail("status")))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void securityEventIsAppendOnly() {
        long id = jdbc.queryForObject("""
                insert into security_event (type, target_email) values ('LOGIN_FAILED', 'x@test.local')
                returning id
                """, Long.class);

        assertThatThrownBy(() -> jdbc.update("update security_event set detail = 'sửa' where id = ?", id))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("delete from security_event where id = ?", id))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.execute("truncate security_event"))
                .isInstanceOf(DataAccessException.class);

        assertThat(jdbc.queryForObject("select count(*) from security_event where id = ?", Integer.class, id))
                .isEqualTo(1);
    }
}
