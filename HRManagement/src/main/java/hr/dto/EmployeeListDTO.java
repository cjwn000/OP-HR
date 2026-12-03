package hr.dto;

import java.time.LocalDate;

/**
 * ADM-02 직원 목록에 표시할 한 행의 데이터를 저장하는 DTO.
 *
 * 직원의 사번, 이름, 연락처, 입사일, 계약 종료일, 재직상태를 보관한다.
 * 부서·직급·고용형태는 조회 시 조인으로 가져온 이름을 보관한다.
 * 직원 고유번호는 ADM-03 직원 수정 창을 열 때 사용한다.
 */
public record EmployeeListDTO(

        // 직원 고유번호 (employees 테이블의 PRIMARY KEY)
        int employeeId,

        // 직원 사번
        String employeeNo,

        // 직원 이름
        String name,

        // 부서명 (departments.dept_name)
        String department,

        // 직급명 (positions.position_name)
        String position,

        // 고용형태명 (employment_types.type_name)
        String employmentType,

        // 전화번호
        String phone,

        // 입사일
        LocalDate hireDate,

        // 근로계약 종료일 (NULL 가능)
        LocalDate contractEnd,

        // 재직상태 코드 (ACTIVE / ON_LEAVE / RESIGNED)
        String status
) {}