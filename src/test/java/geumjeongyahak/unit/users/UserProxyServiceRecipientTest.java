package geumjeongyahak.unit.users;

import static org.assertj.core.api.Assertions.assertThat;

import geumjeongyahak.common.security.service.UserDetailsCacheEvictor;
import geumjeongyahak.domain.auth.enums.RoleType;
import geumjeongyahak.domain.base.model.PermissionCode;
import geumjeongyahak.domain.department.entity.Department;
import geumjeongyahak.domain.department.entity.DepartmentPermission;
import geumjeongyahak.domain.department.enums.DepartmentRoleType;
import geumjeongyahak.domain.users.entity.User;
import geumjeongyahak.domain.users.entity.UserPermission;
import geumjeongyahak.domain.users.service.UserProxyService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@Import({UserProxyService.class, UserDetailsCacheEvictor.class})
class UserProxyServiceRecipientTest {

    private static final String ABSENCE_MANAGE = "absence-request:manage:*";
    private static final String EXCHANGE_MANAGE = "lesson-exchange-request:manage:*";

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private UserProxyService userProxyService;

    @MockitoBean
    private CacheManager cacheManager;

    @Test
    void findsActiveAdminsAndUsersWithMatchingDirectOrDepartmentPermissionOnce() {
        Department department = entityManager.persist(
            Department.builder().name("학사부").description("수업 운영").build()
        );
        entityManager.persist(new DepartmentPermission(department, DepartmentRoleType.MEMBER, ABSENCE_MANAGE));
        entityManager.persist(new DepartmentPermission(department, DepartmentRoleType.MANAGER, EXCHANGE_MANAGE));

        User admin = persistUser("관리자", RoleType.ADMIN, null, ABSENCE_MANAGE);
        User requester = persistUser("신청자", RoleType.VOLUNTEER, null, ABSENCE_MANAGE);
        User member = persistUser("부서원", RoleType.VOLUNTEER, department, null);
        User manager = persistUser("부서장", RoleType.MANAGER, department, ABSENCE_MANAGE);
        persistUser("권한 없는 매니저", RoleType.MANAGER, null, null);
        persistUser("부서에 등록된 게스트", RoleType.GUEST, department, null);
        User deletedAdmin = persistUser("비활성 관리자", RoleType.ADMIN, department, EXCHANGE_MANAGE);
        User deletedMember = persistUser("비활성 부서원", RoleType.VOLUNTEER, department, ABSENCE_MANAGE);
        ReflectionTestUtils.setField(deletedAdmin, "isDeleted", true);
        ReflectionTestUtils.setField(deletedMember, "isDeleted", true);
        entityManager.flush();
        entityManager.clear();

        assertThat(userProxyService.findActiveRecipientIds(new PermissionCode(ABSENCE_MANAGE)))
            .containsExactlyInAnyOrder(admin.getId(), requester.getId(), member.getId(), manager.getId());
        assertThat(userProxyService.findActiveRecipientIds(new PermissionCode(EXCHANGE_MANAGE)))
            .containsExactlyInAnyOrder(admin.getId(), manager.getId());
    }

    private User persistUser(String name, RoleType role, Department department, String permission) {
        User user = User.builder().name(name).role(role).department(department).build();
        if (permission != null) {
            user.addPermission(new UserPermission(user, permission));
        }
        return entityManager.persist(user);
    }
}
