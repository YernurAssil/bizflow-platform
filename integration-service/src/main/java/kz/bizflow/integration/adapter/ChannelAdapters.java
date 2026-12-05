package kz.bizflow.integration.adapter;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.internet.MimeMessage;
import kz.bizflow.integration.domain.Connector;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Адаптеры каналов уведомлений. Каждый адаптер инкапсулирует протокол конкретного внешнего сервиса;
 * добавление нового канала сводится к реализации интерфейса {@link ChannelAdapter}.
 */
public final class ChannelAdapters {

    private ChannelAdapters() {
    }

    /** Сообщение, отправляемое во внешний канал. */
    public record Message(String to, String subject, String text, Map<String, Object> data) {
    }

    /** Результат отправки: simulated = true, если канал работает в режиме имитации. */
    public record Result(boolean simulated, String response) {
    }

    public interface ChannelAdapter {
        Connector.Type type();

        Result send(Connector connector, Message message) throws Exception;
    }

    static RestClient externalClient() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(5));
        f.setReadTimeout(Duration.ofSeconds(15));
        return RestClient.builder().requestFactory(f).build();
    }

    /** HMAC-SHA256 подпись тела запроса (заголовок X-BizFlow-Signature) — получатель проверяет подлинность. */
    public static String sign(String secret, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return "sha256=" + HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Электронная почта через SMTP (в демо-стенде — MailHog). */
    @Component
    public static class EmailAdapter implements ChannelAdapter {
        @Override
        public Connector.Type type() {
            return Connector.Type.EMAIL;
        }

        @Override
        public Result send(Connector c, Message m) throws Exception {
            if (m.to() == null || m.to().isBlank()) {
                throw new IllegalArgumentException("Не указан адрес получателя");
            }
            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost(c.setting("host"));
            sender.setPort(Integer.parseInt(c.setting("port") == null ? "25" : c.setting("port")));
            String user = c.setting("username");
            if (user != null && !user.isBlank()) {
                sender.setUsername(user);
                sender.setPassword(c.getSecret());
            }
            Properties props = sender.getJavaMailProperties();
            props.put("mail.smtp.auth", String.valueOf(user != null && !user.isBlank()));
            props.put("mail.smtp.starttls.enable", String.valueOf(Boolean.parseBoolean(c.setting("starttls"))));
            props.put("mail.smtp.connectiontimeout", "5000");
            props.put("mail.smtp.timeout", "10000");
            MimeMessage mime = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, false, "UTF-8");
            helper.setFrom(c.setting("from") == null ? "noreply@bizflow.local" : c.setting("from"));
            helper.setTo(m.to().split("[,;]\\s*"));
            helper.setSubject(m.subject() == null ? "BizFlow" : m.subject());
            helper.setText(m.text(), false);
            sender.send(mime);
            return new Result(false, "Письмо отправлено на " + m.to());
        }
    }

    /** Telegram Bot API: sendMessage. Без токена бота — режим имитации. */
    @Component
    public static class TelegramAdapter implements ChannelAdapter {
        private final RestClient http = externalClient();

        @Override
        public Connector.Type type() {
            return Connector.Type.TELEGRAM;
        }

        @Override
        public Result send(Connector c, Message m) {
            String chatId = m.to() != null && !m.to().isBlank() ? m.to() : c.setting("chatId");
            if (!c.hasSecret()) {
                return new Result(true, "Имитация: сообщение в чат " + (chatId == null ? "—" : chatId) + ": " + m.text());
            }
            if (chatId == null || chatId.isBlank()) {
                throw new IllegalArgumentException("Не задан chat_id");
            }
            String response = http.post()
                    .uri("https://api.telegram.org/bot{token}/sendMessage", c.getSecret())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("chat_id", chatId, "text", m.text()))
                    .retrieve().body(String.class);
            return new Result(false, response);
        }
    }

    /** Исходящий webhook с подписью HMAC. */
    @Component
    public static class WebhookAdapter implements ChannelAdapter {
        private final RestClient http = externalClient();
        private final ObjectMapper mapper;

        public WebhookAdapter(ObjectMapper mapper) {
            this.mapper = mapper;
        }

        @Override
        public Connector.Type type() {
            return Connector.Type.WEBHOOK;
        }

        @Override
        public Result send(Connector c, Message m) throws Exception {
            String url = m.to() != null && m.to().startsWith("http") ? m.to() : c.setting("url");
            if (url == null || url.isBlank()) {
                throw new IllegalArgumentException("Не задан URL webhook");
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("subject", m.subject());
            payload.put("text", m.text());
            payload.put("data", m.data());
            String body = mapper.writeValueAsString(payload);
            String response = http.post().uri(url).contentType(MediaType.APPLICATION_JSON)
                    .header("X-BizFlow-Signature", sign(c.hasSecret() ? c.getSecret() : "", body))
                    .body(body).retrieve().body(String.class);
            return new Result(false, response);
        }
    }

    /** SMS через HTTP-шлюз провайдера (универсальный формат); без URL — режим имитации. */
    @Component
    public static class SmsAdapter implements ChannelAdapter {
        private final RestClient http = externalClient();

        @Override
        public Connector.Type type() {
            return Connector.Type.SMS;
        }

        @Override
        public Result send(Connector c, Message m) {
            String url = c.setting("url");
            if (url == null || url.isBlank()) {
                return new Result(true, "Имитация SMS на " + m.to() + ": " + m.text());
            }
            String response = http.post().uri(url).contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + (c.hasSecret() ? c.getSecret() : ""))
                    .body(Map.of("to", m.to(), "sender", String.valueOf(c.setting("sender")), "text", m.text()))
                    .retrieve().body(String.class);
            return new Result(false, response);
        }
    }
}
