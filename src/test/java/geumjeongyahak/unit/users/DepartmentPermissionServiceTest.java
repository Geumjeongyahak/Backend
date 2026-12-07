package geumjeongyahak.unit.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import geumjeongyahak.domain.auth.enums.RoleType;
import geumjeongyahak.domain.department.enums.DepartmentRoleType;
import geumjeongyahak.domain.department.repository.DepartmentPermissionRepository;
import geumjeongyahak.domain.department.service.DepartmentPermissionService;
import org.junit.jupiter.api.Test;

class DepartmentPermissionServiceTest {

    private final DepartmentPermissionService service =
        new DepartmentPermissionService(mock(DepartmentPermissionRepository.class));

    @Test
    void resolvesDepartmentRolesForVolunteerAndManager() {
        assertThat(service.resolveDepartmentRoleTypes(RoleType.VOLUNTEER))
            .containsExactly(DepartmentRoleType.MEMBER);
        assertThat(service.resolveDepartmentRoleTypes(RoleType.MANAGER))
            .containsExactly(DepartmentRoleType.MEMBER, DepartmentRoleType.MANAGER);
    }

    @Test
    void resolvesNoDepartmentRolesForAdminGuestOrNull() {
        assertThat(service.resolveDepartmentRoleTypes(RoleType.ADMIN)).isEmpty();
        assertThat(service.resolveDepartmentRoleTypes(RoleType.GUEST)).isEmpty();
        assertThat(service.resolveDepartmentRoleTypes(null)).isEmpty();
    }
}
