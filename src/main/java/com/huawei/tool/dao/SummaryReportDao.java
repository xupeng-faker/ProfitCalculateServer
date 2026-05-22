package com.huawei.tool.dao;

import com.huawei.tool.dao.model.SummaryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SummaryReportDao {

    void deleteByTask(@Param("taskId") String taskId);

    void batchInsert(@Param("rows") List<SummaryRow> rows);

    List<SummaryRow> findPage(
            @Param("taskId") String taskId,
            @Param("offset") int offset,
            @Param("limit") int limit,
            @Param("areaFilter") String areaFilter);

    long countByTask(@Param("taskId") String taskId, @Param("areaFilter") String areaFilter);

    long countAll(@Param("areaFilter") String areaFilter);

    List<SummaryRow> findPageAll(
            @Param("offset") int offset,
            @Param("limit") int limit,
            @Param("areaFilter") String areaFilter);

    List<SummaryRow> findAllByTask(@Param("taskId") String taskId);

    List<SummaryRow> findAllSuccess();
}
