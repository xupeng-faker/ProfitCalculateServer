package com.huawei.tool.controller;

import com.huawei.tool.service.AuthService;
import com.huawei.tool.service.CostExcelImportService;
import com.huawei.tool.service.ThresholdService;
import com.huawei.tool.service.CostExcelImportService.CostImportResult;
import com.huawei.tool.service.ProductCostManageService;
import com.huawei.tool.dao.model.AdminUserRow;
import com.huawei.tool.dao.model.TaskRow;
import com.huawei.tool.service.OrderDetailManageService;
import com.huawei.tool.service.SummaryReportManageService;
import com.huawei.tool.service.TaskManageService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.huawei.tool.dao.model.CostRow;
import com.huawei.tool.dao.model.OrderDetailPageItem;

import javax.servlet.http.HttpServletRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ProfitApiController {

    private final TaskManageService taskManageService;
    private final OrderDetailManageService orderDetailManageService;
    private final SummaryReportManageService summaryReportManageService;
    private final CostExcelImportService costExcelImportService;
    private final ProductCostManageService productCostManageService;
    private final AuthService authService;
    private final ThresholdService thresholdService;

    public ProfitApiController(
            TaskManageService taskManageService,
            OrderDetailManageService orderDetailManageService,
            SummaryReportManageService summaryReportManageService,
            CostExcelImportService costExcelImportService,
            ProductCostManageService productCostManageService,
            AuthService authService,
            ThresholdService thresholdService) {
        this.taskManageService = taskManageService;
        this.orderDetailManageService = orderDetailManageService;
        this.summaryReportManageService = summaryReportManageService;
        this.costExcelImportService = costExcelImportService;
        this.productCostManageService = productCostManageService;
        this.authService = authService;
        this.thresholdService = thresholdService;
    }

    // ---- 鉴权相关接口 ----

    @GetMapping("/auth/me")
    public Map<String, Object> authMe(HttpServletRequest request) {
        String userId = authService.currentUserId(request);
        boolean admin = authService.isAdmin(userId);
        Map<String, Object> result = new HashMap<>();
        result.put("userId", userId);
        result.put("admin", admin);
        return result;
    }

    // ---- 阈值配置接口 ----

    @GetMapping("/config/thresholds")
    public Map<String, Object> getThresholds() {
        return thresholdService.getThresholds();
    }

    @PutMapping("/config/thresholds")
    public void setThresholds(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        authService.ensureAdmin(request);
        double psp      = toDouble(body.get("hwPspThreshold"));
        double standard = toDouble(body.get("hwStandardThreshold"));
        thresholdService.setThresholds(psp, standard);
    }

    private static double toDouble(Object value) {
        if (value == null) return 0.0;
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    @GetMapping("/admin/users")
    public List<AdminUserRow> listAdminUsers(HttpServletRequest request) {
        authService.ensureAdmin(request);
        return authService.listAdmins();
    }

    @PostMapping("/admin/users")
    public void addAdminUser(@RequestBody Map<String, String> body, HttpServletRequest request) {
        authService.ensureAdmin(request);
        String userId = body.get("userId");
        if (userId == null || userId.trim().isEmpty()) {
            throw new IllegalArgumentException("userId 不能为空");
        }
        authService.addAdmin(userId.trim());
    }

    @DeleteMapping("/admin/users/{userId}")
    public void removeAdminUser(@PathVariable String userId, HttpServletRequest request) {
        authService.ensureAdmin(request);
        authService.removeAdmin(userId);
    }

    @PostMapping("/tasks/upload")
    public Map<String, Object> uploadTask(@RequestParam("file") MultipartFile file, HttpServletRequest request) throws Exception {
        return taskManageService.uploadOrderExcel(file);
    }

    @GetMapping("/tasks")
    public List<TaskRow> listTasks() {
        return taskManageService.listTasks();
    }

    @GetMapping("/tasks/{taskId}")
    public TaskRow getTask(@PathVariable String taskId) {
        return taskManageService.getTask(taskId);
    }

    @GetMapping("/tasks/{taskId}/status")
    public Map<String, Object> status(@PathVariable String taskId) {
        return taskManageService.getTaskStatus(taskId);
    }

    @DeleteMapping("/tasks/{taskId}")
    public void deleteTask(@PathVariable String taskId, HttpServletRequest request) {
        taskManageService.deleteTask(taskId);
    }

    @GetMapping("/tasks/{taskId}/details")
    public Map<String, Object> detailPage(
            @PathVariable String taskId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String columnFilters) {
        return orderDetailManageService.pageDetails(taskId, page, size, keyword, columnFilters);
    }

    @GetMapping("/tasks/{taskId}/details/column-options")
    public List<String> detailColumnOptions(
            @PathVariable String taskId,
            @RequestParam String field,
            @RequestParam(required = false) String columnFilters) {
        return orderDetailManageService.listColumnFilterOptions(taskId, field, columnFilters);
    }

    @PutMapping("/tasks/{taskId}/details/{detailId}")
    public void updateDetail(
            @PathVariable String taskId,
            @PathVariable String detailId,
            @RequestBody OrderDetailPageItem body,
            HttpServletRequest request) {
        orderDetailManageService.updateDetail(taskId, detailId, body);
    }

    @GetMapping("/summary")
    public Map<String, Object> summaryPageAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String areaFilter,  // ★
            HttpServletRequest request) {
        return summaryReportManageService.pageSummaryAll(page, size, areaFilter);
    }

    @GetMapping("/summary/export")
    public ResponseEntity<Resource> exportAllSummary(HttpServletRequest request) throws Exception {
        Path xlsx = summaryReportManageService.exportAllSummaryFile();
        Resource resource = new FileSystemResource(xlsx.toFile());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=summary-all.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(resource);
    }

    @GetMapping("/tasks/{taskId}/summary")
    public Map<String, Object> summaryPage(
            @PathVariable String taskId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String areaFilter,  // ★
            HttpServletRequest request) {
        return summaryReportManageService.pageSummary(taskId, page, size, areaFilter);
    }

    @GetMapping("/tasks/{taskId}/summary/export")
    public ResponseEntity<Resource> exportSummary(@PathVariable String taskId, HttpServletRequest request) throws Exception {
        Path xlsx = summaryReportManageService.exportSummaryFile(taskId);
        Resource resource = new FileSystemResource(xlsx.toFile());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=summary-" + taskId + ".xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(resource);
    }

    @GetMapping("/product-costs")
    public Map<String, Object> listProductCosts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            HttpServletRequest request) {
        return productCostManageService.pageProductCosts(page, size);
    }

    @PutMapping("/product-costs")
    public void updateProductCost(@RequestBody CostRow body, HttpServletRequest request) {
        productCostManageService.saveCost(body);
    }

    @PostMapping("/product-costs/upload")
    public CostImportResult uploadCosts(@RequestParam("file") MultipartFile file, HttpServletRequest request) throws Exception {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("文件为空");
        }
        Path tmp = Files.createTempFile("cost-upload-", ".xlsx");
        try {
            file.transferTo(tmp.toFile());
            return costExcelImportService.importFromPath(tmp);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}