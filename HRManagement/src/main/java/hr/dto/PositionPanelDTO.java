package hr.dto;

import java.math.BigDecimal;

/**
 * positions 테이블의 직급 정보를 담는 DTO.
 *
 * ADM-06 직급 목록과 등록·수정 화면에서 사용한다.
 */
public record PositionPanelDTO(

        // 직급 고유번호 (PRIMARY KEY)
        int positionId,

        // 직급명
        String positionName,

        // 직급에 설정한 기준 기본급 (NULL 가능)
        BigDecimal baseSalary,

        // 직급 설명 (NULL 가능)
        String description,

        // 직급 활성 여부 (is_active)
        boolean active
) {}