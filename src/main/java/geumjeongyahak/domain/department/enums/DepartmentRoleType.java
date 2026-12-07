package geumjeongyahak.domain.department.enums;

import geumjeongyahak.domain.auth.enums.RoleType;

import java.util.Set;

public enum DepartmentRoleType {
    MEMBER(Set.of(RoleType.VOLUNTEER, RoleType.MANAGER)),
    MANAGER(Set.of(RoleType.MANAGER));

    private final Set<RoleType> userRoles;

    DepartmentRoleType(Set<RoleType> userRoles) {
        this.userRoles = userRoles;
    }

    public Set<RoleType> userRoles() {
        return userRoles;
    }
}
