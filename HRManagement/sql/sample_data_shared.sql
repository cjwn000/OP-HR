-- =====================================================================
-- 공용 Aiven DB(defaultdb) 추가 샘플 데이터  (2026-11-29 추가, 장지원 화면 ADM-04/11/14/15/16 테스트용)
-- 공용 DB 에 이미 있는 employee_id 1~4(TEST0001~0004) 뒤에 이어서 넣는다.
-- INSERT IGNORE + ID 직접 지정 → 여러 번 실행해도 중복으로 쌓이지 않음
--
-- 추가 계정 (비밀번호는 SHA2(...,256) 해시 저장)
--   admin02 / admin1234  (ADMIN, 박부장)      ← 두 번째 관리자: '마지막 관리자 해제 금지' 테스트용
--   kim01   / user1234   (USER, 김대리, 개발팀 정규직)
--   lee01   / user1234   (USER, 이사원, 개발팀 계약직, 계약 만료 30일 이내 → 대시보드 카드)
--   choi01  / user1234   (USER, 최과장, 영업팀 정규직, 직책수당 개별금액 300,000)
--   jung01  / user1234   (USER, 정알바, 영업팀 시간제 HOURLY 시급 11,000)
--   oh01    / user1234   (USER, 오휴직, 휴직 ON_LEAVE)
--   한신입(E2026002)은 계정 없음 → ADM-04 계정 생성 테스트용
--
-- 근태: 2026-11-02 ~ 11-27 평일 자동 생성 + 실행일(CURDATE) 출근 기록
-- 급여: 2026-10 PAID 2건(kim01, choi01) → ADM-11 확정 월 수정 잠금 / USR-07 명세 확인용
-- =====================================================================

-- ---------- 기준정보 (공용 DB 에 없는 것만) ----------
INSERT IGNORE INTO departments (dept_id, dept_name, description) VALUES
(3, '영업팀', '국내 영업');

INSERT IGNORE INTO positions (position_id, position_name, base_salary, description) VALUES
(3, '과장', 4300000, NULL),
(4, '부장', 5500000, NULL);

INSERT IGNORE INTO employment_types (employment_type_id, type_name, pay_type, default_contract_months, description) VALUES
(3, '시간제', 'HOURLY', 6, '시급제');

INSERT IGNORE INTO work_schedules (schedule_id, schedule_name, start_time, end_time, break_minutes, effective_from) VALUES
(1, '주간 기본', '09:00:00', '18:00:00', 60, '2026-01-01'),
(2, '야간',      '22:00:00', '07:00:00', 60, '2026-01-01'),
(3, '파트타임',  '09:00:00', '14:00:00', 0,  '2026-01-01');

INSERT IGNORE INTO leave_types (leave_type_id, leave_name, paid_flag, annual_limit) VALUES
(1, '연차',     TRUE,  15.0),
(2, '반차',     TRUE,  NULL),
(3, '병가',     TRUE,  10.0),
(4, '무급휴가', FALSE, NULL);

INSERT IGNORE INTO allowance_types (allowance_type_id, allowance_name, calculation_type, default_amount, multiplier, taxable_flag, description) VALUES
(1, '식대',         'FIXED',          200000, NULL,   FALSE, '월 정액'),
(2, '연장근로수당', 'OVERTIME_RATE',  NULL,   1.5000, TRUE,  '통상시급×1.5×연장시간'),
(3, '야간근로수당', 'NIGHT_RATE',     NULL,   0.5000, TRUE,  '통상시급×0.5×야간시간'),
(4, '직책수당',     'PERCENT',        NULL,   0.1000, TRUE,  '기본급×10%'),
(5, '국민연금',     'DEDUCT_PERCENT', NULL,   0.0450, TRUE,  '과세총액×4.5%'),
(6, '소득세(간이)', 'DEDUCT_PERCENT', NULL,   0.0300, TRUE,  '과세총액×3% (예시)');

-- ---------- 직원 ----------
INSERT IGNORE INTO employees (employee_id, employee_no, name, phone, email, hire_date, contract_start, contract_end, employment_type_id, dept_id, position_id, status) VALUES
(5,  'E2018001', '박부장', '010-5555-0001', 'park@op-hr.com',  '2018-03-02', NULL,         NULL,         1, 1, 4, 'ACTIVE'),
(6,  'E2021001', '김대리', '010-5555-0002', 'kimd@op-hr.com',  '2021-04-01', NULL,         NULL,         1, 2, 2, 'ACTIVE'),
(7,  'E2025001', '이사원', '010-5555-0003', 'lees@op-hr.com',  '2025-01-02', '2025-01-02', '2026-12-20', 2, 2, 1, 'ACTIVE'),
(8,  'E2024001', '최과장', '010-5555-0004', 'choi@op-hr.com',  '2024-07-01', NULL,         NULL,         1, 3, 3, 'ACTIVE'),
(9,  'E2026001', '정알바', '010-5555-0005', 'jung@op-hr.com',  '2026-09-01', '2026-09-01', '2027-02-28', 3, 3, 1, 'ACTIVE'),
(10, 'E2026002', '한신입', '010-5555-0006', 'han@op-hr.com',   '2026-11-02', '2026-11-02', '2027-11-01', 2, 1, 1, 'ACTIVE'),
(11, 'E2019001', '오휴직', '010-5555-0007', 'oh@op-hr.com',    '2019-05-02', NULL,         NULL,         1, 2, 2, 'ON_LEAVE');

