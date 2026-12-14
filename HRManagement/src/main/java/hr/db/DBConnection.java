package hr.db;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

/**
 * DB 연결을 제공하는 공통 클래스.
 *
 * [변경 전] getConnection()을 부를 때마다 Aiven 서버에 새로 접속했다.
 *          (SSL 연결 + 로그인 → 쿼리 1개당 0.3~1초 이상)
 *
 * [변경 후] HikariCP 연결 풀을 사용한다.
 *          처음에 만들어 둔 연결을 빌려 쓰고 돌려주기 때문에 빠르다.
 *
 * 사용 방법은 기존과 똑같다.
 *     try (Connection conn = DBConnection.getConnection()) { ... }
 * try-with-resources로 close()하면 연결이 끊기지 않고 풀로 반납된다.
 */
public class DBConnection {

    // 프로그램 전체에서 하나만 사용하는 연결 풀
    private static HikariDataSource dataSource;

    // 외부에서 객체 생성 금지
    private DBConnection() {
    }

    /**
     * 풀에서 연결 하나를 빌려온다.
     * 사용 후 반드시 close()해야 풀로 반납된다.
     */
    public static Connection getConnection() throws SQLException {
        return getDataSource().getConnection();
    }

    /**
     * 처음 호출될 때 한 번만 연결 풀을 만든다.
     * synchronized: 여러 스레드가 동시에 불러도 풀은 하나만 만들어진다.
     */
    private static synchronized HikariDataSource getDataSource()
            throws SQLException {

        if (dataSource != null) {
            return dataSource;
        }

        Properties properties = loadProperties();

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(properties.getProperty("db.url"));
        config.setUsername(properties.getProperty("db.user"));
        config.setPassword(properties.getProperty("db.password"));

        // Aiven 무료 플랜은 동시 접속 수가 적고 팀원 5명이 같은 DB를 쓰므로
        // 한 프로그램당 연결 수를 작게 유지한다.
        config.setMaximumPoolSize(3);
        config.setMinimumIdle(1);

        // 연결을 기다리는 최대 시간 (10초)
        config.setConnectionTimeout(10_000);

        // 오래 쉬는 연결이 중간에 끊기지 않도록 5분마다 확인
        config.setKeepaliveTime(300_000);

        config.setPoolName("OP-HR-Pool");

        try {
            dataSource = new HikariDataSource(config);
        } catch (RuntimeException e) {
            throw new SQLException(
                    "DB 연결 풀을 만들 수 없습니다: " + e.getMessage(), e);
        }

        // 프로그램이 끝날 때 연결 풀을 정리한다.
        Runtime.getRuntime().addShutdownHook(
                new Thread(DBConnection::close));

        return dataSource;
    }

    /**
     * db.properties 파일을 읽는다. (기존 코드와 동일)
     */
    private static Properties loadProperties() throws SQLException {

        Properties properties = new Properties();

        try (InputStream input = DBConnection.class
                .getClassLoader()
                .getResourceAsStream("db.properties")) {

            if (input == null) {
                throw new SQLException("db.properties 파일을 찾을 수 없습니다.");
            }

            properties.load(input);

        } catch (IOException e) {
            throw new SQLException("DB 설정 파일을 읽을 수 없습니다.", e);
        }

        return properties;
    }

    /**
     * 연결 풀을 닫는다. (프로그램 종료 시 자동 호출)
     */
    public static synchronized void close() {
        if (dataSource != null) {
            dataSource.close();
            dataSource = null;
        }
    }
}
