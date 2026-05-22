package com.huawei.tool.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.HashMap;
import java.util.Map;

@Service
public class ThresholdService {

    private static final String KEY_PSP      = "hw_psp_threshold";
    private static final String KEY_STANDARD = "hw_standard_threshold";

    private final JdbcTemplate jdbcTemplate;

    public ThresholdService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    public void initTable() {
        jdbcTemplate.execute(
                "CREATE TABLE IF NOT EXISTS t_profit_config (" +
                "    config_key   VARCHAR(64)  NOT NULL PRIMARY KEY," +
                "    config_value VARCHAR(255) NOT NULL DEFAULT '0'" +
                ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
        );
        jdbcTemplate.update(
                "INSERT IGNORE INTO t_profit_config (config_key, config_value) VALUES (?, ?)",
                KEY_PSP, "0"
        );
        jdbcTemplate.update(
                "INSERT IGNORE INTO t_profit_config (config_key, config_value) VALUES (?, ?)",
                KEY_STANDARD, "0"
        );
    }

    public Map<String, Object> getThresholds() {
        double psp      = queryDouble(KEY_PSP);
        double standard = queryDouble(KEY_STANDARD);
        Map<String, Object> result = new HashMap<>();
        result.put("hwPspThreshold", psp);
        result.put("hwStandardThreshold", standard);
        return result;
    }

    public void setThresholds(double hwPspThreshold, double hwStandardThreshold) {
        jdbcTemplate.update(
                "UPDATE t_profit_config SET config_value = ? WHERE config_key = ?",
                String.valueOf(hwPspThreshold), KEY_PSP
        );
        jdbcTemplate.update(
                "UPDATE t_profit_config SET config_value = ? WHERE config_key = ?",
                String.valueOf(hwStandardThreshold), KEY_STANDARD
        );
    }

    private double queryDouble(String key) {
        String val = jdbcTemplate.queryForObject(
                "SELECT config_value FROM t_profit_config WHERE config_key = ?",
                String.class, key
        );
        if (val == null || val.trim().isEmpty()) return 0.0;
        try {
            return Double.parseDouble(val.trim());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }
}
