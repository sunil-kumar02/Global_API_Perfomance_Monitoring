package org.example.store;

import org.example.model.ApiResult;
import org.example.model.LatencyStats;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** SQLite storage for API measurements. */
public class ResultStore implements AutoCloseable {

    /** Rows saved before runs existed. They come from a different test shape, so stats ignore them. */
    private static final String LEGACY_RUN = "0000-legacy";

    private final Connection conn;

    public ResultStore(String dbPath) {
        try {
            Path parent = Path.of(dbPath).toAbsolutePath().getParent();
            // isDirectory follows symlinks (e.g. macOS /tmp), which createDirectories does not accept.
            if (parent != null && !Files.isDirectory(parent)) {
                Files.createDirectories(parent);
            }
            conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
            try (Statement st = conn.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS api_results ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                        + "run_id TEXT NOT NULL DEFAULT '" + LEGACY_RUN + "',"
                        + "api_name TEXT NOT NULL,"
                        + "username TEXT NOT NULL DEFAULT '',"
                        + "url TEXT NOT NULL,"
                        + "ts TEXT NOT NULL,"
                        + "status_code INTEGER NOT NULL,"
                        + "response_time_ms INTEGER NOT NULL,"
                        + "size_bytes INTEGER NOT NULL,"
                        + "valid_json INTEGER NOT NULL,"
                        + "success INTEGER NOT NULL,"
                        + "error TEXT)");
                // Databases created by the first version lack these columns.
                addColumnIfMissing(st, "run_id", "TEXT NOT NULL DEFAULT '" + LEGACY_RUN + "'");
                addColumnIfMissing(st, "username", "TEXT NOT NULL DEFAULT ''");
                st.execute("CREATE INDEX IF NOT EXISTS idx_run_api ON api_results(run_id, api_name)");
            }
        } catch (Exception e) {
            throw new IllegalStateException("Cannot open database " + dbPath, e);
        }
    }

    private void addColumnIfMissing(Statement st, String column, String ddl) throws SQLException {
        try (ResultSet rs = st.executeQuery("PRAGMA table_info(api_results)")) {
            while (rs.next()) {
                if (column.equals(rs.getString("name"))) {
                    return;
                }
            }
        }
        try (Statement alter = conn.createStatement()) {
            alter.execute("ALTER TABLE api_results ADD COLUMN " + column + " " + ddl);
        }
    }

    public synchronized void save(ApiResult r) {
        String sql = "INSERT INTO api_results(run_id,api_name,username,url,ts,status_code,response_time_ms,"
                + "size_bytes,valid_json,success,error) VALUES(?,?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, r.runId());
            ps.setString(2, r.apiName());
            ps.setString(3, r.username());
            ps.setString(4, r.url());
            ps.setString(5, r.timestamp().toString());
            ps.setInt(6, r.statusCode());
            ps.setLong(7, r.responseTimeMs());
            ps.setLong(8, r.sizeBytes());
            ps.setInt(9, r.validJson() ? 1 : 0);
            ps.setInt(10, r.isSuccess() ? 1 : 0);
            ps.setString(11, r.error());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot save result", e);
        }
    }

    /**
     * Latency stats per API for every run, oldest run first. Within a run, each API's stats cover all
     * users. Latency uses successful calls only; failed calls are counted separately.
     */
    public synchronized Map<String, List<LatencyStats>> statsByRun() {
        // run -> api -> response times / failure count
        Map<String, Map<String, List<Long>>> times = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> failures = new LinkedHashMap<>();
        String sql = "SELECT run_id, api_name, response_time_ms, success FROM api_results "
                + "WHERE run_id <> ? ORDER BY run_id, api_name, id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, LEGACY_RUN);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String run = rs.getString(1);
                    String api = rs.getString(2);
                    List<Long> list = times.computeIfAbsent(run, k -> new LinkedHashMap<>())
                            .computeIfAbsent(api, k -> new ArrayList<>());
                    Map<String, Integer> runFailures = failures.computeIfAbsent(run, k -> new LinkedHashMap<>());
                    runFailures.putIfAbsent(api, 0);
                    if (rs.getInt(4) == 1) {
                        list.add(rs.getLong(3));
                    } else {
                        runFailures.merge(api, 1, Integer::sum);
                    }
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot compute stats", e);
        }
        Map<String, List<LatencyStats>> out = new LinkedHashMap<>();
        times.forEach((run, apis) -> {
            List<LatencyStats> stats = new ArrayList<>();
            apis.forEach((api, list) -> stats.add(LatencyStats.compute(api, list, failures.get(run).get(api))));
            out.put(run, stats);
        });
        return out;
    }

    @Override
    public void close() {
        try {
            conn.close();
        } catch (SQLException ignored) {
            // nothing useful to do
        }
    }
}
