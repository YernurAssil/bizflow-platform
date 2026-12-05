package kz.bizflow.crm.service;

import kz.bizflow.common.crypto.AesGcmEncryptor;
import kz.bizflow.common.csv.CsvTable;
import kz.bizflow.common.csv.ImportReport;
import kz.bizflow.common.security.CurrentUser;
import kz.bizflow.crm.domain.Client;
import kz.bizflow.crm.repository.ClientRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Импорт клиентской базы из CSV. Клиент с указанным ИИН/БИН ищется по слепому индексу и обновляется,
 * остальные строки создают новых клиентов. ИИН/БИН и телефон шифруются так же, как при ручном вводе.
 *
 * <p>Импорт не публикует событие client.created: перенос базы не должен запускать приветственные
 * рассылки сотням клиентов, которые давно работают с предприятием.</p>
 */
@Service
public class ClientImportService {

    static final String NAME = "Наименование|ФИО|name";
    static final String TYPE = "Тип|type";
    static final String IIN = "ИИН/БИН|ИИН|БИН|iin_bin";
    static final String PHONE = "Телефон|phone";
    static final String EMAIL = "E-mail|Email|Эл. почта|email";
    static final String ADDRESS = "Адрес|address";
    static final String SEGMENT = "Сегмент|segment";
    static final String SOURCE = "Источник|source";
    static final String MANAGER = "Менеджер|manager";
    static final String NOTES = "Примечание|notes";

    private static final Pattern IIN_RE = Pattern.compile("\\d{12}");
    private static final Pattern PHONE_RE = Pattern.compile("\\+?[0-9 ()-]{7,20}");
    private static final Pattern EMAIL_RE = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private final ClientRepository clients;
    private final AesGcmEncryptor encryptor;

    public ClientImportService(ClientRepository clients, AesGcmEncryptor encryptor) {
        this.clients = clients;
        this.encryptor = encryptor;
    }

