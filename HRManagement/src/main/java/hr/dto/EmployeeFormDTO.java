package hr.dto;

import java.time.LocalDate;

/**
 * ADM-03 직원 등록·수정 폼의 공통 정보를 담는 DTO.
 *
 * 부서·직급·고용형태는 저장에 필요한 참조 ID로 보관한다.
 * 신규 등록 시 직원 ID는 DB에서 생성한다.
 */
public record EmployeeFormDTO(
        int employeeId,
        String employeeNo,
        String name,
        String phone,
        String email,
        LocalDate hireDate,

        // 계약기간은 입력하지 않을 수 있다.
        LocalDate contractStart,
        LocalDate contractEnd,

        // 기준정보 테이블의 참조 ID
        int deptId,
        int positionId,
        int employmentTypeId
) {
    /**
     * 기존 상세 조회 결과를 수정 폼에서 사용하는 형식으로 변환한다.
     */
    public static EmployeeFormDTO from(EmployeeDTO employee) {
        return new EmployeeFormDTO(
                employee.getEmployeeId(),
                employee.getEmployeeNo(),
                employee.getName(),
                employee.getPhone(),
                employee.getEmail(),
                employee.getHireDate(),
                employee.getContractStart(),
                employee.getContractEnd(),
                employee.getDeptId(),
                employee.getPositionId(),
                employee.getEmploymentTypeId()
        );
    }

    /**
     * 기존 EmployeeService.register()에 전달할 직원 DTO를 만든다.
     */
    public EmployeeDTO toEmployeeDTO() {
        EmployeeDTO employee = new EmployeeDTO();
        employee.setEmployeeId(employeeId);
        employee.setEmployeeNo(employeeNo);
        employee.setName(name);
        employee.setPhone(phone);
        employee.setEmail(email);
        employee.setHireDate(hireDate);
        employee.setContractStart(contractStart);
        employee.setContractEnd(contractEnd);
        employee.setDeptId(deptId);
        employee.setPositionId(positionId);
        employee.setEmploymentTypeId(employmentTypeId);
        return employee;
    }
}