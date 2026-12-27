package browser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertThrows;

class BrowserServerTest {
    private MockEnvironment localEnvironment() {
        MockEnvironment env = new MockEnvironment()
            .withProperty("spring.datasource.url", "jdbc:postgresql://db:5432/browser")
            .withProperty("spring.datasource.username", "browser")
            .withProperty("spring.flyway.enabled", "true")
            .withProperty("app.mail.enabled", "false")
            .withProperty("app.firebase.enabled", "false");
        env.setActiveProfiles("browser");
        return env;
    }

    @Test
    void onlyBrowserProfileIsAllowed() {
        MockEnvironment env = localEnvironment();
        BrowserServer.verifyIsolation(env);
        env.setActiveProfiles("browser", "prod");
        assertThrows(IllegalStateException.class, () -> BrowserServer.verifyIsolation(env));
    }

    @ParameterizedTest
    @CsvSource({
        "spring.datasource.url,jdbc:postgresql://other.invalid/browser",
        "spring.datasource.username,other",
        "spring.flyway.url,jdbc:postgresql://other.invalid/admin",
        "spring.flyway.enabled,false",
        "app.mail.enabled,true",
        "app.firebase.enabled,true"
    })
    void rejectsUnsafeSettings(String property, String value) {
        MockEnvironment env = localEnvironment().withProperty(property, value);
        assertThrows(IllegalStateException.class, () -> BrowserServer.verifyIsolation(env));
    }
}
