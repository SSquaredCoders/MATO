package com.lshzzz.mato.service.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.lshzzz.mato.model.users.Role;
import com.lshzzz.mato.model.users.Users;
import com.lshzzz.mato.repository.UsersRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@Tag("mysql")
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:tc:mysql:8.0.44:///admin_upgrade?TC_INITSCRIPT=mysql/pre-admin-schema.sql",
    "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver"
})
class AdminSchemaMySqlTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UsersRepository users;

    @Test
    void upgradesExistingUsersAndPersistsAdminAfterExplicitEnumMigration() throws Exception {
        Users existing = users.findByUserIdAndDeletedAtIsNull("existing-user").orElseThrow();
        assertThat(existing.getRole()).isEqualTo(Role.USER);
        assertThat(existing.getBannedAt()).isNull();
        assertThat(existing.getSignupIp()).isNull();
        assertThat(jdbc.queryForObject("""
            select count(*) from information_schema.columns
            where table_schema = database() and table_name = 'users'
              and column_name in ('banned_at', 'ban_reason', 'signup_ip', 'last_login_ip', 'last_login_at')
              and is_nullable = 'YES'
            """, Integer.class)).isEqualTo(5);

        jdbc.execute(Files.readString(Path.of("scripts", "migrate-admin-role.sql")));
        assertThat(jdbc.queryForObject("""
            select column_type from information_schema.columns
            where table_schema = database() and table_name = 'users' and column_name = 'role'
            """, String.class)).contains("'USER'", "'ADMIN'");
        jdbc.update("update users set role = 'ADMIN' where user_id = 'existing-user'");
        assertThat(users.findByUserIdAndDeletedAtIsNull("existing-user").orElseThrow().getRole())
            .isEqualTo(Role.ADMIN);

        Users admin = users.saveAndFlush(Users.builder().userId("new-admin").nickname("NewAdmin")
            .password("not-a-login-credential").role(Role.ADMIN).build());
        assertThat(users.findById(admin.getId()).orElseThrow().getRole()).isEqualTo(Role.ADMIN);
        assertThat(users.count()).isEqualTo(2);
    }
}