    @Transactional
    public ImportReport.Result importCsv(byte[] content, boolean dryRun) {
        CsvTable table = CsvTable.parse(content);
        table.require(NAME);
        ImportReport report = new ImportReport();
        Set<String> seenIin = new HashSet<>();
        String currentUser = CurrentUser.username();

        for (CsvTable.Row row : table.rows()) {
            try {
                String name = row.required(NAME);
                if (name.length() > 200) {
                    throw new CsvTable.RowException("Наименование длиннее 200 символов");
                }
                String iin = row.get(IIN);
                if (iin != null) {
                    iin = iin.replace(" ", "");
                    if (!IIN_RE.matcher(iin).matches()) {
                        throw new CsvTable.RowException("ИИН/БИН должен состоять из 12 цифр");
                    }
                    if (!seenIin.add(iin)) {
                        throw new CsvTable.RowException("ИИН/БИН повторяется в файле");
                    }
                }
                String phone = row.get(PHONE);
                if (phone != null && !PHONE_RE.matcher(phone).matches()) {
                    throw new CsvTable.RowException("Некорректный телефон: " + phone);
                }
                String email = row.get(EMAIL);
                if (email != null && (email.length() > 150 || !EMAIL_RE.matcher(email).matches())) {
                    throw new CsvTable.RowException("Некорректный e-mail: " + email);
                }
                String address = row.get(ADDRESS);
                if (address != null && address.length() > 300) {
                    throw new CsvTable.RowException("Адрес длиннее 300 символов");
                }

                String hash = encryptor.blindIndex(iin);
                Optional<Client> existing = hash == null ? Optional.empty() : clients.findByIinBinHash(hash);
                Client c = existing.orElseGet(Client::new);
                boolean created = existing.isEmpty();

                c.setName(name);
                Client.Type type = type(row.get(TYPE), iin);
                if (type != null || created) {
                    c.setType(type != null ? type : Client.Type.PERSON);
                }
                if (iin != null) {
                    c.setIinBin(iin);
                    c.setIinBinHash(hash);
                }
                if (phone != null) {
                    c.setPhone(phone);
                }
                if (email != null) {
                    c.setEmail(email);
                }
                if (address != null) {
                    c.setAddress(address);
                }
                Client.Segment segment = segment(row.get(SEGMENT));
                if (segment != null) {
                    c.setSegment(segment);
                }
                Client.Source source = source(row.get(SOURCE));
                if (source != null) {
                    c.setSource(source);
                } else if (created) {
                    c.setSource(Client.Source.OTHER);
                }
                String manager = row.get(MANAGER);
                if (manager != null) {
                    c.setManagerUsername(manager.length() > 50 ? manager.substring(0, 50) : manager);
                } else if (created) {
                    c.setManagerUsername(currentUser);
                }
                String notes = row.get(NOTES);
                if (notes != null) {
                    c.setNotes(notes);
                }
                clients.save(c);
                if (created) {
                    report.created();
                } else {
                    report.updated();
                }
            } catch (CsvTable.RowException e) {
                report.failed(row.line(), e.getMessage());
            }
        }
        if (dryRun) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
        }
        return report.result(dryRun);
    }

    public byte[] template() {
        String csv = "﻿Наименование;Тип;ИИН/БИН;Телефон;E-mail;Адрес;Сегмент;Источник;Менеджер;Примечание\r\n"
                + "ТОО «Алатау Маркет»;юр;210140012345;+7 727 300 10 10;zakup@alatau-market.kz;г. Алматы, ул. Абая, 10;опт;рекомендация;manager;\r\n"
                + "Сериков Данияр;физ;;+7 701 555 22 33;;г. Астана;розница;сайт;;Постоянный покупатель\r\n";
        return csv.getBytes(StandardCharsets.UTF_8);
    }

    static Client.Type type(String v, String iin) {
        if (v == null) {
            return null;
        }
        String s = v.toLowerCase(Locale.ROOT);
        if (s.startsWith("юр") || s.startsWith("заң") || s.contains("тоо") || s.contains("ип") || s.contains("ао")
                || s.equals("company")) {
            return Client.Type.COMPANY;
        }
        if (s.startsWith("физ") || s.startsWith("жеке") || s.equals("person")) {
            return Client.Type.PERSON;
        }
        throw new CsvTable.RowException("Тип: ожидается «физ» или «юр»");
    }

    static Client.Segment segment(String v) {
        if (v == null) {
            return null;
        }
        String s = v.toLowerCase(Locale.ROOT);
        if (s.startsWith("розн") || s.startsWith("бөлш") || s.equals("retail")) {
            return Client.Segment.RETAIL;
        }
        if (s.startsWith("опт") || s.startsWith("көтерме") || s.equals("wholesale")) {
            return Client.Segment.WHOLESALE;
        }
        if (s.equals("vip")) {
            return Client.Segment.VIP;
        }
        throw new CsvTable.RowException("Сегмент: ожидается «розница», «опт» или «VIP»");
    }

    static Client.Source source(String v) {
        if (v == null) {
            return null;
        }
        String s = v.toLowerCase(Locale.ROOT);
        if (s.startsWith("сайт") || s.equals("website")) {
            return Client.Source.WEBSITE;
        }
        if (s.startsWith("рекоменд") || s.startsWith("ұсын") || s.equals("referral")) {
            return Client.Source.REFERRAL;
        }
        if (s.startsWith("маркет") || s.equals("marketplace")) {
            return Client.Source.MARKETPLACE;
        }
        if (s.contains("звон") || s.contains("қоңырау") || s.equals("cold_call")) {
            return Client.Source.COLD_CALL;
        }
        if (s.startsWith("соц") || s.startsWith("әлеум") || s.equals("social")) {
            return Client.Source.SOCIAL;
        }
        return Client.Source.OTHER;
    }
}
