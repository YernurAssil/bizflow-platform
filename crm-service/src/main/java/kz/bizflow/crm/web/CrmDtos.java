package kz.bizflow.crm.web;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kz.bizflow.crm.domain.Client;
import kz.bizflow.crm.domain.Deal;
import kz.bizflow.crm.domain.DealStageHistory;
import kz.bizflow.crm.domain.Interaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class CrmDtos {

    private CrmDtos() {
    }

    public record ClientRequest(
            @NotNull Client.Type type,
            @NotBlank @Size(max = 200) String name,
            @Pattern(regexp = "^$|^\\d{12}$", message = "ИИН/БИН — 12 цифр") String iinBin,
            @Pattern(regexp = "^$|^\\+?[0-9 ()-]{7,20}$", message = "Некорректный телефон") String phone,
            @Email @Size(max = 150) String email,
            @Size(max = 300) String address,
            Client.Segment segment,
            Client.Source source,
            Client.Status status,
            @Size(max = 50) String managerUsername,
            @Size(max = 4000) String notes) {
    }

    public record ClientDto(Long id, Client.Type type, String name, String iinBin, String phone, String email,
                            String address, Client.Segment segment, Client.Source source, Client.Status status,
                            String managerUsername, String notes, Instant createdAt, Long version) {
        public static ClientDto from(Client c) {
            return new ClientDto(c.getId(), c.getType(), c.getName(), c.getIinBin(), c.getPhone(), c.getEmail(),
                    c.getAddress(), c.getSegment(), c.getSource(), c.getStatus(), c.getManagerUsername(),
                    c.getNotes(), c.getCreatedAt(), c.getVersion());
        }
    }

    /** Сокращённые данные клиента для других сервисов (без персональных данных). */
    public record ClientBrief(Long id, String name, Client.Segment segment, String email) {
        public static ClientBrief from(Client c) {
            return new ClientBrief(c.getId(), c.getName(), c.getSegment(), c.getEmail());
        }
    }

    public record InteractionRequest(@NotNull Interaction.Type type,
                                     @NotBlank @Size(max = 200) String subject,
                                     @Size(max = 4000) String content,
                                     Instant occurredAt) {
    }

    public record InteractionDto(Long id, Long clientId, Interaction.Type type, String subject, String content,
                                 Instant occurredAt, String createdBy) {
        public static InteractionDto from(Interaction i) {
            return new InteractionDto(i.getId(), i.getClientId(), i.getType(), i.getSubject(), i.getContent(),
                    i.getOccurredAt(), i.getCreatedBy());
        }
    }

    public record DealRequest(@NotNull Long clientId,
                              @NotBlank @Size(max = 200) String title,
                              @NotNull @DecimalMin("0") BigDecimal amount,
                              LocalDate expectedCloseDate,
                              @Size(max = 50) String ownerUsername) {
    }

    public record StageChangeRequest(@NotNull Deal.Stage stage,
                                     @Min(0) @Max(100) Integer probability,
                                     @Size(max = 300) String lostReason) {
    }

    public record DealDto(Long id, Long clientId, String clientName, String title, BigDecimal amount, Deal.Stage stage,
                          int probability, LocalDate expectedCloseDate, String ownerUsername, String lostReason,
                          Instant closedAt, Instant createdAt) {
        public static DealDto from(Deal d, String clientName) {
            return new DealDto(d.getId(), d.getClientId(), clientName, d.getTitle(), d.getAmount(), d.getStage(),
                    d.getProbability(), d.getExpectedCloseDate(), d.getOwnerUsername(), d.getLostReason(),
                    d.getClosedAt(), d.getCreatedAt());
        }
    }

    public record StageHistoryDto(Deal.Stage fromStage, Deal.Stage toStage, Instant changedAt, String changedBy) {
        public static StageHistoryDto from(DealStageHistory h) {
            return new StageHistoryDto(h.getFromStage(), h.getToStage(), h.getChangedAt(), h.getChangedBy());
        }
    }

    public record FunnelStageDto(Deal.Stage stage, long count, BigDecimal amount, BigDecimal weightedAmount) {
    }
}