-- ---------- 계정 ----------
INSERT IGNORE INTO accounts (account_id, employee_id, username, password_hash, role) VALUES
(5,  5,  'admin02', SHA2('admin1234', 256), 'ADMIN'),
(6,  6,  'kim01',   SHA2('user1234', 256),  'USER'),
(7,  7,  'lee01',   SHA2('user1234', 256),  'USER'),
(8,  8,  'choi01',  SHA2('user1234', 256),  'USER'),
(9,  9,  'jung01',  SHA2('user1234', 256),  'USER'),
(10, 11, 'oh01',    SHA2('user1234', 256),  'USER');

-- ---------- 기본급 이력 (시간제는 시급) ----------
INSERT IGNORE INTO salary_history (salary_history_id, employee_id, base_salary, effective_from, effective_to, change_reason) VALUES
(1,  1,  3300000, '2026-11-14', NULL,         '입사'),
(2,  2,  2800000, '2026-11-14', NULL,         '입사'),
(3,  5,  5500000, '2018-03-02', NULL,         '입사'),
(4,  6,  3000000, '2021-04-01', '2025-12-31', '입사'),
(5,  6,  3300000, '2026-01-01', NULL,         '대리 승진'),
(6,  7,  2800000, '2025-01-02', NULL,         '입사'),
(7,  8,  4300000, '2024-07-01', NULL,         '입사'),
(8,  9,  11000,   '2026-09-01', NULL,         '입사(시급)'),
(9,  10, 2800000, '2026-11-02', NULL,         '입사'),
(10, 11, 3300000, '2019-05-02', NULL,         '입사');

-- ---------- 직원별 수당 ----------
INSERT IGNORE INTO employee_allowances (employee_allowance_id, employee_id, allowance_type_id, amount_override, effective_from) VALUES
(1,  1,  1, NULL,   '2026-11-14'),
(2,  2,  1, NULL,   '2026-11-14'),
(3,  2,  2, NULL,   '2026-11-14'),
(4,  5,  1, NULL,   '2018-03-02'),
(5,  5,  4, NULL,   '2018-03-02'),
(6,  6,  1, NULL,   '2021-04-01'),
(7,  6,  2, NULL,   '2021-04-01'),
(8,  7,  1, NULL,   '2025-01-02'),
(9,  7,  2, NULL,   '2025-01-02'),
(10, 8,  1, NULL,   '2024-07-01'),
(11, 8,  4, 300000, '2024-07-01'),
(12, 8,  2, NULL,   '2024-07-01'),
(13, 9,  3, NULL,   '2026-09-01'),
(14, 10, 1, NULL,   '2026-11-02');

-- ---------- 휴가 신청 ----------
INSERT IGNORE INTO leave_requests (leave_id, employee_id, leave_type_id, start_date, end_date, used_days, reason, status, approver_id, requested_at, processed_at) VALUES
(1, 6, 1, '2026-11-20', '2026-11-21', 2.0, '가족 행사', 'APPROVED', 1,    '2026-11-10 14:02:00', '2026-11-10 16:00:00'),
(2, 7, 4, '2026-11-13', '2026-11-13', 1.0, '개인 사정', 'APPROVED', 1,    '2026-11-09 09:15:00', '2026-11-09 11:00:00'),
(3, 2, 1, '2026-12-10', '2026-12-11', 2.0, '여행',      'PENDING',  NULL, '2026-11-26 10:11:00', NULL),
(4, 8, 3, '2026-12-03', '2026-12-03', 1.0, '병원 진료', 'PENDING',  NULL, '2026-11-27 18:40:00', NULL),
(5, 6, 2, '2026-12-05', '2026-12-05', 0.5, '오후 반차', 'PENDING',  NULL, '2026-11-28 09:30:00', NULL);

-- ---------- 근태: 11/02 ~ 11/27 평일 (주간 기본) ----------
INSERT IGNORE INTO attendance (employee_id, schedule_id, work_date, clock_in, clock_out, break_minutes, work_minutes, overtime_minutes, night_minutes, status)
WITH RECURSIVE days(d) AS (
    SELECT DATE '2026-11-02' UNION ALL SELECT d + INTERVAL 1 DAY FROM days WHERE d < '2026-11-27'
), emps(id) AS (
    SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 10
), base AS (
    SELECT e.id, d.d,
           TIMESTAMP(d.d) + INTERVAL (520 + MOD(e.id * 7 + DAY(d.d) * 13, 35)) MINUTE AS cin,
           TIMESTAMP(d.d) + INTERVAL (1080 + MOD(e.id * 11 + DAY(d.d) * 17, 150)) MINUTE AS cout
    FROM emps e JOIN days d ON WEEKDAY(d.d) < 5
    WHERE NOT (e.id = 6 AND d.d IN ('2026-11-20', '2026-11-21'))
      AND NOT (e.id = 7 AND d.d = '2026-11-13')
      AND NOT (e.id = 8 AND d.d = '2026-11-25')
      AND NOT (e.id IN (1, 2) AND d.d < '2026-11-14')
)
SELECT id, 1, d, cin, cout, 60,
       TIMESTAMPDIFF(MINUTE, cin, cout) - 60,
       GREATEST(0, TIMESTAMPDIFF(MINUTE, cin, cout) - 60 - 480),
       0,
       IF(TIME(cin) > '09:00:00', 'LATE', 'NORMAL')
