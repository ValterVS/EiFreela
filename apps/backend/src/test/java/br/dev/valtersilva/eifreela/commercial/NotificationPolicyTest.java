package br.dev.valtersilva.eifreela.commercial;

import static org.assertj.core.api.Assertions.assertThat;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class NotificationPolicyTest {
    @Test
    void respectsLocalQuietHoursAcrossMidnightAndGroupsAtLocalTime() {
        var config=new NotificationSettings.Data(true,false,75,70,75,List.of(),List.of(),NotificationSettings.Mode.IMMEDIATE,
            "America/Sao_Paulo",LocalTime.of(22,0),LocalTime.of(8,0),LocalTime.of(9,0));
        Instant duringQuiet=Instant.parse("2025-06-01T02:00:00Z");
        assertThat(NotificationDelivery.dueAt(duringQuiet,duringQuiet,config)).isEqualTo(Instant.parse("2025-06-01T11:00:00Z"));
        var digest=new NotificationSettings.Data(true,false,75,70,75,List.of(),List.of(),NotificationSettings.Mode.DIGEST,
            "America/Sao_Paulo",LocalTime.of(22,0),LocalTime.of(8,0),LocalTime.of(9,0));
        Instant noon=Instant.parse("2025-06-01T15:00:00Z");
        assertThat(NotificationDelivery.dueAt(noon,noon,digest)).isEqualTo(Instant.parse("2025-06-02T12:00:00Z"));
    }

    @Test
    void keepsUsableOriginalLinksAndOmitsLocalOrCredentialBearingLinks() {
        assertThat(NotificationEvents.shareableLink("https://example.invalid/project?id=12&utm_source=mail"))
            .isEqualTo("https://example.invalid/project?id=12");
        assertThat(NotificationEvents.shareableLink("http://localhost.:3000/project")).isNull();
        assertThat(NotificationEvents.shareableLink("https://example.invalid/project?%73ession_key=synthetic")).isNull();
        assertThat(NotificationEvents.shareableLink("https://example.invalid/#/project?access_token=synthetic")).isNull();
    }

    @Test
    void transportRejectsUnapprovedChatBeforeAnyRequest() {
        var config=new MockEnvironment().withProperty("EIFREELA_TELEGRAM_ENABLED","true")
            .withProperty("TELEGRAM_BOT_TOKEN","12345:synthetic_not_a_secret").withProperty("TELEGRAM_CHAT_ID","4000");
        var transport=new TelegramBotApi(config,new CommercialData(new ObjectMapper()));
        assertThat(transport.configured()).isTrue();
        assertThat(transport.send("4001","texto sintético")).isEqualTo(TelegramTransport.Outcome.UNAUTHORIZED);
        assertThat(new TelegramBotApi(new MockEnvironment(),new CommercialData(new ObjectMapper())).configured()).isFalse();
    }
}
