package com.huawei.tool.service;

import com.huawei.tool.config.AppProperties;
import com.huawei.tool.dao.AdminUserDao;
import com.huawei.tool.dao.model.AdminUserRow;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.annotation.PostConstruct;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import java.util.Collections;
import java.util.List;

@Service
public class AuthService {

    private final AdminUserDao adminUserDao;
    private final JdbcTemplate jdbcTemplate;
    private final AppProperties appProperties;

    public AuthService(AdminUserDao adminUserDao,
                       JdbcTemplate jdbcTemplate,
                       AppProperties appProperties) {
        this.adminUserDao = adminUserDao;
        this.jdbcTemplate = jdbcTemplate;
        this.appProperties = appProperties;
    }

    @PostConstruct
    public void initAdminTable() {
        jdbcTemplate.execute(
                "CREATE TABLE IF NOT EXISTS t_profit_admin_user (" +
                "  id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY," +
                "  user_id     VARCHAR(128) NOT NULL," +
                "  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                "  UNIQUE KEY uk_user_id (user_id)" +
                ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
        );
        List<String> defaults = appProperties.getDefaultAdmins();
        for (String uid : defaults) {
            if (uid != null && !uid.trim().isEmpty()) {
                adminUserDao.insertIgnore(uid.trim());
            }
        }
    }

    public String currentUserId(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return "";
        for (Cookie c : cookies) {
            if ("userId".equals(c.getName()) && c.getValue() != null) {
                return c.getValue().trim();
            }
        }
        return "";
    }

    public boolean isAdmin(String userId) {
        if (userId == null || userId.trim().isEmpty()) return false;
        return adminUserDao.countByUserId(userId.trim()) > 0;
    }

    public boolean isAdmin(HttpServletRequest request) {
        return isAdmin(currentUserId(request));
    }

    public void ensureAdmin(HttpServletRequest request) {
        if (!isAdmin(request)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "无管理员权限");
        }
    }

    public List<AdminUserRow> listAdmins() {
        List<AdminUserRow> rows = adminUserDao.listAll();
        return rows != null ? rows : Collections.emptyList();
    }

    public void addAdmin(String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            throw new IllegalArgumentException("userId 不能为空");
        }
        adminUserDao.insertIgnore(userId.trim());
    }

    public void removeAdmin(String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            throw new IllegalArgumentException("userId 不能为空");
        }
        adminUserDao.deleteByUserId(userId.trim());
    }
}