FROM base;

-- 시간제 정알바: 월·수·금 파트타임 09:00~14:00
INSERT IGNORE INTO attendance (employee_id, schedule_id, work_date, clock_in, clock_out, break_minutes, work_minutes, overtime_minutes, night_minutes, status)
WITH RECURSIVE days(d) AS (
    SELECT DATE '2026-11-02' UNION ALL SELECT d + INTERVAL 1 DAY FROM days WHERE d < '2026-11-27'
)
SELECT 9, 3, d, TIMESTAMP(d, '08:55:00'), TIMESTAMP(d, '14:00:00'), 0, 305, 5, 0, 'NORMAL'
FROM days WHERE WEEKDAY(d) IN (0, 2, 4);

-- 휴가(LEAVE)·결근(ABSENT)
INSERT IGNORE INTO attendance (employee_id, schedule_id, work_date, break_minutes, status, edited_by) VALUES
(6, 1, '2026-11-20', 60, 'LEAVE',  1),
(6, 1, '2026-11-21', 60, 'LEAVE',  1),
(7, 1, '2026-11-13', 60, 'LEAVE',  1),
(8, 1, '2026-11-25', 60, 'ABSENT', 1);

-- 실행일(오늘) 출근 기록 → 대시보드 '오늘 출근 / 지각' 카드
INSERT IGNORE INTO attendance (employee_id, schedule_id, work_date, clock_in, break_minutes, status) VALUES
(1, 1, CURDATE(), TIMESTAMP(CURDATE(), '08:52:00'), 60, 'NORMAL'),
(2, 1, CURDATE(), TIMESTAMP(CURDATE(), '08:47:00'), 60, 'NORMAL'),
(5, 1, CURDATE(), TIMESTAMP(CURDATE(), '08:30:00'), 60, 'NORMAL'),
(6, 1, CURDATE(), TIMESTAMP(CURDATE(), '08:58:00'), 60, 'NORMAL'),
(7, 1, CURDATE(), TIMESTAMP(CURDATE(), '09:12:00'), 60, 'LATE');

-- ---------- 2026-10 지급 완료 급여 (확정 월 잠금 / 사용자 명세 확인용) ----------
-- 김대리: 기본급 3,300,000 + 식대 200,000(비과세) − 국민연금 148,500 − 소득세 99,000
-- 최과장: 기본급 4,300,000 + 식대 200,000 + 직책수당 300,000(과세) − 국민연금 207,000 − 소득세 138,000
INSERT IGNORE INTO payroll (payroll_id, employee_id, pay_year_month, base_amount, allowance_total, deduction_total, net_amount, status, confirmed_at) VALUES
(1, 6, '2026-10', 3300000, 200000, 247500, 3252500, 'PAID', '2026-10-25 10:00:00'),
(2, 8, '2026-10', 4300000, 500000, 345000, 4455000, 'PAID', '2026-10-25 10:00:00');

INSERT IGNORE INTO payroll_details (detail_id, payroll_id, allowance_type_id, item_type, item_name_snapshot, amount) VALUES
(1, 1, NULL, 'BASE',      '기본급',       3300000),
(2, 1, 1,    'ALLOWANCE', '식대',         200000),
(3, 1, 5,    'DEDUCTION', '국민연금',     148500),
(4, 1, 6,    'DEDUCTION', '소득세(간이)', 99000),
(5, 2, NULL, 'BASE',      '기본급',       4300000),
(6, 2, 1,    'ALLOWANCE', '식대',         200000),
(7, 2, 4,    'ALLOWANCE', '직책수당',     300000),
(8, 2, 5,    'DEDUCTION', '국민연금',     207000),
(9, 2, 6,    'DEDUCTION', '소득세(간이)', 138000);

-- ---------- 공지 ----------
INSERT IGNORE INTO notices (notice_id, author_account_id, title, content, is_pinned) VALUES
(1, 1, '12월 급여 지급일 안내', '12월 급여는 12/24(목)에 지급됩니다.', TRUE),
(2, 1, '연말 근무표 변경',      '12/24~12/31 은 09:00~17:00 단축 근무입니다.', TRUE),
(3, 1, '사내 보안교육 일정',    '12/03 14시 대회의실에서 진행합니다.', FALSE);
