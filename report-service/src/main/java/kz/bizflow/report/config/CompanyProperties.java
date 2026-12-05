package kz.bizflow.report.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Реквизиты организации-пользователя для печатных форм. */
@ConfigurationProperties(prefix = "bizflow.company")
public record CompanyProperties(String name, String bin, String address, String bank, String iik, String bik,
                                String kbe, String director, String accountant) {
}
