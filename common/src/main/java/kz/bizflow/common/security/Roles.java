package kz.bizflow.common.security;

/** Справочник ролей RBAC. */
public final class Roles {
    public static final String ADMIN = "ADMIN";
    public static final String MANAGER = "MANAGER";
    public static final String ACCOUNTANT = "ACCOUNTANT";
    public static final String EMPLOYEE = "EMPLOYEE";
    /** Техническая роль для межсервисных вызовов. */
    public static final String SYSTEM = "SYSTEM";

    private Roles() {
    }
}
