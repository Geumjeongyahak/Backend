package browser;

import geumjeongyahak.GeumjeongyahakApiApplication;
import geumjeongyahak.domain.auth.entity.UserCredential;
import geumjeongyahak.domain.auth.enums.ProviderType;
import geumjeongyahak.domain.auth.enums.RoleType;
import geumjeongyahak.domain.auth.external.GoogleApiClient;
import geumjeongyahak.domain.auth.repository.UserCredentialRepository;
import geumjeongyahak.domain.classroom.entity.Classroom;
import geumjeongyahak.domain.classroom.enums.ClassroomType;
import geumjeongyahak.domain.classroom.repository.ClassroomRepository;
import geumjeongyahak.domain.student.entity.Student;
import geumjeongyahak.domain.student.repository.StudentRepository;
import geumjeongyahak.domain.users.entity.User;
import geumjeongyahak.domain.users.repository.UserRepository;
import geumjeongyahak.e2e.TestStorageConfig;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.mockito.Mockito.mock;

@TestConfiguration
public class BrowserServer {

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(
            GeumjeongyahakApiApplication.class, BrowserServer.class, TestStorageConfig.class);
        app.addInitializers(context -> verifyIsolation(context.getEnvironment()));
        app.run("--spring.profiles.active=browser", "--app.jwt.secret=" + UUID.randomUUID(),
            "--app.jwt.jwe-secret=" + UUID.randomUUID());
    }

    static void verifyIsolation(Environment env) {
        if (!Arrays.equals(env.getActiveProfiles(), new String[]{"browser"})
                || !"jdbc:postgresql://db:5432/browser".equals(env.getProperty("spring.datasource.url"))
                || !"browser".equals(env.getProperty("spring.datasource.username"))
                || env.containsProperty("spring.flyway.url")
                || !"true".equals(env.getProperty("spring.flyway.enabled"))
                || !"false".equals(env.getProperty("app.mail.enabled"))
                || !"false".equals(env.getProperty("app.firebase.enabled"))) {
            throw new IllegalStateException("Browser E2E requires the disposable Compose profile and database");
        }
    }

    @Bean
    @Primary
    GoogleApiClient offlineOAuth() {
        return mock(GoogleApiClient.class);
    }

    @Bean
    ApplicationRunner seed(UserRepository users, UserCredentialRepository credentials,
                           PasswordEncoder encoder, ClassroomRepository classrooms, StudentRepository students) {
        return args -> {
            if (users.count() != 0 || classrooms.count() != 0 || students.count() != 0) {
                throw new IllegalStateException("Expected an empty browser database");
            }
            for (RoleType role : new RoleType[]{RoleType.ADMIN, RoleType.GUEST}) {
                String email = role.name().toLowerCase(Locale.ROOT) + "@example.test";
                User user = users.save(User.builder().name(role == RoleType.ADMIN ? "테스트관리자" : "테스트방문자")
                    .email(email).role(role).build());
                credentials.save(UserCredential.local(user, email, encoder.encode("BrowserOnly1!"), true));
            }
            Classroom classroom = classrooms.save(Classroom.builder()
                .name("테스트분반").type(ClassroomType.WEEKDAY).build());
            students.save(new Student("테스트학생", null, null, classroom));
        };
    }
}
