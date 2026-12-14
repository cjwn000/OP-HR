package hr.payroll;

import hr.dao.ScreenDAO;
import hr.db.DBConnection;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.*;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * ADM-15 급여 계산. 근태·기본급 이력·직원별 수당·공제 항목으로 한 직원의 월 급여를 계산해 DRAFT 로 저장한다.
 * 항목명은 payroll_details.item_name_snapshot 에 복사해 두어 기준이 바뀌어도 확정 명세는 그대로다.
 */
public final class PayrollCalculator {

    private static final BigDecimal MONTHLY_HOURS = BigDecimal.valueOf(209);
    private static final BigDecimal SIXTY = BigDecimal.valueOf(60);

    private record Item(Integer typeId, String itemType, String name, BigDecimal amount) {
    }

    private PayrollCalculator() {
    }

    /**
     * 계산 대상: 해당 월에 하루라도 재직한 직원.
     * shortcut: 퇴사일 컬럼이 없어 퇴사자는 그 달 근태 기록이 있을 때만 포함한다. 퇴사일 컬럼이 생기면 그 값으로 바꿀 것.
     */
    public static List<Integer> targets(YearMonth m, int deptId) throws SQLException {
        List<Integer> ids = new ArrayList<>();
        for (Object[] r : ScreenDAO.query(
                "SELECT e.employee_id FROM employees e WHERE e.hire_date<=? AND (?=0 OR e.dept_id=?) "
                        + "AND (e.status<>'RESIGNED' OR EXISTS (SELECT 1 FROM attendance a "
                        + " WHERE a.employee_id=e.employee_id AND a.work_date BETWEEN ? AND ?)) ORDER BY e.employee_no",
                m.atEndOfMonth(), deptId, deptId, m.atDay(1), m.atEndOfMonth()))
            ids.add(((Number) r[0]).intValue());
        return ids;
    }

