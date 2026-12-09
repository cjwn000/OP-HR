package hr.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** ADM-12 승인·반려 내역의 한 행을 담는다. */
public record LeaveApprovalHistoryDTO(
        String employeeName,
        String leaveName,
        LocalDate startDate,
        LocalDate endDate,
        String reason,
        String status,
        String approverName,
        LocalDateTime processedAt
) {}