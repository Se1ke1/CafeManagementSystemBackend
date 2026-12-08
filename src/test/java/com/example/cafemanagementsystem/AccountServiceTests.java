package com.example.cafemanagementsystem;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import com.example.cafemanagementsystem.domains.users.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:account-tests;MODE=MySQL;NON_KEYWORDS=USER")
@ActiveProfiles("local")
class AccountServiceTests {
    @Autowired AccountService accounts;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;

    @Test
    void employeeLoginReturnsTheUuidOfAnExistingBinaryAccount() {
        jdbc.update("""
                insert into `user` (id, username, active_username, password, name, role, state, created_at, updated_at)
                values (X'0123456789ABCDEF8123456789ABCDEF', 'binary-staff', 'binary-staff', ?,
                        'Barista', 'EMPLOYEE', true, current_timestamp, current_timestamp)
                """, encoder.encode("fixture-password"));

        User employee = accounts.authenticate("binary-staff", "fixture-password", Role.EMPLOYEE);

        assertThat(Account.from(employee).id()).isEqualTo("01234567-89ab-cdef-8123-456789abcdef");
    }

    @Test
    void loginChecksPasswordAndRoleWithoutStoringTheRawPassword() {
        User user = accounts.create(" member ", " password ", " Member ", Role.USER);

        assertThat(jdbc.queryForObject("select octet_length(id) from `user` where username = ?", Integer.class, "member"))
                .isEqualTo(16);
        assertThat(user.getUsername()).isEqualTo("member");
        assertThat(user.getName()).isEqualTo("Member");
        assertThat(jdbc.queryForObject("select password from `user` where username = ?", String.class, "member"))
                .isNotEqualTo(" password ");
        assertThat(accounts.authenticate("member", " password ", Role.USER).getId()).isEqualTo(user.getId());
        assertStatus(INVALID_CREDENTIALS, () -> accounts.authenticate("member", "password", Role.USER));
        assertStatus(INVALID_CREDENTIALS, () -> accounts.authenticate("member", " password ", Role.ADMIN));
        assertStatus(INVALID_CREDENTIALS, () -> accounts.authenticate("MEMBER", " password ", Role.USER));
    }

    @Test
    void deletionRetainsTheOriginalAccountAndReleasesItsUsername() {
        User employee = accounts.create("barista", "first", "Barista", Role.EMPLOYEE);
        assertStatus(USERNAME_ALREADY_REGISTERED, () -> accounts.create("barista", "second", "Barista", Role.ADMIN));

        accounts.deleteStaff(employee.getId().toString());

        assertThat(users.findById(employee.getId())).isPresent();
        assertThat(users.findByIdAndStateTrue(employee.getId())).isEmpty();
        assertStatus(INVALID_CREDENTIALS, () -> accounts.authenticate("barista", "first", Role.EMPLOYEE));
        assertStatus(STAFF_ACCOUNT_NOT_FOUND, () -> accounts.updateStaff(employee.getId().toString(), "New", null));
        assertStatus(STAFF_ACCOUNT_NOT_FOUND, () -> accounts.deleteStaff(employee.getId().toString()));
        User replacement = accounts.create("barista", "second", "Supervisor", Role.ADMIN);
        assertThat(replacement.getId()).isNotEqualTo(employee.getId());
        assertThat(accounts.authenticate("barista", "second", Role.ADMIN).getId()).isEqualTo(replacement.getId());
    }

    @Test
    void partialStaffUpdatesPreserveOmittedValuesAndRollbackOnInvalidInput() {
        User admin = accounts.create("supervisor", "old", "Original", Role.ADMIN);
        accounts.updateStaff(admin.getId().toString(), " Updated ", null);
        assertThat(accounts.authenticate("supervisor", "old", Role.ADMIN).getName()).isEqualTo("Updated");

        accounts.updateStaff(admin.getId().toString(), null, "new");
        assertStatus(INVALID_CREDENTIALS, () -> accounts.authenticate("supervisor", "old", Role.ADMIN));
        assertStatus(INVALID_PASSWORD, () -> accounts.updateStaff(admin.getId().toString(), "Uncommitted", " "));
        assertThat(accounts.authenticate("supervisor", "new", Role.ADMIN).getName()).isEqualTo("Updated");
    }

    @Test
    void staffManagementCannotChangeOrDeleteMembers() {
        User member = accounts.create("customer", "password", "Customer", Role.USER);
        assertStatus(STAFF_ACCOUNT_NOT_FOUND, () -> accounts.updateStaff(member.getId().toString(), "Wrong", null));
        assertStatus(STAFF_ACCOUNT_NOT_FOUND, () -> accounts.deleteStaff(member.getId().toString()));
        assertThat(accounts.authenticate("customer", "password", Role.USER).getName()).isEqualTo("Customer");
    }

    @Test
    void passwordsRespectBcryptByteLimitIncludingMultibyteInput() {
        String boundary = "가".repeat(24);
        accounts.create("boundary", boundary, "Boundary", Role.EMPLOYEE);
        assertStatus(INVALID_PASSWORD, () -> accounts.create("long", boundary + "x", "Long", Role.EMPLOYEE));
        assertStatus(INVALID_CREDENTIALS, () -> accounts.authenticate("boundary", boundary + "x", Role.EMPLOYEE));
        assertThat(accounts.authenticate("boundary", boundary, Role.EMPLOYEE).getUsername()).isEqualTo("boundary");
    }

    @Test
    void guestCannotBecomeAPersistedAccount() {
        assertStatus(ACCOUNT_ROLE_REQUIRED, () -> accounts.create("guest", "password", "Guest", Role.GUEST));
    }

    @Test
    void invalidRegistrationFieldsReportTheCorrespondingStatus() {
        assertStatus(INVALID_USERNAME, () -> accounts.create(" ", "password", "Name", Role.USER));
        assertStatus(INVALID_DISPLAY_NAME, () -> accounts.create("customer", "password", " ", Role.USER));
    }

    @Test
    void concurrentRegistrationsOfOneUsernameProduceOneAccountAndOneConflict() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Integer> register = () -> {
            ready.countDown();
            start.await();
            try {
                accounts.create("simultaneous", "password", "Employee", Role.EMPLOYEE);
                return 201;
            } catch (BaseException e) {
                assertThat(e.getStatus()).isEqualTo(USERNAME_ALREADY_REGISTERED);
                return e.getStatus().getCode();
            }
        };
        try {
            var first = executor.submit(register);
            var second = executor.submit(register);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(java.util.List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private void assertStatus(BaseExceptionStatus status, Runnable action) {
        assertThatExceptionOfType(BaseException.class).isThrownBy(action::run)
                .satisfies(e -> assertThat(e.getStatus()).isEqualTo(status));
    }
}
