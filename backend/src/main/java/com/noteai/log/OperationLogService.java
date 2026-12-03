package com.noteai.log;

import com.noteai.entity.OperationRecord;
import com.noteai.mapper.OperationLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.Writer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 操作日志查询 / 统计 / 导出 / 清理（管理员日志中心使用）。
 * 不使用 @Service 注解，避免被 ServiceLogAspect 递归拦截。
 */
@Component
public class OperationLogService {
    private static final Logger log = LoggerFactory.getLogger(OperationLogService.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static final int EXPORT_MAX = 10_000;

    private final OperationLogMapper mapper;
    private final OperationLogRecorder recorder;

    public OperationLogService(OperationLogMapper mapper, OperationLogRecorder recorder) {
        this.mapper = mapper;
        this.recorder = recorder;
    }

    public Map<String, Object> page(OperationLogQuery q) {
        normalize(q);
        List<OperationRecord> list = mapper.search(q);
        long total = mapper.count(q);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("list", list);
        data.put("total", total);
        data.put("page", q.getPage());
        data.put("pageSize", q.getLimit());
        return data;
    }

    public OperationRecord detail(Long id) {
        return mapper.findById(id);
    }

    /** 筛选项：模块（库中实际出现过的）与操作类型 */
    public Map<String, Object> options() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("modules", mapper.distinctModules());
        List<Map<String, String>> types = Arrays.stream(OperationType.values())
                .filter(t -> t != OperationType.AUTO)
                .map(t -> Map.of("value", t.name(), "label", t.getLabel()))
                .collect(Collectors.toList());
        data.put("types", types);
        return data;
    }

    /** 统计概览：近 N 天趋势、类型/模块分布、活跃用户、最慢操作 */
    public Map<String, Object> stats(int days) {
        int d = Math.min(90, Math.max(1, days));
        LocalDateTime since = LocalDate.now().minusDays(d - 1L).atStartOfDay();
        LocalDateTime today = LocalDate.now().atStartOfDay();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", mapper.countAll());
        data.put("todayCount", mapper.countSince(today));
        data.put("todayFailed", mapper.countFailedSince(today));
        data.put("rangeCount", mapper.countSince(since));
        data.put("rangeFailed", mapper.countFailedSince(since));
        data.put("activeUsers", mapper.countUsersSince(since));
        data.put("avgCostMs", Math.round(mapper.avgCostSince(since) * 10) / 10.0);
        data.put("byModule", mapper.groupByModule(since));
        data.put("byType", mapper.groupByType(since));
        data.put("topUsers", mapper.topUsers(since));
        data.put("slowest", mapper.slowest(since));
        data.put("trend", fillTrend(mapper.trend(since), d));
        data.put("queueSize", recorder.getQueueSize());
        data.put("dropped", recorder.getDroppedCount());
        data.put("days", d);
        return data;
    }

    /** 导出 CSV（UTF-8 BOM，Excel 可直接打开），最多 1 万行 */
    public int exportCsv(OperationLogQuery q, Writer out) throws IOException {
        normalize(q);
        List<OperationRecord> rows = mapper.searchForExport(q, EXPORT_MAX);
        out.write('\uFEFF');
        out.write("ID,时间,traceId,用户,角色,模块,操作,类型,方法,路径,对象ID,结果,返回码,耗时(ms),IP,错误信息,入参\n");
        for (OperationRecord r : rows) {
            List<String> cells = new ArrayList<>();
            cells.add(String.valueOf(r.getId()));
            cells.add(r.getCreatedAt() == null ? "" : r.getCreatedAt().format(TS));
            cells.add(r.getTraceId());
            cells.add(r.getUsername());
            cells.add(r.getRole());
            cells.add(r.getModule());
            cells.add(r.getAction());
            cells.add(r.getOpType());
            cells.add(r.getHttpMethod());
            cells.add(r.getUri());
            cells.add(r.getTargetId());
            cells.add(Boolean.TRUE.equals(r.getSuccess()) ? "成功" : "失败");
            cells.add(r.getResultCode() == null ? "" : String.valueOf(r.getResultCode()));
            cells.add(r.getCostMs() == null ? "" : String.valueOf(r.getCostMs()));
            cells.add(r.getIp());
            cells.add(r.getErrorMessage());
            cells.add(r.getParams());
            out.write(cells.stream().map(OperationLogService::csv).collect(Collectors.joining(",")));
            out.write('\n');
        }
        out.flush();
        return rows.size();
    }

    /**
     * 清理历史日志。
     *
     * @param days 保留最近 N 天；0 表示清空全部
     * @return 删除条数
     */
    public int clean(int days) {
        int deleted = days <= 0 ? mapper.deleteAll() : mapper.deleteBefore(LocalDateTime.now().minusDays(days));
        log.info("清理操作日志 保留天数={} 删除={}", days, deleted);
        return deleted;
    }

    // ------------------------------------------------------------------

    private void normalize(OperationLogQuery q) {
        q.setKeyword(blankToNull(q.getKeyword()));
        q.setModule(blankToNull(q.getModule()));
        q.setOpType(blankToNull(q.getOpType()));
        q.setUserId(blankToNull(q.getUserId()));
        q.setUsername(blankToNull(q.getUsername()));
        q.setIp(blankToNull(q.getIp()));
        q.setTraceId(blankToNull(q.getTraceId()));
    }

    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** 补齐没有日志的日期，保证图表连续 */
    private List<Map<String, Object>> fillTrend(List<Map<String, Object>> rows, int days) {
        Map<String, Map<String, Object>> byDate = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            byDate.put(String.valueOf(row.get("logDate")), row);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        LocalDate start = LocalDate.now().minusDays(days - 1L);
        for (int i = 0; i < days; i++) {
            String date = start.plusDays(i).toString();
            Map<String, Object> row = byDate.get(date);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", date);
            item.put("total", row == null ? 0 : toLong(row.get("total")));
            item.put("failed", row == null ? 0 : toLong(row.get("failed")));
            out.add(item);
        }
        return out;
    }

    private long toLong(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }

    /** CSV 转义，并防止 Excel 公式注入（以 = + - @ 开头的单元格前加单引号） */
    private static String csv(String v) {
        if (v == null) return "";
        String s = v;
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            s = "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }
}
