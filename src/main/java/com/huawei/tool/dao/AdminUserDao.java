package com.huawei.tool.dao;

import com.huawei.tool.dao.model.AdminUserRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface AdminUserDao {

    List<AdminUserRow> listAll();

    int countByUserId(@Param("userId") String userId);

    int insertIgnore(@Param("userId") String userId);

    int deleteByUserId(@Param("userId") String userId);
}
