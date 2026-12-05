package kz.bizflow.common.security;

import java.util.List;

/**
 * Справочник разрешений. Разрешения назначаются ролям в auth-service
 * и передаются в JWT; проверяются аннотациями {@code @PreAuthorize("hasAuthority('...')")}.
 */
public final class Permissions {
    public static final String CLIENT_READ = "CLIENT_READ";
    public static final String CLIENT_WRITE = "CLIENT_WRITE";
    public static final String ORDER_READ = "ORDER_READ";
    public static final String ORDER_WRITE = "ORDER_WRITE";
    public static final String ORDER_APPROVE = "ORDER_APPROVE";
    public static final String PAYMENT_WRITE = "PAYMENT_WRITE";
    public static final String INVENTORY_READ = "INVENTORY_READ";
    public static final String INVENTORY_WRITE = "INVENTORY_WRITE";
    public static final String PURCHASE_READ = "PURCHASE_READ";
    public static final String PURCHASE_WRITE = "PURCHASE_WRITE";
    public static final String PURCHASE_APPROVE = "PURCHASE_APPROVE";
    public static final String REPORT_READ = "REPORT_READ";
    public static final String REPORT_ADMIN = "REPORT_ADMIN";
    public static final String WORKFLOW_READ = "WORKFLOW_READ";
    public static final String WORKFLOW_ADMIN = "WORKFLOW_ADMIN";
    public static final String INTEGRATION_ADMIN = "INTEGRATION_ADMIN";
    public static final String USER_ADMIN = "USER_ADMIN";

    public static final List<String> ALL = List.of(
            CLIENT_READ, CLIENT_WRITE, ORDER_READ, ORDER_WRITE, ORDER_APPROVE, PAYMENT_WRITE,
            INVENTORY_READ, INVENTORY_WRITE, PURCHASE_READ, PURCHASE_WRITE, PURCHASE_APPROVE,
            REPORT_READ, REPORT_ADMIN, WORKFLOW_READ, WORKFLOW_ADMIN, INTEGRATION_ADMIN, USER_ADMIN);

    private Permissions() {
    }
}
