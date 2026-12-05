package kz.bizflow.auth.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.bizflow.auth.domain.AuthAudit;
import kz.bizflow.auth.repository.AuthAuditRepository;
import kz.bizflow.auth.service.UserService;
import kz.bizflow.auth.web.AuthDtos.CreateUserRequest;
import kz.bizflow.auth.web.AuthDtos.ResetPasswordRequest;
import kz.bizflow.auth.web.AuthDtos.RoleDto;
import kz.bizflow.auth.web.AuthDtos.UpdateRolePermissionsRequest;
import kz.bizflow.auth.web.AuthDtos.UpdateUserRequest;
import kz.bizflow.auth.web.AuthDtos.UserDto;
import kz.bizflow.common.security.Permissions;
import kz.bizflow.common.web.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Пользователи и роли")
@PreAuthorize("hasAuthority('" + Permissions.USER_ADMIN + "')")
public class UserController {

    private final UserService userService;
    private final AuthAuditRepository auditRepository;

    public UserController(UserService userService, AuthAuditRepository auditRepository) {
        this.userService = userService;
        this.auditRepository = auditRepository;
    }

    @GetMapping("/api/users")
    public PageResponse<UserDto> list(@RequestParam(required = false) String q,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(page, Math.min(size, 100), Sort.by("username"));
        return userService.search(q, pageable);
    }

    @PostMapping("/api/users")
    @ResponseStatus(HttpStatus.CREATED)
    public UserDto create(@Valid @RequestBody CreateUserRequest req) {
        return userService.create(req);
    }

    @PutMapping("/api/users/{id}")
    public UserDto update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest req) {
        return userService.update(id, req);
    }

    @PostMapping("/api/users/{id}/reset-password")
    public ResponseEntity<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest req) {
        userService.resetPassword(id, req.newPassword());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/users/{id}/unlock")
    public ResponseEntity<Void> unlock(@PathVariable Long id) {
        userService.unlock(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/users/audit")
    public PageResponse<AuthAudit> audit(@RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "50") int size) {
        return PageResponse.of(auditRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(page, Math.min(size, 200))),
                a -> a);
    }

    @GetMapping("/api/roles")
    public List<RoleDto> roles() {
        return userService.roles();
    }

    @GetMapping("/api/roles/permissions")
    public List<String> permissions() {
        return Permissions.ALL;
    }

    @PutMapping("/api/roles/{id}/permissions")
    public RoleDto updatePermissions(@PathVariable Long id, @Valid @RequestBody UpdateRolePermissionsRequest req) {
        return userService.updateRolePermissions(id, req.permissions());
    }
}
