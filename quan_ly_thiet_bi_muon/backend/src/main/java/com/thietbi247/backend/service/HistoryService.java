package com.thietbi247.backend.service;

import com.thietbi247.backend.dto.responsitory.HistoryResponse;
import com.thietbi247.backend.entity.History;
import com.thietbi247.backend.entity.User;
import com.thietbi247.backend.mapper.HistoryMapper;
import com.thietbi247.backend.repository.HistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class HistoryService {
    private final HistoryMapper mapper;
    private final CurrentUser currentUser;
    private final HistoryRepository historyRepository;

    @PreAuthorize("hasRole('ADMIN')")
    public List<HistoryResponse> getAll() {
        return responses(historyRepository.findAll());
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    public List<HistoryResponse> getInfo() {
        User user = currentUser.require();
        return responses(historyRepository.findAllByUser(user));
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    public List<HistoryResponse> myReturnHistory() {
        User user = currentUser.require();
        return responses(historyRepository.findAllByUserAndReturnDeviceIdIsNotNull(user));
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    public List<HistoryResponse> myRequestBorrowHistory() {
        User user = currentUser.require();
        return responses(historyRepository.findAllByUserAndRequestBorrowIdIsNotNull(user));
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    public List<HistoryResponse> myErrorReportHistory() {
        User user = currentUser.require();
        return responses(historyRepository.findAllByUserAndErrorReportIdIsNotNull(user));
    }

    @PreAuthorize("hasRole('ADMIN')")
    public List<HistoryResponse> getAllRequestBorrowHistory() {
        return responses(historyRepository.findAllByRequestBorrowIdIsNotNull());
    }

    @PreAuthorize("hasRole('ADMIN')")
    public List<HistoryResponse> getAllReturnHistory() {
        return responses(historyRepository.findAllByReturnDeviceIdIsNotNull());
    }

    @PreAuthorize("hasRole('ADMIN')")
    public List<HistoryResponse> getAllErrorHistory() {
        return responses(historyRepository.findAllByErrorReportIdIsNotNull());
    }

    private List<HistoryResponse> responses(List<History> histories) {
        return histories.stream().map(mapper::toHistoryResponse)
                .sorted(Comparator.comparing(HistoryResponse::getBorrowDate).reversed())
                .toList();
    }
}
