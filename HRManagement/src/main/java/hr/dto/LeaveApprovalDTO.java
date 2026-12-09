package hr.dto;

import java.time.LocalDate;

/** ADM-12 승인 대기 목록에 표시할 휴가 신청 한 건. */
public record LeaveApprovalDTO(
        int id,                 // 처리할 휴가 신청 ID
        String employeeName,    // 신청 직원 이름
        String leaveName,       // 휴가 유형명
        LocalDate startDate,    // 휴가 시작일
        LocalDate endDate,      // 휴가 종료일
        String reason           // 신청 사유
) {}