    /** 한 직원의 급여를 계산해 DRAFT 로 저장한다. 이미 CONFIRMED/PAID 면 건드리지 않고 false. */
    public static boolean calculate(int employeeId, YearMonth m) throws SQLException {
        LocalDate first = m.atDay(1), last = m.atEndOfMonth();

        List<Object[]> existing = ScreenDAO.query(
                "SELECT payroll_id, status FROM payroll WHERE employee_id=? AND pay_year_month=?", employeeId, m.toString());
        if (!existing.isEmpty() && !"DRAFT".equals(existing.get(0)[1])) return false;
        Integer payrollId = existing.isEmpty() ? null : ((Number) existing.get(0)[0]).intValue();

        // ① 기본급: 해당 월에 유효한 이력 (없으면 직급 기준 기본급)
        Object[] info = ScreenDAO.query(
                "SELECT COALESCE((SELECT sh.base_salary FROM salary_history sh WHERE sh.employee_id=e.employee_id "
                        + " AND sh.effective_from<=? AND (sh.effective_to IS NULL OR sh.effective_to>=?) "
                        + " ORDER BY sh.effective_from DESC LIMIT 1), p.base_salary, 0), t.pay_type "
                        + "FROM employees e JOIN positions p ON e.position_id=p.position_id "
                        + "JOIN employment_types t ON e.employment_type_id=t.employment_type_id WHERE e.employee_id=?",
                last, first, employeeId).get(0);
        BigDecimal salary = new BigDecimal(info[0].toString());
        boolean hourly = "HOURLY".equals(info[1]);

        // ② 근태 집계
        Object[] att = ScreenDAO.query(
                "SELECT COALESCE(SUM(work_minutes),0), COALESCE(SUM(overtime_minutes),0), "
                        + "COALESCE(SUM(night_minutes),0), COALESCE(SUM(status='ABSENT'),0) "
                        + "FROM attendance WHERE employee_id=? AND work_date BETWEEN ? AND ?",
                employeeId, first, last).get(0);
        long work = num(att[0]), overtime = num(att[1]), night = num(att[2]);
        BigDecimal absent = new BigDecimal(att[3].toString());

        BigDecimal base = hourly ? floor(salary.multiply(BigDecimal.valueOf(work)).divide(SIXTY, 4, RoundingMode.DOWN)) : salary;
        BigDecimal hourlyWage = hourly ? salary : salary.divide(MONTHLY_HOURS, 4, RoundingMode.DOWN);

        List<Item> items = new ArrayList<>();
        items.add(new Item(null, "BASE", "기본급", floor(base)));

        // ③ 무급휴가·결근 일할 공제 (월급제만)
        if (!hourly) {
            BigDecimal unpaid = new BigDecimal(ScreenDAO.query(
                    "SELECT COALESCE(SUM(lr.used_days),0) FROM leave_requests lr "
                            + "JOIN leave_types lt ON lr.leave_type_id=lt.leave_type_id "
                            + "WHERE lr.employee_id=? AND lr.status='APPROVED' AND lt.paid_flag=FALSE "
                            + "AND lr.start_date BETWEEN ? AND ?",
                    employeeId, first, last).get(0)[0].toString());
            BigDecimal days = unpaid.add(absent);
            if (days.signum() > 0) items.add(new Item(null, "DEDUCTION", "무급휴가·결근 공제",
                    floor(salary.multiply(days).divide(BigDecimal.valueOf(weekdays(m)), 4, RoundingMode.DOWN))));
        }

        // ④ 수당 (직원별 적용, 해당 월과 기간이 겹치는 것)
        BigDecimal taxable = BigDecimal.ZERO;
        for (Object[] r : ScreenDAO.query(
                "SELECT at.allowance_type_id, at.allowance_name, at.calculation_type, at.default_amount, at.multiplier, "
                        + "at.taxable_flag, ea.amount_override FROM employee_allowances ea "
                        + "JOIN allowance_types at ON ea.allowance_type_id=at.allowance_type_id "
                        + "WHERE ea.employee_id=? AND ea.is_active=TRUE AND at.is_active=TRUE "
                        + "AND at.calculation_type NOT LIKE 'DEDUCT%' "
                        + "AND ea.effective_from<=? AND (ea.effective_to IS NULL OR ea.effective_to>=?)",
                employeeId, last, first)) {
            BigDecimal amt = amount((String) r[2], base, hourlyWage, dec(r[4]), dec(r[3]), dec(r[6]), overtime, night);
            if (amt.signum() == 0) continue;
            if (Boolean.TRUE.equals(r[5])) taxable = taxable.add(amt);
            items.add(new Item(((Number) r[0]).intValue(), "ALLOWANCE", (String) r[1], amt));
        }

        // ⑤ 공제 (활성 공제 항목 전 직원 자동 적용, 직원별 개별금액 우선)
        BigDecimal taxBase = base.add(taxable);
        for (Object[] r : ScreenDAO.query(
                "SELECT at.allowance_type_id, at.allowance_name, at.calculation_type, at.default_amount, at.multiplier, "
                        + "(SELECT ea.amount_override FROM employee_allowances ea WHERE ea.employee_id=? "
                        + " AND ea.allowance_type_id=at.allowance_type_id AND ea.is_active=TRUE "
                        + " AND ea.effective_from<=? AND (ea.effective_to IS NULL OR ea.effective_to>=?) "
                        + " ORDER BY ea.effective_from DESC LIMIT 1) "
                        + "FROM allowance_types at WHERE at.is_active=TRUE AND at.calculation_type LIKE 'DEDUCT%' "
                        + "ORDER BY at.allowance_type_id",
                employeeId, last, first)) {
            BigDecimal amt = amount((String) r[2], taxBase, hourlyWage, dec(r[4]), dec(r[3]), dec(r[5]), overtime, night);
            if (amt.signum() != 0) items.add(new Item(((Number) r[0]).intValue(), "DEDUCTION", (String) r[1], amt));
        }

        BigDecimal allowanceTotal = sum(items, "ALLOWANCE"), deductionTotal = sum(items, "DEDUCTION");
        BigDecimal baseAmount = sum(items, "BASE");
        BigDecimal net = baseAmount.add(allowanceTotal).subtract(deductionTotal);

        return save(employeeId, m, payrollId, baseAmount, allowanceTotal, deductionTotal, net, items);
    }

