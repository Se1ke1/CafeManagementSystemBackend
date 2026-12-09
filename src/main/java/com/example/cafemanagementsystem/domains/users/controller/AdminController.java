package com.example.cafemanagementsystem.domains.users.controller;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.AccountPage;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.StaffRegistration;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.StaffUpdate;
import com.example.cafemanagementsystem.domains.users.service.AccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/app/admin/accounts")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {
    private final AccountService accounts;

    @GetMapping
    public BaseResponse<AccountPage> list(@RequestParam(required = false) Role role,
                                          @RequestParam(required = false) String cursor,
                                          @RequestParam(defaultValue = "20") int limit) {
        return BaseResponse.success(accounts.listStaff(role, cursor, limit));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BaseResponse<Account> register(@RequestBody StaffRegistration request) {
        if (request.role() == null || !request.role().isStaff()) {
            throw new BaseException(BaseExceptionStatus.STAFF_ROLE_REQUIRED);
        }
        var user = accounts.create(request.id(), request.password(), request.name(), request.role());
        return BaseResponse.success(Account.from(user));
    }

    @PatchMapping("/{id}")
    public BaseResponse<Account> update(@PathVariable String id, @RequestBody StaffUpdate request) {
        var user = accounts.updateStaff(id, request.name(), request.password());
        return BaseResponse.success(Account.from(user));
    }

    @DeleteMapping("/{id}")
    public BaseResponse<Void> delete(@PathVariable String id) {
        accounts.deleteStaff(id);
        return BaseResponse.success(null);
    }
}
