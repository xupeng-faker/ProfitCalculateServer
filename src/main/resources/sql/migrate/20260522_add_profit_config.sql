-- 新增阈值配置表，用于存储硬件制毛阈值配置项
CREATE TABLE IF NOT EXISTS t_profit_config (
    config_key   VARCHAR(64)  NOT NULL PRIMARY KEY,
    config_value VARCHAR(255) NOT NULL DEFAULT '0'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT IGNORE INTO t_profit_config (config_key, config_value) VALUES ('hw_psp_threshold', '0');
INSERT IGNORE INTO t_profit_config (config_key, config_value) VALUES ('hw_standard_threshold', '0');