    /** ⑥⑦ 급여 + 상세 스냅샷 저장 (직원별 트랜잭션) */
    private static boolean save(int employeeId, YearMonth m, Integer payrollId, BigDecimal base, BigDecimal allowance,
                                BigDecimal deduction, BigDecimal net, List<Item> items) throws SQLException {
        try (Connection c = DBConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                int id;
                if (payrollId == null) {
                    try (PreparedStatement p = c.prepareStatement(
                            "INSERT INTO payroll(employee_id,pay_year_month,base_amount,allowance_total,deduction_total,"
                                    + "net_amount,status) VALUES(?,?,?,?,?,?,'DRAFT')", Statement.RETURN_GENERATED_KEYS)) {
                        set(p, employeeId, m.toString(), base, allowance, deduction, net);
                        p.executeUpdate();
                        try (ResultSet k = p.getGeneratedKeys()) {
                            k.next();
                            id = k.getInt(1);
                        }
                    }
                } else {
                    id = payrollId;
                    try (PreparedStatement p = c.prepareStatement(
                            "UPDATE payroll SET base_amount=?, allowance_total=?, deduction_total=?, net_amount=? "
                                    + "WHERE payroll_id=? AND status='DRAFT'")) {
                        set(p, base, allowance, deduction, net, id);
                        if (p.executeUpdate() == 0) { // 그 사이 확정됨
                            c.rollback();
                            return false;
                        }
                    }
                    try (PreparedStatement p = c.prepareStatement("DELETE FROM payroll_details WHERE payroll_id=?")) {
                        set(p, id);
                        p.executeUpdate();
                    }
                }

                try (PreparedStatement p = c.prepareStatement(
                        "INSERT INTO payroll_details(payroll_id,allowance_type_id,item_type,item_name_snapshot,amount) "
                                + "VALUES(?,?,?,?,?)")) {
                    for (Item it : items) {
                        set(p, id, it.typeId(), it.itemType(), it.name(), it.amount());
                        p.addBatch();
                    }
                    p.executeBatch();
                }

                c.commit();
                return true;

            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    /**
     * 수당·공제 1건 금액 (원 미만 절사).
     * 개별금액이 있으면 그대로 쓴다(PERCENT 도 금액 고정). DEDUCT_PERCENT 는 base 자리에 과세총액을 넘긴다.
     */
    static BigDecimal amount(String type, BigDecimal base, BigDecimal hourlyWage, BigDecimal multiplier,
                             BigDecimal defaultAmount, BigDecimal override, long overtimeMinutes, long nightMinutes) {
        if (override != null) return floor(override);

        BigDecimal mul = multiplier == null ? BigDecimal.ZERO : multiplier;
        BigDecimal result = switch (type) {
            case "FIXED", "DEDUCT_FIXED" -> defaultAmount == null ? BigDecimal.ZERO : defaultAmount;
            case "PERCENT", "DEDUCT_PERCENT" -> base.multiply(mul);
            case "OVERTIME_RATE" -> hourlyWage.multiply(mul).multiply(BigDecimal.valueOf(overtimeMinutes))
                    .divide(SIXTY, 4, RoundingMode.DOWN);
            case "NIGHT_RATE" -> hourlyWage.multiply(mul).multiply(BigDecimal.valueOf(nightMinutes))
                    .divide(SIXTY, 4, RoundingMode.DOWN);
            default -> BigDecimal.ZERO;
        };
        return floor(result);
    }

    /** 해당 월 평일 수 (무급·결근 일할 계산 기준) */
    static int weekdays(YearMonth m) {
        int n = 0;
        for (LocalDate d = m.atDay(1); !d.isAfter(m.atEndOfMonth()); d = d.plusDays(1))
            if (d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY) n++;
        return n;
    }

    private static BigDecimal floor(BigDecimal v) {
        return v.setScale(0, RoundingMode.DOWN);
    }

    private static BigDecimal sum(List<Item> items, String itemType) {
        return items.stream().filter(i -> i.itemType().equals(itemType))
                .map(Item::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal dec(Object o) {
        return o == null ? null : new BigDecimal(o.toString());
    }

    private static long num(Object o) {
        return ((Number) o).longValue();
    }

    private static void set(PreparedStatement p, Object... args) throws SQLException {
        for (int i = 0; i < args.length; i++) p.setObject(i + 1, args[i]);
    }
}
