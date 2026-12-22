package com.thietbi247.backend.repository;

import com.thietbi247.backend.constant.ApprovalStatus;
import com.thietbi247.backend.constant.ApprovalType;
import com.thietbi247.backend.entity.Approval;
import com.thietbi247.backend.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ApprovalRepository extends JpaRepository<Approval, String> {
    List<Approval> findAllByType(ApprovalType approvalType);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select a from Approval a join a.requestBorrow b
            where b.id = :id and b.user = :owner and a.user = :owner
            """)
    Optional<Approval> findOwnedBorrowForUpdate(@Param("id") String id, @Param("owner") User owner);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Approval> findForUpdateById(String id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Approval> findAllByTypeAndStatus(ApprovalType type, ApprovalStatus status);

    Optional<Approval> findByErrorReportId(String id);
}
