package hr.dto;

import java.math.BigDecimal;

/**
 * leave_types 테이블의 휴가 유형 정보를 담는 DTO.
 *
 * ADM-09에서 휴가 유형명, 유급 여부와 연간 한도를 표시하고 저장할 때 사용한다.
 */
public record LeaveTypeDTO(

        // 휴가 유형 고유번호 (PRIMARY KEY)
        int leaveTypeId,

        // 휴가 유형명 (예: 연차, 병가)
        String leaveName,

        // 유급 여부 (paid_flag)
        boolean paid,

        // 연간 사용 한도. NULL이면 화면에 무제한으로 표시한다.
        BigDecimal annualLimit,

        // 휴가 유형 활성 여부 (is_active)
        boolean active
) {}