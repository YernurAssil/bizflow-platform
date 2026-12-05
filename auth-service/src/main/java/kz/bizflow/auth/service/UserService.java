package kz.bizflow.auth.service;

import kz.bizflow.auth.domain.Role;
import kz.bizflow.auth.domain.User;
import kz.bizflow.auth.repository.RoleRepository;
import kz.bizflow.auth.repository.UserRepository;
import kz.bizflow.auth.web.AuthDtos.CreateUserRequest;
import kz.bizflow.auth.web.AuthDtos.RoleDto;
import kz.bizflow.auth.web.AuthDtos.UpdateUserRequest;
import kz.bizflow.auth.web.AuthDtos.UserDto;
import kz.bizflow.common.security.CurrentUser;
import kz.bizflow.common.security.Permissions;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.common.web.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Администрирование пользователей и ролей. */
@Service
public class UserService {

    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;

    public UserService(UserRepository users, RoleRepository roles, PasswordEncoder passwordEncoder,
                       PasswordPolicy passwordPolicy) {
        this.users = users;
        this.roles = roles;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserDto> search(String q, Pageable pageable) {
        return PageResponse.of(users.search(q == null ? "" : q.trim(), pageable), UserDto::from);
    }

    @Transactional
    public UserDto create(CreateUserRequest req) {
        if (users.existsByUsernameIgnoreCase(req.username())) {
            throw ApiException.conflict("USERNAME_TAKEN", "Логин уже занят");
        }
        passwordPolicy.validate(req.username(), req.password());
        User u = new User();
        u.setUsername(req.username().toLowerCase());
        u.setPasswordHash(passwordEncoder.encode(req.password()));
        u.setFullName(req.fullName());
        u.setEmail(req.email());
        u.setPosition(req.position());
        u.setRoles(resolveRoles(req.roles()));
        return UserDto.from(users.save(u));
    }

    @Transactional
    public UserDto update(Long id, UpdateUserRequest req) {
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("Пользователь", id));
        if (Objects.equals(id, CurrentUser.id()) && (!req.active() || !req.roles().contains("ADMIN")
                && u.roleCodes().contains("ADMIN"))) {
            throw ApiException.business("SELF_LOCKOUT", "Нельзя отключить себя или снять с себя роль администратора");
        }
        u.setFullName(req.fullName());
        u.setEmail(req.email());
        u.setPosition(req.position());
        u.setActive(req.active());
        u.setRoles(resolveRoles(req.roles()));
        return UserDto.from(u);
    }

    @Transactional
    public void resetPassword(Long id, String newPassword) {
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("Пользователь", id));
        passwordPolicy.validate(u.getUsername(), newPassword);
        u.setPasswordHash(passwordEncoder.encode(newPassword));
        u.setLockedUntil(null);
        u.setFailedAttempts(0);
    }

    @Transactional
    public void unlock(Long id) {
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("Пользователь", id));
        u.setLockedUntil(null);
        u.setFailedAttempts(0);
    }

    @Transactional(readOnly = true)
    public List<RoleDto> roles() {
        return roles.findAll().stream().map(RoleDto::from).toList();
    }

    @Transactional
    public RoleDto updateRolePermissions(Long roleId, Set<String> permissions) {
        Role role = roles.findById(roleId).orElseThrow(() -> ApiException.notFound("Роль", roleId));
        for (String p : permissions) {
            if (!Permissions.ALL.contains(p)) {
                throw ApiException.badRequest("Неизвестное разрешение: " + p);
            }
        }
        if ("ADMIN".equals(role.getCode()) && !permissions.contains(Permissions.USER_ADMIN)) {
            throw ApiException.business("ADMIN_LOCKOUT", "У роли ADMIN нельзя отнять USER_ADMIN");
        }
        role.setPermissions(new HashSet<>(permissions));
        return RoleDto.from(role);
    }

    private Set<Role> resolveRoles(Set<String> codes) {
        List<Role> found = roles.findByCodeIn(codes);
        if (found.size() != codes.size()) {
            throw ApiException.badRequest("Указаны несуществующие роли");
        }
        return new HashSet<>(found);
    }
}
