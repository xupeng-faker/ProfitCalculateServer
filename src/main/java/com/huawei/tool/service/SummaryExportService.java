package com.huawei.tool.service;

import com.huawei.tool.dao.SummaryReportDao;
import com.huawei.tool.dao.model.SummaryRow;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

@Service
public class SummaryExportService {

    // ★ 列顺序与前端一致，销毛改名软件销毛移到最后，加货币单位
    private static final List<String> EXPORT_HEADERS = Arrays.asList(
            "合同号", "区域", "代表处", "国家", "客户群", "项目", "PO号", "产品领域",
            "货币单位", "收入确定时间",
            "硬件PSP制毛", "硬件标准口径制毛",
            "提价前总价格", "提价后总价格", "价格上涨", "价格涨幅",
            "软件历史价格", "本次软件价格", "软件价格变化",
            "软件销毛");

    private static final List<String> EXPORT_ALL_HEADERS = Arrays.asList(
            "任务名称",
            "合同号", "区域", "代表处", "国家", "客户群", "项目", "PO号", "产品领域",
            "货币单位", "收入确定时间",
            "硬件PSP制毛", "硬件标准口径制毛",
            "提价前总价格", "提价后总价格", "价格上涨", "价格涨幅",
            "软件历史价格", "本次软件价格", "软件价格变化",
            "软件销毛");

    private final SummaryReportDao summaryReportDao;

    public SummaryExportService(SummaryReportDao summaryReportDao) {
        this.summaryReportDao = summaryReportDao;
    }

    public Path exportTaskSummary(String taskId) throws Exception {
        List<SummaryRow> rows = summaryReportDao.findAllByTask(taskId);
        Path out = Files.createTempFile("summary-export-" + taskId + "-", ".xlsx");
        writeXlsx(out, EXPORT_HEADERS, rows, false);
        return out;
    }

    public Path exportAllSummary() throws Exception {
        List<SummaryRow> rows = summaryReportDao.findAllSuccess();
        Path out = Files.createTempFile("summary-export-all-", ".xlsx");
        writeXlsx(out, EXPORT_ALL_HEADERS, rows, true);
        return out;
    }

    private static void writeXlsx(Path out, List<String> headers, List<SummaryRow> rows, boolean withTaskName) throws Exception {
        SXSSFWorkbook wb = new SXSSFWorkbook(100);
        try {
            Sheet sh = wb.createSheet("评测结果");
            Row h = sh.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                h.createCell(i).setCellValue(headers.get(i));
            }
            int r = 1;
            for (SummaryRow row : rows) {
                Row xr = sh.createRow(r++);
                writeDataCells(xr, row, withTaskName);
            }
            try (OutputStream os = Files.newOutputStream(out)) {
                wb.write(os);
            }
        } finally {
            wb.dispose();
            wb.close();
        }
    }

    private static void writeDataCells(Row xr, SummaryRow row, boolean withTaskName) {
        int c = 0;
        if (withTaskName) {
            xr.createCell(c++).setCellValue(nz(row.getTaskName()));
        }
        xr.createCell(c++).setCellValue(nz(row.getOrderId()));
        xr.createCell(c++).setCellValue(nz(row.getArea()));
        xr.createCell(c++).setCellValue(nz(row.getRepresentativeOffice()));
        xr.createCell(c++).setCellValue(nz(row.getCountry()));
        xr.createCell(c++).setCellValue(nz(row.getAccounts()));
        xr.createCell(c++).setCellValue(nz(row.getProject()));
        xr.createCell(c++).setCellValue(nz(row.getPoId()));
        xr.createCell(c++).setCellValue(nz(row.getProductDomain()));
        // ★ 货币单位：中国区（含港澳台）人民币，其他美元
        xr.createCell(c++).setCellValue(resolveCurrencyUnit(row));
        xr.createCell(c++).setCellValue(nz(row.getIncomeMonth()));
        // ★ 制毛/涨幅全部百分比字符串
        setPercent(xr.createCell(c++), row.getHwPspGrossProfit());
        setPercent(xr.createCell(c++), row.getHwStandardGrossProfit());
        setNum(xr.createCell(c++), row.getBeforeTotalPrice());
        setNum(xr.createCell(c++), row.getAfterTotalPrice());
        setNum(xr.createCell(c++), row.getTotalPriceIncrease());
        setPercent(xr.createCell(c++), row.getPriceIncreaseRate());
        setNum(xr.createCell(c++), row.getSoftwareHistoryPrice());
        setNum(xr.createCell(c++), row.getSoftwarePrice());
        setPercent(xr.createCell(c++), row.getSoftwarePriceIncreaseRate());
        // ★ 软件销毛移到最后
        setPercent(xr.createCell(c++), row.getGrossProfit());
    }

    // ★ 与前端 isChinaRegion 逻辑一致
    private static String resolveCurrencyUnit(SummaryRow row) {
        if ("中国区".equals(row.getArea())) return "人民币";
        String country = row.getCountry() == null ? "" : row.getCountry();
        String[] keywords = {"香港", "澳门", "台湾", "中国香港", "中国澳门", "中国台湾"};
        for (String kw : keywords) {
            if (country.contains(kw)) return "人民币";
        }
        return "美元";
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    // ★ 百分比：小数 × 100 保留两位，写字符串 "xx.xx%"
    private static void setPercent(org.apache.poi.ss.usermodel.Cell cell, BigDecimal v) {
        if (v == null) {
            cell.setBlank();
        } else {
            String text = v.multiply(BigDecimal.valueOf(100))
                    .setScale(2, RoundingMode.HALF_UP)
                    .toPlainString() + "%";
            cell.setCellValue(text);
        }
    }

    private static void setNum(org.apache.poi.ss.usermodel.Cell cell, BigDecimal v) {
        if (v == null) {
            cell.setBlank();
        } else {
            cell.setCellValue(v.doubleValue());
        }
    }
}