package kz.bizflow.integration.adapter;

import kz.bizflow.integration.adapter.ChannelAdapters.Message;
import kz.bizflow.integration.domain.Connector;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ChannelAdaptersTest {

    @Test
    void hmacSignatureIsStableAndKeyDependent() {
        String body = "{\"externalId\":\"MP-1\"}";
        String s1 = ChannelAdapters.sign("secret", body);
        assertThat(s1).startsWith("sha256=").hasSize(7 + 64);
        assertThat(ChannelAdapters.sign("secret", body)).isEqualTo(s1);
        assertThat(ChannelAdapters.sign("other", body)).isNotEqualTo(s1);
    }

    @Test
    void telegramWithoutTokenWorksInSimulationMode() {
        Connector c = new Connector();
        c.setType(Connector.Type.TELEGRAM);
        c.setSettings(Map.of("chatId", "-100123"));
        var result = new ChannelAdapters.TelegramAdapter().send(c, new Message(null, "s", "Низкий остаток", Map.of()));
        assertThat(result.simulated()).isTrue();
        assertThat(result.response()).contains("-100123").contains("Низкий остаток");
    }

    @Test
    void smsWithoutGatewayIsSimulated() {
        Connector c = new Connector();
        c.setType(Connector.Type.SMS);
        var result = new ChannelAdapters.SmsAdapter().send(c, new Message("+77010000000", null, "Код 1234", Map.of()));
        assertThat(result.simulated()).isTrue();
    }
}
