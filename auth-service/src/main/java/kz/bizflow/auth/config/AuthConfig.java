package kz.bizflow.auth.config;

import kz.bizflow.auth.domain.User;
import kz.bizflow.auth.repository.RoleRepository;
import kz.bizflow.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.HashSet;
import java.util.List;

@Configuration
public class AuthConfig {

    private static final Logger log = LoggerFactory.getLogger(AuthConfig.class);

    /** BCrypt с фактором стоимости 12 (~250 мс на хеш) — компромисс между стойкостью и скоростью входа. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    /**
     * Создаёт администратора при первом запуске, а при bizflow.demo-data=true — демонстрационных пользователей.
     */
    @Bean
    public ApplicationRunner userSeeder(UserRepository users, RoleRepository roles, PasswordEncoder encoder,
                                        TransactionTemplate tx,
                                        @Value("${bizflow.admin-password}") String adminPassword,
                                        @Value("${bizflow.demo-data:false}") boolean demo) {
        return args -> tx.executeWithoutResult(status -> {
            if (users.count() > 0) {
                return;
            }
            create(users, roles, encoder, "admin", adminPassword, "Администратор системы", "Директор", "ADMIN");
            if (demo) {
                create(users, roles, encoder, "manager", "Manager123!", "Ахметова Айгерим", "Менеджер по продажам", "MANAGER");
                create(users, roles, encoder, "accountant", "Accountant123!", "Сериков Данияр", "Главный бухгалтер", "ACCOUNTANT");
                create(users, roles, encoder, "employee", "Employee123!", "Нурланов Ерлан", "Кладовщик", "EMPLOYEE");
            }
            log.info("Созданы начальные пользователи (demo={})", demo);
        });
    }

    private static void create(UserRepository users, RoleRepository roles, PasswordEncoder encoder, String username,
                               String password, String fullName, String position, String role) {
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash(encoder.encode(password));
        u.setFullName(fullName);
        u.setPosition(position);
        u.setEmail(username + "@bizflow.local");
        u.setRoles(new HashSet<>(roles.findByCodeIn(List.of(role))));
        users.save(u);
    }
}
