package kz.bizflow.crm.service;

import kz.bizflow.common.crypto.AesGcmEncryptor;
import kz.bizflow.common.csv.CsvTable;
import kz.bizflow.common.csv.ImportReport;
import kz.bizflow.crm.domain.Client;
import kz.bizflow.crm.repository.ClientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClientImportServiceTest {

    private ClientRepository clients;
    private AesGcmEncryptor encryptor;
    private ClientImportService service;

    @BeforeEach
    void setUp() {
        clients = mock(ClientRepository.class);
        encryptor = new AesGcmEncryptor(Base64.getEncoder().encodeToString(new byte[32]));
        service = new ClientImportService(clients, encryptor);
        when(clients.findByIinBinHash(anyString())).thenReturn(Optional.empty());
        when(clients.save(any(Client.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private ImportReport.Result run(String csv) {
        return service.importCsv(csv.getBytes(StandardCharsets.UTF_8), false);
    }

    @Test
    void importsCompaniesAndPeopleWithRussianValues() {
        ImportReport.Result r = run("Наименование;Тип;ИИН/БИН;Телефон;E-mail;Сегмент;Источник\n"
                + "ТОО «Алатау Маркет»;юр;210140012345;+7 727 300 10 10;zakup@alatau.kz;опт;рекомендация\n"
                + "Сериков Данияр;физ;;+7 701 555 22 33;;розница;сайт\n");

        assertThat(r.created()).isEqualTo(2);
        ArgumentCaptor<Client> saved = ArgumentCaptor.forClass(Client.class);
        verify(clients, times(2)).save(saved.capture());
        Client company = saved.getAllValues().get(0);
        assertThat(company.getType()).isEqualTo(Client.Type.COMPANY);
        assertThat(company.getSegment()).isEqualTo(Client.Segment.WHOLESALE);
        assertThat(company.getSource()).isEqualTo(Client.Source.REFERRAL);
        assertThat(company.getIinBinHash()).isEqualTo(encryptor.blindIndex("210140012345"));
        assertThat(saved.getAllValues().get(1).getType()).isEqualTo(Client.Type.PERSON);
    }

    @Test
    void updatesClientFoundByIinBin() {
        Client existing = new Client();
        existing.setName("Старое имя");
        existing.setType(Client.Type.COMPANY);
        when(clients.findByIinBinHash(encryptor.blindIndex("210140012345"))).thenReturn(Optional.of(existing));

        ImportReport.Result r = run("name;iin_bin;phone\nНовое имя;210140012345;87010000000\n");

        assertThat(r.updated()).isEqualTo(1);
        assertThat(existing.getName()).isEqualTo("Новое имя");
        assertThat(existing.getType()).isEqualTo(Client.Type.COMPANY);
    }

    @Test
    void rejectsBadIinEmailAndDuplicates() {
        ImportReport.Result r = run("Наименование;ИИН/БИН;E-mail\n"
                + "А;12345;\n"
                + "Б;;not-an-email\n"
                + "В;210140012345;\n"
                + "Г;210140012345;\n");

        assertThat(r.created()).isEqualTo(1);
        assertThat(r.errors()).extracting(ImportReport.RowError::line).containsExactly(2, 3, 5);
    }

    @Test
    void mapsEnumsFromRussianAndKazakh() {
        assertThat(ClientImportService.segment("Бөлшек")).isEqualTo(Client.Segment.RETAIL);
        assertThat(ClientImportService.source("Әлеуметтік желілер")).isEqualTo(Client.Source.SOCIAL);
        assertThat(ClientImportService.type("ИП", null)).isEqualTo(Client.Type.COMPANY);
        assertThatThrownBy(() -> ClientImportService.segment("какой-то")).isInstanceOf(CsvTable.RowException.class);
    }
}
