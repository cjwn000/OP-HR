package hr.dto;

import java.math.BigDecimal;

/**
 * allowance_types 테이블의 급여 기준 항목을 담는 DTO.
 *
 * ADM-10에서 항목의 계산 방식, 금액, 배율, 과세 여부를 관리할 때 사용한다.
 */
public record AllowanceTypeDTO(

        // 기준 항목 고유번호 (allowance_type_id)
        int id,

        // 화면에 표시할 항목명 (allowance_name)
        String name,

        // 계산 방식 (FIXED, HOURLY_MULTIPLIER, PERCENT 등)
        String calculationType,

        // 정액 방식 등에서 사용하는 기본 금액 (NULL 가능)
        BigDecimal defaultAmount,

        // 배율 또는 비율 계산에 사용하는 값 (NULL 가능)
        BigDecimal multiplier,

        // 과세 여부 (taxable_flag)
        boolean taxable,

        // 기준 항목 설명 (NULL 가능)
        String description,

        // 기준 항목 활성 여부 (is_active)
        boolean active
) {}