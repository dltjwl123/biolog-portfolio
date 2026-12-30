package com.biolog.biologserver.admin.controller;

import com.biolog.biologserver.admin.service.AdminUserService;
import com.biolog.biologserver.admin.config.AdminSecurityFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {
    private final AdminUserService users;
    public AdminUserController(AdminUserService users) { this.users = users; }
    public record Block(@NotBlank @Size(max=500) String reason, @NotNull @Min(1) @Max(36500) Integer days) {}
    public record Deletion(@NotBlank @Size(max=20) String nickname, @NotBlank @Size(max=500) String reason) {}

    @GetMapping public AdminUserService.UserPage list(@RequestParam(defaultValue="") String search,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="30") int size) {
        return users.list(search, page, size);
    }
    @GetMapping("/{userId}") public AdminUserService.UserDetail find(@PathVariable int userId) { return users.find(userId); }
    @GetMapping("/{userId}/sanctions") public java.util.List<AdminUserService.Sanction> sanctions(@PathVariable int userId) {
        return users.sanctions(userId);
    }
    @PostMapping("/{userId}/block") public AdminUserService.UserDetail block(@PathVariable int userId,
            @Valid @RequestBody Block body, HttpServletRequest request) {
        return users.block(userId, true, actor(request), body.reason(), body.days());
    }
    @PostMapping("/{userId}/unblock") public AdminUserService.UserDetail unblock(@PathVariable int userId,
            HttpServletRequest request) {
        return users.block(userId, false, actor(request), null);
    }
    @PostMapping("/{userId}/deletion-requests") public AdminUserService.DeletionResult delete(@PathVariable int userId,
            @Valid @RequestBody Deletion body, HttpServletRequest request) {
        return users.delete(userId, body.nickname(), actor(request), body.reason());
    }
    private String actor(HttpServletRequest request) { return "admin:" + AdminSecurityFilter.requireAdmin(request).id(); }
}
