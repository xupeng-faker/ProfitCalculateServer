package com.huawei.tool.service;

import com.huawei.tool.dao.OrderDetailDao;
import com.huawei.tool.dao.OrderInfoDao;
import com.huawei.tool.dao.ProductCostDao;
import com.huawei.tool.dao.SummaryReportDao;
import com.huawei.tool.dao.model.CostRow;
import com.huawei.tool.dao.model.DetailRow;
import com.huawei.tool.dao.model.OrderRow;
import com.huawei.tool.dao.model.SummaryRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ProfitCalculationService {

    private static final Logger log = LoggerFactory.getLogger(ProfitCalculationService.class);

    private final OrderDetailDao orderDetailDao;
    private final OrderInfoDao orderInfoDao;
    private final ProductCostDao productCostDao;
    private final SummaryReportDao summaryReportDao;

    public ProfitCalculationService(
            OrderDetailDao orderDetailDao,
            OrderInfoDao orderInfoDao,
            ProductCostDao productCostDao,
            SummaryReportDao summaryReportDao) {
        this.orderDetailDao = orderDetailDao;
        this.orderInfoDao = orderInfoDao;
        this.productCostDao = productCostDao;
        this.summaryReportDao = summaryReportDao;
    }

    @Transactional
    public void recalculate(String taskId) {
        summaryReportDao.deleteByTask(taskId);
        List<DetailRow> details = orderDetailDao.findAllByTask(taskId);
        Map<String, OrderRow> orders = orderInfoDao.mapByOrderId(taskId);
        Map<String, CostRow> costs = productCostDao.findAllAsMap();

        Map<String, List<DetailRow>> byOrder = new HashMap<>();
        for (DetailRow d : details) {
            if (d.getOrderId() == null || d.getOrderId().trim().isEmpty()) {
                continue;
            }
            String oid = d.getOrderId().trim();
            byOrder.computeIfAbsent(oid, k -> new ArrayList<>()).add(d);
        }

        List<SummaryRow> out = new ArrayList<>();
        for (Map.Entry<String, List<DetailRow>> e : byOrder.entrySet()) {
            String orderId = e.getKey();
            List<DetailRow> lines = e.getValue();

            OrderRow order = orders.get(orderId);
            if (order == null) {
                log.warn("明细存在但缺少订单头: taskId={} orderId={}", taskId, orderId);
                continue;
            }

            BigDecimal pspTotal = BigDecimal.ZERO;
            BigDecimal stdTotal = BigDecimal.ZERO;
            BigDecimal hwRevenue = BigDecimal.ZERO;
            BigDecimal serverHwBeforeSum = BigDecimal.ZERO;
            BigDecimal serverHwAfterSum = BigDecimal.ZERO;
            BigDecimal swBeforeSum = BigDecimal.ZERO;
            BigDecimal swAfterSum = BigDecimal.ZERO;
            BigDecimal softwareGrossProfitSum = null;

            for (DetailRow d : lines) {
                String cat = d.getCategoryType();
                int qty = d.getDeviceCount() == null ? 0 : d.getDeviceCount();
                BigDecimal q = BigDecimal.valueOf(qty);

                if (isSoftware(cat)) {
                    swBeforeSum = swBeforeSum.add(nz(d.getBeforeTotalPrice()));
                    swAfterSum = swAfterSum.add(nz(d.getAfterTotalPrice()));
                    if (d.getGrossProfit() != null) {
                        if (softwareGrossProfitSum == null) {
                            softwareGrossProfitSum = BigDecimal.ZERO;
                        }
                        softwareGrossProfitSum = softwareGrossProfitSum.add(d.getGrossProfit());
                    }
                }

                if (isServerHardware(cat, d.getHardwareType())) {
                    String monthKey = MonthColumnResolver.normalizeMonthKey(d.getIncomeMonth());
                    BigDecimal unitPsp = BigDecimal.ZERO;
                    BigDecimal unitStd = BigDecimal.ZERO;
                    if (d.getDeviceId() != null) {
                        CostRow cr = costs.get(d.getDeviceId());
                        unitPsp = productCostDao.getPspMonth(cr, monthKey);
                        unitStd = productCostDao.getStdMonth(cr, monthKey);
                        if (cr == null) {
                            log.debug("缺少成本 device_id={} taskId={}", d.getDeviceId(), taskId);
                        }
                    }
                    pspTotal = pspTotal.add(unitPsp.multiply(q));
                    stdTotal = stdTotal.add(unitStd.multiply(q));
                    BigDecimal ap = nz(d.getAfterPrice());
                    hwRevenue = hwRevenue.add(ap.multiply(q));
                    serverHwBeforeSum = serverHwBeforeSum.add(nz(d.getBeforeTotalPrice()));
                    serverHwAfterSum = serverHwAfterSum.add(nz(d.getAfterTotalPrice()));
                }
            }

            BigDecimal hwPspGp = null;
            BigDecimal hwStdGp = null;
            if (hwRevenue.compareTo(BigDecimal.ZERO) > 0) {
                hwPspGp = BigDecimal.ONE.subtract(pspTotal.divide(hwRevenue, 8, RoundingMode.HALF_UP))
                        .setScale(4, RoundingMode.HALF_UP);
                hwStdGp = BigDecimal.ONE.subtract(stdTotal.divide(hwRevenue, 8, RoundingMode.HALF_UP))
                        .setScale(4, RoundingMode.HALF_UP);
            }

            BigDecimal totalPriceIncrease = serverHwAfterSum.subtract(serverHwBeforeSum);
            BigDecimal priceIncreaseRate = null;
            if (serverHwBeforeSum.compareTo(BigDecimal.ZERO) > 0) {
                priceIncreaseRate = serverHwAfterSum.subtract(serverHwBeforeSum)
                        .divide(serverHwBeforeSum, 8, RoundingMode.HALF_UP)
                        .setScale(4, RoundingMode.HALF_UP);
            }
            BigDecimal swRate = null;
            if (swBeforeSum.compareTo(BigDecimal.ZERO) > 0) {
                swRate = BigDecimal.ONE.subtract(swAfterSum.divide(swBeforeSum, 8, RoundingMode.HALF_UP))
                        .setScale(4, RoundingMode.HALF_UP);
            }

            // ★ 新增：从该订单所有明细行中提取 incomeMonth，校验格式并取最小月份
            String incomeMonth = resolveIncomeMonth(orderId, taskId, lines);

            SummaryRow s = new SummaryRow();
            s.setTaskId(taskId);
            s.setOrderId(orderId);
            s.setIncomeMonth(incomeMonth);  // ★ 替换原来的硬编码 "-"
            s.setArea(order.getArea());
            s.setRepresentativeOffice(order.getRepresentativeOffice());
            s.setCountry(order.getCountry());
            s.setAccounts(order.getAccounts());
            s.setProject(order.getProject());
            s.setPoId(order.getPoId());
            s.setProductDomain(order.getProductDomain());
            s.setGrossProfit(softwareGrossProfitSum);
            s.setHwPspGrossProfit(hwPspGp);
            s.setHwStandardGrossProfit(hwStdGp);
            s.setBeforeTotalPrice(serverHwBeforeSum);
            s.setAfterTotalPrice(serverHwAfterSum);
            s.setTotalPriceIncrease(totalPriceIncrease);
            s.setPriceIncreaseRate(priceIncreaseRate);
            s.setSoftwareHistoryPrice(swBeforeSum);
            s.setSoftwarePrice(swAfterSum);
            s.setSoftwarePriceIncreaseRate(swRate);
            out.add(s);
        }

        if (!out.isEmpty()) {
            summaryReportDao.batchInsert(out);
        }
    }

    /**
     * ★ 新增：从订单的所有明细行中解析收入确定时间。
     *
     * 规则：
     *  1. 收集所有非空的 incomeMonth 值
     *  2. 必须匹配 ^\d+月$ （纯数字+月），否则抛出异常让任务标记为失败，failReason 里说明原因
     *  3. 取月份数字最小的那个作为该订单的收入确定时间
     *  4. 若所有行该字段均为空，返回 null
     */
    private static String resolveIncomeMonth(String orderId, String taskId, List<DetailRow> lines) {
        java.util.regex.Pattern VALID = java.util.regex.Pattern.compile("^\\d+月$");
        int minMonth = Integer.MAX_VALUE;
        boolean found = false;

        for (DetailRow d : lines) {
            String raw = d.getIncomeMonth();
            if (raw == null || raw.trim().isEmpty()) {
                continue;
            }
            String val = raw.trim();
            if (!VALID.matcher(val).matches()) {
                // 格式不对：抛出异常，任务会被标记为失败，failReason 显示具体原因
                throw new IllegalArgumentException(
                        "合同号[" + orderId + "] \"预计收入触发时间\" 字段值格式不正确：\"" + val
                                + "\"，应为\"x月\"（如\"6月\"），请修正后重新上传。");
            }
            int month = Integer.parseInt(val.replace("月", ""));
            if (month < minMonth) {
                minMonth = month;
                found = true;
            }
        }

        return found ? minMonth + "月" : null;
    }

    private static boolean isHardware(String categoryType) {
        if (categoryType == null) {
            return false;
        }
        String t = categoryType.trim();
        return t.contains("硬件");
    }

    private static boolean isSoftware(String categoryType) {
        if (categoryType == null) {
            return false;
        }
        String t = categoryType.trim();
        return t.contains("软件") && !t.contains("硬件");
    }

    private static boolean isServerHardware(String categoryType, String hardwareType) {
        if (!isHardware(categoryType)) {
            return false;
        }
        if (hardwareType == null) {
            return false;
        }
        return hardwareType.trim().contains("服务器");
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}