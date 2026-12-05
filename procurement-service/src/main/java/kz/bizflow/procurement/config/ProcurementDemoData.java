package kz.bizflow.procurement.config;

import kz.bizflow.common.crypto.AesGcmEncryptor;
import kz.bizflow.procurement.domain.Supplier;
import kz.bizflow.procurement.repository.SupplierRepository;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Демонстрационные поставщики. */
@Configuration
@ConditionalOnProperty(name = "bizflow.demo-data", havingValue = "true")
public class ProcurementDemoData {

    @Bean
    public ApplicationRunner procurementSeeder(SupplierRepository suppliers, AesGcmEncryptor encryptor) {
        return args -> {
            if (suppliers.count() > 0) {
                return;
            }
            Object[][] data = {
                    {"ТОО «Казхимпром Дистрибуция»", "160340056789", "Ержанов Б.", "+7 727 300 11 22", "sales@khp.kz", 14, 3, 5},
                    {"ТОО «Агро Продукт Опт»", "150440067890", "Касымова Д.", "+7 727 311 22 33", "opt@agroproduct.kz", 7, 2, 4},
                    {"ИП «Офис Маркет»", "880515400321", "Ли В.", "+7 701 222 33 44", "office.market@mail.kz", 0, 1, 3},
            };
            for (Object[] d : data) {
                Supplier s = new Supplier();
                s.setName((String) d[0]);
                s.setBin((String) d[1]);
                s.setBinHash(encryptor.blindIndex((String) d[1]));
                s.setContactPerson((String) d[2]);
                s.setPhone((String) d[3]);
                s.setEmail((String) d[4]);
                s.setPaymentTermsDays((Integer) d[5]);
                s.setLeadTimeDays((Integer) d[6]);
                s.setRating((Integer) d[7]);
                suppliers.save(s);
            }
        };
    }
}
