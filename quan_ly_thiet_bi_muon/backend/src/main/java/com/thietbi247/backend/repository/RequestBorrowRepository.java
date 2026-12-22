package com.thietbi247.backend.repository;

import com.thietbi247.backend.entity.RequestBorrow;
import com.thietbi247.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface RequestBorrowRepository extends JpaRepository<RequestBorrow, String> {
    List<RequestBorrow> findAllByUser(User user);

    @Query("""
            select b from RequestBorrow b
            join b.approval a join b.history h
            where b.user = :owner and a.user = :owner and h.user = :owner and h.approval = a
              and a.status = 'APPROVED' and a.type = 'REQUEST_BORROW'
              and b.returnDevice is null and h.returnDate is null
            """)
    List<RequestBorrow> findBorrowedDevicesNotReturnedByUser(@Param("owner") User owner);

    List<RequestBorrow> findByDueDateBefore(LocalDateTime dateTime);
    List<RequestBorrow> findByDueDateBetween(LocalDateTime start, LocalDateTime end);
}
