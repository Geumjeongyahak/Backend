package geumjeongyahak.domain.users.repository;

import geumjeongyahak.domain.users.entity.User;
import geumjeongyahak.domain.auth.enums.RoleType;
import geumjeongyahak.domain.department.enums.DepartmentRoleType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User>{
    Optional<User> findByEmail(String email);
    Optional<User> findByIdAndIsDeletedFalse(Long userId);
    Optional<User> findByHomeroomClassroomIdAndIsDeletedFalse(Long classroomId);
    boolean existsByEmail(String email);
    boolean existsByIdAndIsDeletedFalse(Long userId);
    boolean existsByClassroomIdAndIsDeletedFalse(Long classroomId);
    boolean existsByHomeroomClassroomIdAndIsDeletedFalse(Long classroomId);
    boolean existsByDepartmentIdAndIsDeletedFalse(Long departmentId);
    boolean existsByIdAndDepartmentIdAndIsDeletedFalse(Long userId, Long departmentId);
    boolean existsByDepartmentIdAndRoleAndIsDeletedFalse(Long departmentId, RoleType role);
    boolean existsByDepartmentIdAndRoleAndIsDeletedFalseAndIdNot(
        Long departmentId,
        RoleType role,
        Long userId
    );
    long countByIsDeletedFalse();
    long countByRoleAndIsDeletedFalse(RoleType role);
    long countByDepartmentIdAndIsDeletedFalse(Long departmentId);
    List<User> findAllByDepartmentIdAndIsDeletedFalse(Long departmentId);
    List<User> findAllByDepartmentIdAndRoleAndIsDeletedFalseOrderByIdAsc(
        Long departmentId,
        RoleType role
    );
    List<User> findAllByIsDeletedFalse(Sort sort);

    @Query("""
        select u.id from User u
        where u.isDeleted = false and (
            u.role = :adminRole
            or exists (
                select p.id from UserPermission p
                where p.user = u and p.permissionCode = :permissionCode
            )
            or exists (
                select p.id from DepartmentPermission p
                where p.department.id = u.department.id and p.permissionCode = :permissionCode
                  and ((p.roleType = :memberRole and u.role in :memberUserRoles)
                    or (p.roleType = :managerRole and u.role in :managerUserRoles))
            )
        )
        """)
    List<Long> findActiveRecipientIds(
        @Param("adminRole") RoleType adminRole,
        @Param("permissionCode") String permissionCode,
        @Param("memberRole") DepartmentRoleType memberRole,
        @Param("memberUserRoles") Collection<RoleType> memberUserRoles,
        @Param("managerRole") DepartmentRoleType managerRole,
        @Param("managerUserRoles") Collection<RoleType> managerUserRoles
    );

    Page<User> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "classroom")
    List<User> findAllByRoleInAndClassroomIsNotNullAndIsDeletedFalseOrderByNameAscIdAsc(
        Collection<RoleType> roles
    );
}
