package kz.bizflow.crm.config;

import kz.bizflow.common.crypto.AesGcmEncryptor;
import kz.bizflow.crm.domain.Client;
import kz.bizflow.crm.domain.Deal;
import kz.bizflow.crm.domain.DealStageHistory;
import kz.bizflow.crm.domain.Interaction;
import kz.bizflow.crm.repository.ClientRepository;
import kz.bizflow.crm.repository.DealRepository;
import kz.bizflow.crm.repository.DealStageHistoryRepository;
import kz.bizflow.crm.repository.InteractionRepository;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Демонстрационные данные: клиенты торговой компании, сделки и история взаимодействий. */
@Configuration
@ConditionalOnProperty(name = "bizflow.demo-data", havingValue = "true")
public class CrmDemoData {

    @Bean
    public ApplicationRunner crmSeeder(ClientRepository clients, DealRepository deals, DealStageHistoryRepository history,
                                       InteractionRepository interactions, AesGcmEncryptor encryptor,
                                       TransactionTemplate tx) {
        return args -> tx.executeWithoutResult(s -> {
            if (clients.count() > 0) {
                return;
            }
            Object[][] data = {
                    {Client.Type.COMPANY, "ТОО «Алматы Маркет»", "180240012345", "+7 727 250 10 10", "info@almatymarket.kz", "г. Алматы, пр. Абая, 150", Client.Segment.WHOLESALE, Client.Source.REFERRAL},
                    {Client.Type.COMPANY, "ИП «Сауле»", "850312400567", "+7 701 555 12 34", "saule.ip@mail.kz", "г. Алматы, мкр. Самал-2, 33", Client.Segment.RETAIL, Client.Source.WEBSITE},
                    {Client.Type.COMPANY, "ТОО «Астана Сервис Групп»", "190540023456", "+7 717 270 20 20", "office@astanaservice.kz", "г. Астана, ул. Кенесары, 40", Client.Segment.VIP, Client.Source.COLD_CALL},
                    {Client.Type.PERSON, "Жумабеков Арман", "900101300111", "+7 777 123 45 67", "arman.zh@gmail.com", "г. Алматы, ул. Толе би, 80", Client.Segment.RETAIL, Client.Source.MARKETPLACE},
                    {Client.Type.COMPANY, "ТОО «Шымкент Трейд»", "200640034567", "+7 725 256 30 30", "trade@shymkent.kz", "г. Шымкент, ул. Байтурсынова, 12", Client.Segment.WHOLESALE, Client.Source.SOCIAL},
                    {Client.Type.COMPANY, "ТОО «Караганда Строй»", "170840045678", "+7 721 241 40 40", "zakup@krgstroy.kz", "г. Караганда, пр. Бухар-Жырау, 55", Client.Segment.WHOLESALE, Client.Source.REFERRAL},
            };
            String[] managers = {"manager", "manager", "admin", "employee", "manager", "admin"};
            for (int i = 0; i < data.length; i++) {
                Object[] d = data[i];
                Client c = new Client();
                c.setType((Client.Type) d[0]);
                c.setName((String) d[1]);
                c.setIinBin((String) d[2]);
                c.setIinBinHash(encryptor.blindIndex((String) d[2]));
                c.setPhone((String) d[3]);
                c.setEmail((String) d[4]);
                c.setAddress((String) d[5]);
                c.setSegment((Client.Segment) d[6]);
                c.setSource((Client.Source) d[7]);
                c.setManagerUsername(managers[i]);
                clients.save(c);

                Interaction call = new Interaction();
                call.setClientId(c.getId());
                call.setType(Interaction.Type.CALL);
                call.setSubject("Первичный звонок, выявление потребностей");
                call.setContent("Клиент заинтересован в регулярных поставках, запросил прайс-лист.");
                call.setOccurredAt(Instant.now().minus(20 - i, ChronoUnit.DAYS));
                interactions.save(call);
            }
            var all = clients.findAll();
            Deal.Stage[] stages = {Deal.Stage.NEGOTIATION, Deal.Stage.PROPOSAL, Deal.Stage.WON, Deal.Stage.NEW,
                    Deal.Stage.QUALIFIED, Deal.Stage.LOST};
            long[] amounts = {4_500_000, 850_000, 12_000_000, 320_000, 2_700_000, 1_900_000};
            for (int i = 0; i < all.size(); i++) {
                Deal deal = new Deal();
                deal.setClientId(all.get(i).getId());
                deal.setTitle("Поставка товаров — " + all.get(i).getName());
                deal.setAmount(BigDecimal.valueOf(amounts[i]));
                deal.setStage(stages[i]);
                deal.setProbability(stages[i].defaultProbability());
                deal.setExpectedCloseDate(LocalDate.now().plusDays(10L * (i + 1)));
                deal.setOwnerUsername(managers[i]);
                if (stages[i].isClosed()) {
                    deal.setClosedAt(Instant.now().minus(3, ChronoUnit.DAYS));
                }
                if (stages[i] == Deal.Stage.LOST) {
                    deal.setLostReason("Выбрали поставщика с меньшей ценой");
                }
                deals.save(deal);
                history.save(new DealStageHistory(deal.getId(), null, Deal.Stage.NEW, "system"));
                if (stages[i] != Deal.Stage.NEW) {
                    history.save(new DealStageHistory(deal.getId(), Deal.Stage.NEW, stages[i], "system"));
                }
            }
        });
    }
}
