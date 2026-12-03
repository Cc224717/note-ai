package com.noteai.mapper;

import com.noteai.entity.OperationRecord;
import com.noteai.log.OperationLogQuery;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 操作日志持久层。动态条件查询见 mapper/OperationLogMapper.xml。
 */
@Mapper
public interface OperationLogMapper {

    int insert(OperationRecord record);

    /** 列表（不含 params / error_stack 大字段） */
    List<OperationRecord> search(@Param("q") OperationLogQuery query);

    long count(@Param("q") OperationLogQuery query);

    /** 导出：与 search 同条件，但包含入参，并限制最大行数 */
    List<OperationRecord> searchForExport(@Param("q") OperationLogQuery query, @Param("max") int max);

    @Select("SELECT * FROM operation_logs WHERE id = #{id}")
    OperationRecord findById(@Param("id") Long id);

    @Select("SELECT DISTINCT module FROM operation_logs WHERE module <> '' ORDER BY module")
    List<String> distinctModules();

    // ---------- 统计 ----------

    @Select("SELECT COUNT(*) FROM operation_logs")
    long countAll();

    @Select("SELECT COUNT(*) FROM operation_logs WHERE created_at >= #{since}")
    long countSince(@Param("since") LocalDateTime since);

    @Select("SELECT COUNT(*) FROM operation_logs WHERE created_at >= #{since} AND success = 0")
    long countFailedSince(@Param("since") LocalDateTime since);

    @Select("SELECT COUNT(DISTINCT username) FROM operation_logs "
            + "WHERE created_at >= #{since} AND username <> 'anonymous' AND username <> 'system'")
    long countUsersSince(@Param("since") LocalDateTime since);

    @Select("SELECT IFNULL(AVG(cost_ms), 0) FROM operation_logs WHERE created_at >= #{since}")
    double avgCostSince(@Param("since") LocalDateTime since);

    @Select("SELECT module AS name, COUNT(*) AS value FROM operation_logs "
            + "WHERE created_at >= #{since} GROUP BY module ORDER BY value DESC LIMIT 10")
    List<Map<String, Object>> groupByModule(@Param("since") LocalDateTime since);

    @Select("SELECT op_type AS name, COUNT(*) AS value FROM operation_logs "
            + "WHERE created_at >= #{since} GROUP BY op_type ORDER BY value DESC")
    List<Map<String, Object>> groupByType(@Param("since") LocalDateTime since);

    @Select("SELECT username AS name, COUNT(*) AS value FROM operation_logs "
            + "WHERE created_at >= #{since} AND username <> 'anonymous' AND username <> 'system' "
            + "GROUP BY username ORDER BY value DESC LIMIT 10")
    List<Map<String, Object>> topUsers(@Param("since") LocalDateTime since);

    @Select("SELECT DATE_FORMAT(created_at, '%Y-%m-%d') AS logDate, COUNT(*) AS total, "
            + "SUM(CASE WHEN success = 0 THEN 1 ELSE 0 END) AS failed "
            + "FROM operation_logs WHERE created_at >= #{since} GROUP BY logDate ORDER BY logDate")
    List<Map<String, Object>> trend(@Param("since") LocalDateTime since);

    @Select("SELECT id, op_type AS opType, module, action, username, cost_ms AS costMs, created_at AS createdAt "
            + "FROM operation_logs WHERE created_at >= #{since} ORDER BY cost_ms DESC LIMIT 10")
    List<Map<String, Object>> slowest(@Param("since") LocalDateTime since);

    // ---------- 清理 ----------

    @Delete("DELETE FROM operation_logs WHERE created_at < #{before}")
    int deleteBefore(@Param("before") LocalDateTime before);

    @Delete("DELETE FROM operation_logs")
    int deleteAll();
}
