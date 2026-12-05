package kz.bizflow.crm.service;

import kz.bizflow.common.events.EventPublisher;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.crm.domain.Client;
import kz.bizflow.crm.domain.Deal;
import kz.bizflow.crm.repository.ClientRepository;
import kz.bizflow.crm.repository.DealRepository;
import kz.bizflow.crm.repository.DealStageHistoryRepository;
import kz.bizflow.crm.web.CrmDtos.DealDto;
import kz.bizflow.crm.web.CrmDtos.StageChangeRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DealServiceTest {

    private DealRepository deals;
    private EventPublisher events;
    private DealService service;
    private Deal deal;

    @BeforeEach
    void setUp() {
        deals = mock(DealRepository.class);
        DealStageHistoryRepository history = mock(DealStageHistoryRepository.class);
        ClientRepository clients = mock(ClientRepository.class);
        events = mock(EventPublisher.class);
        service = new DealService(deals, history, clients, events);

        Client client = new Client();
        client.setId(1L);
        client.setName("ТОО «Тест»");
        when(clients.findById(1L)).thenReturn(Optional.of(client));

        deal = new Deal();
        deal.setId(10L);
        deal.setClientId(1L);
        deal.setTitle("Поставка");
        deal.setAmount(new BigDecimal("1000000"));
        when(deals.findById(10L)).thenReturn(Optional.of(deal));
        when(history.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    @SuppressWarnings("unchecked")
    void stageChangeUpdatesProbabilityAndPublishesEvent() {
        DealDto dto = service.changeStage(10L, new StageChangeRequest(Deal.Stage.PROPOSAL, null, null));

        assertThat(dto.stage()).isEqualTo(Deal.Stage.PROPOSAL);
        assertThat(dto.probability()).isEqualTo(50);
        ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.forClass(Map.class);
        verify(events).publish(eq(EventTypes.DEAL_STAGE_CHANGED), payload.capture());
        assertThat(payload.getValue()).containsEntry("fromStage", "NEW").containsEntry("toStage", "PROPOSAL");
    }

    @Test
    void lostRequiresReason() {
        assertThatThrownBy(() -> service.changeStage(10L, new StageChangeRequest(Deal.Stage.LOST, null, " ")))
                .isInstanceOf(ApiException.class);
        verify(events, never()).publish(any(), anyMap());
    }

    @Test
    void wonDealIsClosedWithFullProbability() {
        DealDto dto = service.changeStage(10L, new StageChangeRequest(Deal.Stage.WON, 30, null));
        assertThat(dto.probability()).isEqualTo(100);
        assertThat(dto.closedAt()).isNotNull();
    }

    @Test
    void closedDealCanOnlyBeReopenedToNegotiation() {
        deal.setStage(Deal.Stage.WON);
        assertThatThrownBy(() -> service.changeStage(10L, new StageChangeRequest(Deal.Stage.NEW, null, null)))
                .isInstanceOf(ApiException.class);
        assertThat(service.changeStage(10L, new StageChangeRequest(Deal.Stage.NEGOTIATION, null, null)).closedAt())
                .isNull();
    }
}
